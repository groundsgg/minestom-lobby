package gg.grounds.minestom.lobby.feature.dialogue

import gg.grounds.dialogue.core.port.ActionHandler
import gg.grounds.dialogue.core.runtime.DialogueStartResult
import gg.grounds.dialogue.minestom.MinestomDialogueStart
import gg.grounds.minestom.lobby.feature.guide.speech.GuideRecordedSpeechListener
import gg.grounds.scene.format.LocalId
import gg.grounds.scene.minestom.SceneActionResult
import java.util.IdentityHashMap
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance

/** Owns connection identity, record lifetime and the only session mutation lock. */
internal class LobbyDialogueSessions(private val instance: Instance) {
    private val lock = Any()
    @Volatile private var closed = false
    val isOpen: Boolean
        get() = !closed

    class Session(
        val player: Player,
        val binding: LobbyDialogueBinding,
        val defaultLocale: String,
    ) {
        var ticket: MinestomDialogueStart? = null
        var actionSessionId: UUID? = null
        var handle: gg.grounds.dialogue.core.runtime.DialogueHandle? = null
        var subscription: AutoCloseable? = null
        val active = java.util.concurrent.atomic.AtomicBoolean(true)
        val connection = player.playerConnection
        var speech: GuideRecordedSpeechListener? = null
        var language = defaultLocale
        var revision = 0L
        val pendingMenus =
            java.util.concurrent.ConcurrentHashMap.newKeySet<CompletableFuture<Boolean>>()
        val actions =
            mutableMapOf<
                gg.grounds.dialogue.core.port.ActionHandler.ActionRef,
                CompletionStage<gg.grounds.dialogue.core.port.ActionHandler.ActionResult>,
            >()
    }

    private val cancelledMenus =
        java.util.concurrent.ConcurrentLinkedQueue<CompletableFuture<Boolean>>()
    private val sessions = IdentityHashMap<Player, Session>()
    @Volatile private var packedViewers = emptySet<Player>()

    fun nameplatePackViewers(): Set<Player> = packedViewers

    fun nameplatePackReady(player: Player, ready: Boolean) =
        synchronized(lock) {
            packedViewers =
                if (ready) packedViewers.filterNot { it.uuid == player.uuid }.toSet() + player
                else packedViewers - player
        }

    // Diagnostic snapshots retain no ticket, subscription, action or player reference.
    private val ended =
        java.util.WeakHashMap<Player, gg.grounds.dialogue.minestom.render.PresentationStatus>()
    private val events =
        net.minestom.server.event.EventNode.all("lobby-dialogues-" + UUID.randomUUID())

    fun listen() {
        events.addListener(net.minestom.server.event.player.PlayerDisconnectEvent::class.java) {
            event ->
            synchronized(lock) {
                packedViewers = packedViewers - event.player
                sessions.remove(event.player)?.let { session ->
                    release(session)
                    session.ticket?.cancel(
                        gg.grounds.dialogue.core.runtime.DialogueEndReason.DISCONNECTED
                    )
                }
            }
            cancelReleasedMenus()
        }
        events.addListener(net.minestom.server.event.player.PlayerTickEvent::class.java) { event ->
            synchronized(lock) {
                sessions[event.player]
                    ?.takeUnless { current(it) }
                    ?.let {
                        release(it)
                        it.ticket?.cancel(
                            gg.grounds.dialogue.core.runtime.DialogueEndReason.DISCONNECTED
                        )
                    }
            }
            cancelReleasedMenus()
        }
        events.addListener(
            net.minestom.server.event.instance.RemoveEntityFromInstanceEvent::class.java
        ) { event ->
            if (event.instance === instance) {
                synchronized(lock) {
                    (event.entity as? Player)?.let { player ->
                        packedViewers = packedViewers - player
                        sessions[player]?.let {
                            release(it)
                            it.ticket?.cancel(
                                gg.grounds.dialogue.core.runtime.DialogueEndReason.DISCONNECTED
                            )
                        }
                    }
                }
                cancelReleasedMenus()
            }
        }
        net.minestom.server.MinecraftServer.getGlobalEventHandler().addChild(events)
    }

    fun coordinateStart(
        start: () -> CompletionStage<SceneActionResult>
    ): CompletionStage<SceneActionResult> =
        try {
            synchronized(lock) { start() }
        } finally {
            cancelReleasedMenus()
        }

    fun supersedePrevious(player: Player): Boolean =
        synchronized(lock) {
            sessions.values
                .toList()
                .filter { it.player !== player && it.player.uuid == player.uuid }
                .forEach {
                    release(it)
                    it.ticket?.cancel(gg.grounds.dialogue.core.runtime.DialogueEndReason.SUPERSEDED)
                }
            val previous = sessions[player]
            if (previous != null && previous.active.get()) return false
            previous?.let(::release)
            true
        }

