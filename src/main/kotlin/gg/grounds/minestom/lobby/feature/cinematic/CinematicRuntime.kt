package gg.grounds.minestom.lobby.feature.cinematic

import gg.grounds.cinematic.asset.SceneStore
import gg.grounds.cinematic.minestom.playback.PlaybackGroup
import gg.grounds.cinematic.minestom.playback.Result
import gg.grounds.cinematic.validation.SceneError
import gg.grounds.lobby.CosmeticRestriction
import gg.grounds.minestom.lobby.feature.dialogue.CinematicDialogues
import gg.grounds.minestom.lobby.feature.dialogue.DialoguePackReadiness
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogues
import gg.grounds.minestom.lobby.integration.LobbyMessage
import gg.grounds.minestom.lobby.integration.LobbyMessages
import java.nio.file.Files
import java.nio.file.LinkOption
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
internal class CinematicRuntime(
    private val scenes: Map<String, CinematicScene>,
    private val world: Instance,
    private val packPin: String?,
    private val allowed: (Player) -> Boolean,
    private val intro: LobbyIntro? = null,
    hotbarFont: Boolean = false,
    dialogueOwner: LobbyDialogues? = null,
    private val now: () -> Long = System::nanoTime,
) : AutoCloseable {
    // Both directions of a camera handoff must use the same monitor. LobbyIntro synchronizes
    // on itself, including when a late pack confirmation enables its pending first spawn.
    private val cameraLock: Any = intro ?: this
    private val queue = linkedMapOf<Player, String>()
    private val host = lazy { CinematicDialogues(hotbarFont, dialogueOwner) }
    internal val dialogues by host
    private val packed = mutableSetOf<Player>()

    private class Run(val sceneId: String, val viewers: MutableMap<Player, CinematicScene.Viewer>) {
        val group = PlaybackGroup(viewers.values.map { it.playback })
    }

    private val active = mutableMapOf<Player, Run>()
    private var manager: CommandManager? = null
    private val previewCommand =
        Command("cineplay").apply {
            setCondition { sender, _ -> sender is Player && allowed(sender) }
            val scene = ArgumentType.Word("scene").from(*scenes.keys.toTypedArray())
            val action =
                ArgumentType.Word("action").from("solo", "join", "start", "pause", "resume", "skip")
            val answer = ArgumentType.Word("choiceId")
            addSyntax(
                { sender, ctx -> if (sender is Player) handle(sender, ctx.get(scene), "solo") },
                scene,
            )
            addSyntax(
                { sender, ctx ->
                    if (sender is Player) handle(sender, ctx.get(scene), ctx.get(action))
                },
                scene,
                action,
            )
            addSyntax(
                { sender, ctx ->
                    if (sender is Player) handle(sender, ctx.get(scene), "answer", ctx.get(answer))
                },
                scene,
                ArgumentType.Literal("answer"),
                answer,
            )
        }

    private val marketCommand =
        Command("market").apply {
            setCondition { sender, _ -> sender is Player && allowed(sender) }
            setDefaultExecutor { sender, _ ->
                if (sender is Player) handle(sender, "market", "solo")
            }
            val action = ArgumentType.Word("action")
            addSyntax(
                { sender, ctx ->
                    if (sender is Player) {
                        val value = ctx.get(action)
                        if (value in setOf("gate", "square"))
                            handle(sender, "market", "answer", value)
                        else handle(sender, "market", value)
                    }
                },
                action,
            )
        }

    fun register(node: EventNode<Event>, commands: CommandManager) {
        commands.register(previewCommand)
        if ("market" in scenes) commands.register(marketCommand)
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
            dialogues.confirmPack(player, state.copy(ready = state.ready && state.pin == packPin))
            if (state.ready && state.pin == packPin) packed.add(player)
            else if (packed.remove(player) && active[player]?.viewers?.get(player)?.packed == true)
                leave(player)
        }

    private fun eligible(player: Player) =
        player.isOnline && player.instance === world && allowed(player)

    private fun handle(
        player: Player,
        sceneId: String,
        action: String,
        answer: String? = null,
    ): Unit =
        synchronized(cameraLock) {
            if (manager == null || !eligible(player)) return
            val scene = scenes[sceneId] ?: return
            val run = active[player]
            if (run != null && run.sceneId != sceneId) return
            when {
                action == "skip" && (run != null || queue[player] == sceneId) -> leave(player)
                action == "solo" && run == null -> {
                    queue.remove(player)
                    start(scene, listOf(player))
                }
                action == "join" && run == null -> {
                    queue[player] = sceneId
                    LobbyMessages.text.send(player, LobbyMessage.CINEMATIC_JOIN, "scene" to sceneId)
                }
                action == "start" && queue[player] == sceneId -> {
                    val members = queue.filterValues { it == sceneId }.keys
                    queue.keys.removeAll(members)
                    start(scene, members.filter(::eligible))
                }
                run != null && action == "pause" -> run.group.pause()
                run != null && action == "resume" -> run.group.resume()
                run != null && action == "answer" && answer != null ->
                    run.viewers.getValue(player).dialogue.answer(answer)
                else ->
                    LobbyMessages.text.send(player, LobbyMessage.CINEMATIC_HELP, "scene" to sceneId)
            }
        }

    private fun start(scene: CinematicScene, players: List<Player>) {
        val viewers = linkedMapOf<Player, CinematicScene.Viewer>()
        try {
            for (p in players) viewers[p] = scene.open(p, p in packed, dialogues)
            val run = Run(scene.id, viewers)
            for (p in players) {
                intro?.stop(p)
                active[p] = run
                CosmeticRestriction.CAMERA.set(p, true)
            }
        } catch (failure: Exception) {
            viewers.values.forEach { it.playback.close() }
            logger.warn(
                "Cinematic preview setup failed (sceneId={}, viewerCount={}, reason={})",
                scene.id,
                players.size,
                failure.javaClass.simpleName,
            )
            players.forEach { LobbyMessages.text.send(it, LobbyMessage.CINEMATIC_FAILED) }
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
            CosmeticRestriction.CAMERA.set(player, false)
            val viewer = run.viewers.remove(player) ?: return
            try {
                viewer.playback.skip()
            } catch (failure: Exception) {
                logger.warn(
                    "Cinematic viewer cleanup failed (playerId={}, reason={})",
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
                    "Cinematic playback failed (viewerCount={}, reason={})",
                    run.viewers.size,
                    failure.javaClass.simpleName,
                )
            } finally {
                for ((viewer, state) in run.viewers.toMap()) {
                    val result = state.playback.result ?: continue
                    leave(viewer)
                    if (result == Result.FAILED && viewer.isOnline)
                        LobbyMessages.text.send(viewer, LobbyMessage.CINEMATIC_FAILED)
                }
            }
        }

    override fun close(): Unit =
        synchronized(cameraLock) {
            manager?.unregister(previewCommand)
            if ("market" in scenes) manager?.unregister(marketCommand)
            manager = null
            queue.clear()
            packed.clear()
            active.keys.toList().forEach(::leave)
            if (host.isInitialized()) dialogues.close()
        }

    companion object {
        private val logger = LoggerFactory.getLogger(CinematicRuntime::class.java)

        fun load(
            root: Path,
            world: Instance,
            packPin: String?,
            intro: LobbyIntro? = null,
            hotbarFont: Boolean = false,
            dialogueOwner: LobbyDialogues? = null,
            actors: CinematicActors = CinematicActors(),
            allowed: (Player) -> Boolean,
        ): CinematicRuntime? {
            val directory = root.resolve("cinematics/scenes")
            if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) return null
            val store = SceneStore(directory)
            val catalogue = linkedMapOf<String, CinematicScene>()
            Files.newDirectoryStream(directory, "*.json").use { files ->
                for (file in files) {
                    val id = file.fileName.toString().removeSuffix(".json")
                    val result = store.load(id)
                    if (result.problem?.code == SceneError.INVALID_ID) continue
                    try {
                        val document = requireNotNull(result.document)
                        val problem =
                            document.checkDialogues { dialogueOwner?.cinematicOutcomes(it) }
                        if (problem != null) {
                            logger.warn(
                                "Cinematic preview disabled (sceneId={}, reason={}, path={})",
                                id,
                                problem.code,
                                problem.path,
                            )
                            continue
                        }
                        catalogue[id] = CinematicScene(document, actors)
                    } catch (failure: IllegalArgumentException) {
                        logger.warn(
                            "Cinematic preview disabled (sceneId={}, reason={}, path={})",
                            id,
                            result.problem?.code ?: "unsupported_binding",
                            result.problem?.path ?: "$",
                        )
                    }
                }
            }
            if (catalogue.isEmpty()) return null
            return CinematicRuntime(
                catalogue.toSortedMap(),
                world,
                packPin,
                allowed,
                intro,
                hotbarFont,
                dialogueOwner,
            )
        }
    }
}
