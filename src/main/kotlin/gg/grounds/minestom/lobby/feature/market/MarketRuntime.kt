package gg.grounds.minestom.lobby.feature.market

import gg.grounds.cinematic.asset.SceneStore
import gg.grounds.cinematic.minestom.playback.PlaybackGroup
import gg.grounds.cinematic.minestom.playback.Result
import gg.grounds.cinematic.validation.SceneError
import gg.grounds.minestom.lobby.feature.cinematic.LobbyIntro
import gg.grounds.minestom.lobby.feature.dialogue.DialoguePackReadiness
import gg.grounds.minestom.lobby.integration.LobbyMessage
import gg.grounds.minestom.lobby.integration.LobbyMessages
import java.nio.file.Path
import net.minestom.server.command.CommandManager
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType
import net.minestom.server.entity.Player
import net.minestom.server.event.Event
import net.minestom.server.event.EventListener
import net.minestom.server.event.EventNode
import net.minestom.server.event.player.*
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.client.play.ClientHeldItemChangePacket
import org.slf4j.LoggerFactory

/**
 * Only editors in this world can opt into a preview. Each group has one clock and private choices.
 */
internal class MarketRuntime(
    private val scene: MarketScene,
    private val world: Instance,
    private val packPin: String?,
    private val allowed: (Player) -> Boolean,
    private val intro: LobbyIntro? = null,
    private val now: () -> Long = System::nanoTime,
) : AutoCloseable {
    // Both directions of a camera handoff must use the same monitor. LobbyIntro synchronizes
    // on itself, including when a late pack confirmation enables its pending first spawn.
    private val cameraLock: Any = intro ?: this
    private val queue = linkedSetOf<Player>()
    private val packed = mutableSetOf<Player>()

    private class Run(val viewers: MutableMap<Player, MarketScene.Viewer>) {
        val group = PlaybackGroup(viewers.values.map { it.playback })
    }

    private val active = mutableMapOf<Player, Run>()
    private var manager: CommandManager? = null
    private val command =
        Command("market").apply {
            setCondition { sender, _ -> sender is Player && allowed(sender) }
            setDefaultExecutor { sender, _ -> if (sender is Player) handle(sender, "solo") }
            val action =
                ArgumentType.Word("action")
                    .from(
                        "solo",
                        "join",
                        "start",
                        "pause",
                        "resume",
                        "skip",
                        "gate",
                        "square",
                        "help",
                    )
            addSyntax(
                { sender, context -> if (sender is Player) handle(sender, context.get(action)) },
                action,
            )
        }

    fun register(node: EventNode<Event>, commands: CommandManager) {
        commands.register(command)
        manager = commands
        if (packPin != null) DialoguePackReadiness(::confirmPack).register(node)
        node.addListener(PlayerTickEvent::class.java) { tick(it.player) }
        node.addListener(PlayerMoveEvent::class.java) { event ->
            synchronized(cameraLock) { if (event.player in active) event.isCancelled = true }
        }
        // The native dialogue host cancels slot packets to protect the player's inventory.
        node.addListener(
            EventListener.builder(PlayerPacketEvent::class.java)
                .ignoreCancelled(false)
                .handler { event ->
                    val packet = event.packet
                    if (packet is ClientHeldItemChangePacket)
                        synchronized(cameraLock) {
                            active[event.player]
                                ?.viewers
                                ?.get(event.player)
                                ?.dialogue
                                ?.scroll(packet.slot.toInt())
                        }
                }
                .build()
        )
        node.addListener(PlayerInputEvent::class.java) {
            if (it.hasPressedShiftKey()) leave(it.player)
            else
                synchronized(cameraLock) {
                    active[it.player]?.viewers?.get(it.player)?.dialogue?.input(it)
                }
        }
        node.addListener(PlayerSpawnEvent::class.java) { leave(it.player) }
        node.addListener(PlayerDisconnectEvent::class.java) {
            synchronized(cameraLock) {
                packed.remove(it.player)
                leave(it.player)
            }
        }
    }

    internal fun confirmPack(player: Player, state: DialoguePackReadiness.State): Unit =
        synchronized(cameraLock) {
            if (manager == null) return
            scene.dialogues.confirmPack(
                player,
                state.copy(ready = state.ready && state.pin == packPin),
            )
            if (state.ready && state.pin == packPin) packed.add(player)
            else if (packed.remove(player) && active[player]?.viewers?.get(player)?.packed == true)
                leave(player)
        }

    private fun eligible(player: Player) =
        player.isOnline && player.instance === world && allowed(player)

    private fun handle(player: Player, action: String): Unit =
        synchronized(cameraLock) {
            if (manager == null || !eligible(player)) return
            val run = active[player]
            when {
                action == "skip" -> leave(player)
                action == "solo" && run == null -> {
                    queue.remove(player)
                    start(listOf(player))
                }
                action == "join" && run == null -> {
                    queue.add(player)
                    LobbyMessages.text.send(player, LobbyMessage.MARKET_JOIN)
                }
                action == "start" && player in queue -> {
                    val members = queue.filter(::eligible)
                    queue.clear()
                    start(members)
                }
                run != null && action == "pause" -> run.group.pause()
                run != null && action == "resume" -> run.group.resume()
                run != null && action in setOf("gate", "square") ->
                    run.viewers.getValue(player).dialogue.answer(action)
                else -> LobbyMessages.text.send(player, LobbyMessage.MARKET_HELP)
            }
        }

    private fun start(players: List<Player>) {
        val viewers = linkedMapOf<Player, MarketScene.Viewer>()
        try {
            for (p in players) viewers[p] = scene.open(p, p in packed)
            val run = Run(viewers)
            for (p in players) {
                intro?.stop(p)
                active[p] = run
            }
        } catch (failure: Exception) {
            viewers.values.forEach { it.playback.close() }
            logger.warn(
                "Market preview setup failed (viewerCount={}, reason={})",
                players.size,
                failure.javaClass.simpleName,
            )
            players.forEach { LobbyMessages.text.send(it, LobbyMessage.MARKET_FAILED) }
        }
    }

    fun leave(player: Player): Unit =
        synchronized(cameraLock) {
            queue.remove(player)
            stopPlayback(player)
        }

    /** Automatic intros must leave a pending group invitation intact. */
    fun stopPlayback(player: Player): Unit =
        synchronized(cameraLock) {
            val run = active.remove(player) ?: return
            val viewer = run.viewers.remove(player) ?: return
            try {
                viewer.playback.skip()
            } catch (failure: Exception) {
                logger.warn(
                    "Market viewer cleanup failed (playerId={}, reason={})",
                    player.uuid,
                    failure.javaClass.simpleName,
                )
            }
        }

    // Only the first remaining viewer advances the group. A departing viewer hands off the clock.
    private fun tick(player: Player): Unit =
        synchronized(cameraLock) {
            val run = active[player] ?: return
            if (player.instance !== world || !player.isOnline) return leave(player)
            if (run.viewers.keys.first() !== player) return
            try {
                run.group.tick(now())
                run.viewers.values.forEach { it.dialogue.tick() }
            } catch (failure: Exception) {
                logger.warn(
                    "Market playback failed (viewerCount={}, reason={})",
                    run.viewers.size,
                    failure.javaClass.simpleName,
                )
            } finally {
                for ((viewer, state) in run.viewers.toMap()) {
                    val result = state.playback.result ?: continue
                    leave(viewer)
                    if (result == Result.FAILED && viewer.isOnline)
                        LobbyMessages.text.send(viewer, LobbyMessage.MARKET_FAILED)
                }
            }
        }

    override fun close(): Unit =
        synchronized(cameraLock) {
            manager?.unregister(command)
            manager = null
            queue.clear()
            packed.clear()
            active.keys.toList().forEach(::leave)
            scene.closeDialogues()
        }

    companion object {
        private val logger = LoggerFactory.getLogger(MarketRuntime::class.java)

        fun load(
            root: Path,
            world: Instance,
            packPin: String?,
            intro: LobbyIntro? = null,
            hotbarFont: Boolean = false,
            allowed: (Player) -> Boolean,
        ): MarketRuntime? {
            val result = SceneStore(root.resolve("cinematics/scenes")).load("market")
            if (result.problem?.code == SceneError.NOT_FOUND) return null
            return try {
                MarketRuntime(
                    MarketScene(requireNotNull(result.document), hotbarFont),
                    world,
                    packPin,
                    allowed,
                    intro,
                )
            } catch (failure: IllegalArgumentException) {
                logger.warn(
                    "Market preview disabled (sceneId=market, reason={})",
                    result.problem?.code ?: "unsupported_binding",
                )
                null
            }
        }
    }
}
