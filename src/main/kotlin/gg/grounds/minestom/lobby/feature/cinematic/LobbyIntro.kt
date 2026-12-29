package gg.grounds.minestom.lobby.feature.cinematic

import gg.grounds.cinematic.asset.SceneStore
import gg.grounds.cinematic.asset.SceneValidator
import gg.grounds.cinematic.minestom.playback.DisplayCamera
import gg.grounds.cinematic.minestom.playback.Playback
import gg.grounds.cinematic.scene.CompiledCinematic
import gg.grounds.cinematic.validation.SceneError
import gg.grounds.minestom.lobby.integration.LobbyMessage
import gg.grounds.minestom.lobby.integration.LobbyMessages
import gg.grounds.minestom.lobby.world.LobbyMapSource
import java.nio.file.Path
import net.minestom.server.command.CommandManager
import net.minestom.server.command.builder.Command
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Player
import net.minestom.server.event.Event
import net.minestom.server.event.EventNode
import net.minestom.server.event.player.*
import net.minestom.server.instance.Instance
import org.slf4j.LoggerFactory

/** Camera-only preview. The player stays at spawn and keeps the normal lobby chunk subscription. */
internal class LobbyIntro(
    private val world: Instance,
    private val spawn: Pos,
    private val plan: CompiledCinematic,
    private val now: () -> Long = System::nanoTime,
) : AutoCloseable {
    private val waiting = mutableSetOf<Player>()
    private val sessions = mutableMapOf<Player, Playback>()
    private var closed = false
    private var manager: CommandManager? = null
    private val command =
        Command("intro").apply {
            setDefaultExecutor { sender, _ ->
                if (sender is Player) play(sender)
                else LobbyMessages.text.send(sender, LobbyMessage.PLAYERS_ONLY)
            }
        }

    /** Client readiness is separate from the server spawn, particularly on a cold join. */
    fun register(node: EventNode<Event>, commands: CommandManager) {
        commands.register(command)
        manager = commands
        node.addListener(PlayerSpawnEvent::class.java) { event ->
            synchronized(this) {
                stop(event.player)
                if (!closed && event.isFirstSpawn && event.player.instance === world)
                    waiting.add(event.player)
            }
        }
        node.addListener(PlayerLoadedEvent::class.java) { event ->
            synchronized(this) { if (waiting.remove(event.player)) play(event.player) }
        }
        node.addListener(PlayerTickEvent::class.java) { tick(it.player) }
        node.addListener(PlayerInputEvent::class.java) {
            if (it.hasPressedShiftKey()) stop(it.player)
        }
        node.addListener(PlayerMoveEvent::class.java) { event ->
            synchronized(this) { if (event.player in sessions) event.isCancelled = true }
        }
        node.addListener(PlayerDisconnectEvent::class.java) { stop(it.player) }
    }

    @Synchronized
    private fun play(player: Player) {
        if (closed || player.instance !== world || !player.isOnline || player in sessions) return
        waiting.remove(player)
        if (player.position.distance(spawn) > 6.0) {
            LobbyMessages.text.send(player, LobbyMessage.INTRO_RANGE)
            return
        }
        val terrain =
            object : DisplayCamera.Terrain {
                override fun ready(position: Pos): Boolean {
                    val radius = player.effectiveViewDistance()
                    return kotlin.math.abs(position.chunkX() - player.position.chunkX()) <=
                        radius &&
                        kotlin.math.abs(position.chunkZ() - player.position.chunkZ()) <= radius &&
                        world.getChunkAt(position)?.isLoaded == true
                }

                override fun close() {}
            }
        sessions[player] = Playback.sequence(plan, Vec.ZERO, player, terrain)
        player.sendActionBar(LobbyMessages.text.render(LobbyMessage.INTRO_HINT, player))
    }

    @Synchronized
    private fun tick(player: Player) {
        val playback = sessions[player] ?: return
        try {
            playback.tick(now())
        } catch (failure: Exception) {
            logger.warn(
                "Lobby intro playback failed (playerId={}, reason={})",
                player.uuid,
                failure.javaClass.simpleName,
            )
            stop(player)
        } finally {
            if (playback.result != null) sessions.remove(player, playback)
        }
    }

    @Synchronized
    fun stop(player: Player) {
        waiting.remove(player)
        val playback = sessions.remove(player) ?: return
        try {
            playback.skip()
        } catch (failure: Exception) {
            logger.warn(
                "Lobby intro cleanup failed (playerId={}, reason={})",
                player.uuid,
                failure.javaClass.simpleName,
            )
        }
    }

    override fun close() {
        synchronized(this) {
            closed = true
            waiting.clear()
            sessions.keys.toList().forEach(::stop)
        }
        manager?.unregister(command)
        manager = null
    }

    companion object {
        private val logger = LoggerFactory.getLogger(LobbyIntro::class.java)

        // The Stage map predates scene export. Never apply its camera coordinates to other maps.
        internal fun rewiPreview(source: LobbyMapSource?): Boolean =
            source is LobbyMapSource.Published &&
                source.address == "lobby/mainlobby" &&
                source.version == 23L &&
                source.sha256 == "043246eacdf7b2c0f4cb1fae7429f6156e6107ed552c2330e4f14d257a1dfff7"

        fun load(
            root: Path,
            world: Instance,
            spawn: Pos,
            source: LobbyMapSource? = null,
        ): LobbyIntro? {
            val authored = SceneStore(root.resolve("cinematics/scenes")).load("intro")
            val result =
                if (authored.problem?.code == SceneError.NOT_FOUND && rewiPreview(source)) {
                    val json =
                        LobbyIntro::class
                            .java
                            .getResourceAsStream("/gg/grounds/lobby/cinematics/intro.json")
                            ?.bufferedReader()
                            ?.use { it.readText() } ?: return null
                    SceneValidator().validate("intro", json)
                } else authored
            val document = result.document
            if (document == null) {
                logger.warn(
                    "Lobby intro unavailable (sceneId=intro, reason={}, path={})",
                    result.problem?.code,
                    result.problem?.path,
                )
                return null
            }
            val part = document.chapters.getValue(document.id)
            if (
                document.chapters.size != 1 ||
                    part.automatic != null ||
                    part.dialogue.isNotEmpty() ||
                    part.audio.isNotEmpty() ||
                    part.visuals.layers.isNotEmpty() ||
                    document.template != null ||
                    document.plan.stage.actors.isNotEmpty() ||
                    document.plan.duration > 30.0
            ) {
                logger.warn(
                    "Lobby intro unavailable (sceneId=intro, reason=unsupported_tracks_or_duration)"
                )
                return null
            }
            return LobbyIntro(world, spawn, document.plan)
        }
    }
}