    fun admit(
        player: Player,
        binding: LobbyDialogueBinding,
        defaultLocale: String,
        initializeLocale: (Session) -> Unit,
        begin: (Session) -> CompletionStage<SceneActionResult>,
    ): CompletionStage<SceneActionResult> =
        try {
            synchronized(lock) {
                val session = Session(player, binding, defaultLocale)
                initializeLocale(session)
                ended.remove(player)
                sessions[player] = session
                begin(session)
            }
        } finally {
            cancelReleasedMenus()
        }

    fun attachTicket(session: Session, ticket: MinestomDialogueStart) =
        synchronized(lock) {
            session.ticket = ticket
            if (!current(session))
                ticket.cancel(gg.grounds.dialogue.core.runtime.DialogueEndReason.DISCONNECTED)
        }

    fun started(session: Session, result: DialogueStartResult): SceneActionResult =
        synchronized(lock) {
            when (result) {
                is DialogueStartResult.Started -> {
                    if (current(session)) {
                        session.handle = result.handle
                        check(
                            session.actionSessionId == null ||
                                session.actionSessionId == result.handle.snapshot().sessionId
                        )
                        result.handle.completion().whenComplete { _, _ -> release(session) }
                    } else
                        session.ticket?.cancel(
                            gg.grounds.dialogue.core.runtime.DialogueEndReason.DISCONNECTED
                        )
                    SceneActionResult.Success
                }
                is DialogueStartResult.Rejected -> {
                    release(session)
                    SceneActionResult.Rejected("Dialogue start rejected: ${result.code}")
                }
            }
        }

    fun confirmPack(player: Player, confirm: (Session?) -> Unit) =
        synchronized(lock) { if (!closed && player.isOnline) confirm(sessions[player]) }

    fun subscribeLocale(session: Session, subscribe: () -> AutoCloseable) =
        synchronized(lock) { session.subscription = subscribe() }

    fun refreshLocale(session: Session, refresh: () -> Unit) =
        try {
            synchronized(lock) {
                if (!current(session)) {
                    release(session)
                    session.ticket?.cancel(
                        gg.grounds.dialogue.core.runtime.DialogueEndReason.DISCONNECTED
                    )
                } else refresh()
            }
        } finally {
            cancelReleasedMenus()
        }

    fun handleAction(
        session: Session,
        execute: (Session) -> CompletionStage<ActionHandler.ActionResult>,
    ): CompletionStage<ActionHandler.ActionResult> =
        try {
            synchronized(lock) { execute(session) }
        } finally {
            cancelReleasedMenus()
        }

    fun completeAction(session: Session, complete: (Session) -> Unit) =
        try {
            synchronized(lock) { complete(session) }
        } finally {
            cancelReleasedMenus()
        }

    fun cancelMenu(menu: CompletableFuture<Boolean>) {
        cancelledMenus.add(menu)
    }

    // Preserve the existing lock-free publication read: speech.close runs under the owner lock.
    fun speechCurrent(session: Session): Boolean =
        !closed &&
            session.active.get() &&
            session.player.playerConnection === session.connection &&
            session.player.instance === instance

    fun current(session: Session): Boolean =
        synchronized(lock) {
            !closed &&
                session.active.get() &&
                sessions[session.player] === session &&
                session.player.playerConnection === session.connection &&
                session.player.isOnline &&
                session.player.instance === instance
        }

    fun release(session: Session) =
        try {
            synchronized(lock) {
                session.active.set(false)
                if (sessions[session.player] === session) {
                    sessions.remove(session.player)
                    session.ticket?.status()?.let {
                        ended[session.player] = it.copy(diagnostic = "CLOSED")
                    }
                }
                session.speech?.close()
                session.speech = null
                session.subscription?.close()
                session.subscription = null
                session.actions.clear()
                cancelledMenus.addAll(session.pendingMenus)
                session.pendingMenus.clear()
            }
        } finally {
            cancelReleasedMenus()
        }

    /** Provider cancellation can acquire its service lock; never do it under the owner lock. */
    fun cancelReleasedMenus() {
        if (Thread.holdsLock(lock)) return
        while (true) (cancelledMenus.poll() ?: return).cancel(false)
    }

    fun presentation(player: Player) =
        synchronized(lock) { sessions[player]?.ticket?.status() ?: ended[player] }

    fun npcDialogueViewers(elementId: LocalId? = null): Set<Player> =
        synchronized(lock) {
            if (closed || sessions.isEmpty()) emptySet()
            else
                sessions.entries.mapNotNullTo(mutableSetOf()) { (player, session) ->
                    player.takeIf {
                        it.isOnline &&
                            it.instance === instance &&
                            session.ticket?.status()?.effectiveSurface == "npc" &&
                            (elementId == null || session.binding.elementId == elementId)
                    }
                }
        }

    fun close(closeHost: () -> CompletionStage<Void>): CompletionStage<Void> =
        try {
            synchronized(lock) {
                closed = true
                net.minestom.server.MinecraftServer.getGlobalEventHandler().removeChild(events)
                sessions.values.toList().forEach(::release)
                sessions.clear()
                ended.clear()
                packedViewers = emptySet()
                closeHost()
            }
        } finally {
            cancelReleasedMenus()
        }
}
