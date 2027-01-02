package gg.grounds.minestom.lobby.feature.cinematic

import gg.grounds.cinematic.asset.SceneStore
import gg.grounds.cinematic.asset.SceneValidator
import gg.grounds.cinematic.minestom.playback.DisplayCamera
import gg.grounds.cinematic.minestom.playback.Playback
import gg.grounds.cinematic.scene.CompiledCinematic
import gg.grounds.cinematic.validation.SceneError
import gg.grounds.lobby.CosmeticRestriction
import gg.grounds.minestom.lobby.integration.LobbyMessage
import gg.grounds.minestom.lobby.integration.LobbyMessages
import gg.grounds.minestom.lobby.world.LobbyMapSource
import java.nio.file.Path
import java.util.UUID
import net.kyori.adventure.resource.ResourcePackStatus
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
    private class Readiness {
        var loaded = false
        var requested = false
        val pending = mutableSetOf<UUID>()
        val failed = mutableSetOf<UUID>()
    }

    private val readiness = mutableMapOf<Player, Readiness>()
    private val sessions = mutableMapOf<Player, Playback>()
    private var closed = false
    private var manager: CommandManager? = null
    private val command =
        Command("intro").apply {
            setDefaultExecutor { sender, _ ->
                if (sender is Player) replay(sender)
                else LobbyMessages.text.send(sender, LobbyMessage.PLAYERS_ONLY)
            }
        }

    /** Register each lobby-owned pack before offering it, even during configuration. */
    @Synchronized
    fun expectPack(player: Player, id: UUID) {
        if (closed) return
        val state = readiness.getOrPut(player) { Readiness() }
        state.failed.remove(id)
        state.pending.add(id)
    }

    fun register(
        node: EventNode<Event>,
        commands: CommandManager,
        beforeStart: (Player) -> Unit = {},
    ) {
        commands.register(command)
        manager = commands
        node.addListener(PlayerSpawnEvent::class.java) { event ->
            synchronized(this) {
                stop(event.player)
                if (!closed && event.player.instance === world) {
                    val state = readiness.getOrPut(event.player) { Readiness() }
                    state.loaded = false
                    state.requested = event.isFirstSpawn
                }
            }
        }
        node.addListener(PlayerLoadedEvent::class.java) { event ->
            synchronized(this) { readiness[event.player]?.loaded = true }
        }
        node.addListener(PlayerResourcePackStatusEvent::class.java) { event ->
            synchronized(this) {
                val state = readiness[event.player] ?: return@synchronized
                if (
                    !event.status.intermediate() &&
                        state.pending.remove(event.packUuid) &&
                        event.status != ResourcePackStatus.SUCCESSFULLY_LOADED
                ) {
                    state.failed.add(event.packUuid)
                    state.requested = false
                }
            }
        }
        node.addListener(PlayerTickEvent::class.java) { tick(it.player, beforeStart) }
        node.addListener(PlayerInputEvent::class.java) {
            if (it.hasPressedShiftKey()) stop(it.player)
        }
        node.addListener(PlayerMoveEvent::class.java) { event ->
            synchronized(this) { if (event.player in sessions) event.isCancelled = true }
        }
        node.addListener(PlayerDisconnectEvent::class.java) { event ->
            synchronized(this) {
                readiness.remove(event.player)
                stop(event.player)
            }
        }
    }

    @Synchronized
    private fun replay(player: Player) {
        val state = readiness[player] ?: return
        if (player in sessions) return
        if (state.failed.isNotEmpty()) {
            LobbyMessages.text.send(player, LobbyMessage.INTRO_PACK_FAILED)
            return
        }
        state.requested = true
    }

    @Synchronized
    private fun play(player: Player, beforeStart: (Player) -> Unit) {
        if (closed || player.instance !== world || !player.isOnline || player in sessions) return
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
        val playback = Playback.sequence(plan, Vec.ZERO, player, terrain)
        beforeStart(player)
        sessions[player] = playback
        CosmeticRestriction.CAMERA.set(player, true)
        player.sendActionBar(LobbyMessages.text.render(LobbyMessage.INTRO_HINT, player))
    }

    @Synchronized
    private fun tick(player: Player, beforeStart: (Player) -> Unit) {
        val state = readiness[player]
        if (
            state != null &&
                state.requested &&
                state.loaded &&
                state.pending.isEmpty() &&
                state.failed.isEmpty()
        ) {
            state.requested = false
            play(player, beforeStart)
        }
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
            if (playback.result != null && sessions.remove(player, playback))
                CosmeticRestriction.CAMERA.set(player, false)
        }
    }

    @Synchronized
    fun stop(player: Player) {
        readiness[player]?.requested = false
        val playback = sessions.remove(player) ?: return
        CosmeticRestriction.CAMERA.set(player, false)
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
            readiness.clear()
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
