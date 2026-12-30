package gg.grounds.minestom.lobby.feature.cinematic

import gg.grounds.cinematic.actor.ActorSource
import gg.grounds.cinematic.asset.SceneDocument
import gg.grounds.cinematic.core.Vec3
import gg.grounds.cinematic.dialogue.ReplyKind
import gg.grounds.cinematic.minestom.playback.DisplayCamera
import gg.grounds.cinematic.minestom.playback.Playback
import gg.grounds.cinematic.scene.Transition
import gg.grounds.cinematic.story.DecisionEnd
import gg.grounds.cinematic.story.DecisionRule
import gg.grounds.minestom.lobby.feature.dialogue.CinematicDialogues
import kotlin.math.abs
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Player

/** Bind once so every viewer in a group starts with the same compiled plan. */
internal class CinematicScene(private val document: SceneDocument) {
    val id = document.id
    private val pivot = document.template?.origin ?: document.plan.sample(0.0).position
    private val entry = document.chapters.getValue(id)
    // CueTrack owns the entire post-effect list until the client fade and its grace period end.
    private val fadeEnd =
        entry.sequence.shots
            .first()
            .cues[0]
            ?.takeIf { it.transition == Transition.FADE_IN }
            ?.let { it.effects.durationMs / 1000.0 + 0.15 } ?: 0.0

    // A map preview uses its authored coordinates and defaults. Templates only need
    // instantiation when a caller overrides slots or relocates the scene.
    init {
        for ((key, chapter) in document.chapters) {
            require(chapter.rule == DecisionRule.INDIVIDUAL)
            require(
                document.graph.scenes.getValue(key).plan.stage.actors.all {
                    it.reference == "guard" && it.source == ActorSource.MODEL
                }
            )
            require(chapter.audio.all { sceneSound(it.asset) != null })
        }
    }

    class Viewer(val playback: Playback, val dialogue: SceneDialogue, val packed: Boolean)

    fun open(player: Player, packed: Boolean, dialogues: CinematicDialogues): Viewer {
        val visuals = sceneEffects(player, packed, pivot, fadeEnd)
        require(document.checkVisuals(visuals) == null)
        val terrain =
            object : DisplayCamera.Terrain {
                override fun ready(position: Pos): Boolean {
                    val radius = player.effectiveViewDistance()
                    return abs(position.chunkX() - player.position.chunkX()) <= radius &&
                        abs(position.chunkZ() - player.position.chunkZ()) <= radius &&
                        player.instance?.getChunkAt(position)?.isLoaded == true
                }

                override fun close() {}
            }
        val playback = Playback.sequence(document.plan, Vec.ZERO, player, terrain, packed)
        try {
            val dialogue = SceneDialogue(player, dialogues, id)
            fun track(key: String) =
                document.chapters.getValue(key).let { chapter ->
                    dialogue.track(document.graph.scenes.getValue(key).plan, chapter.dialogue) {
                        reply ->
                        if (reply.kind == ReplyKind.TIMEOUT) playback.decide(DecisionEnd.TIMEOUT)
                        else if (reply.kind == ReplyKind.CANCELLED)
                            playback.decide(DecisionEnd.CANCELLED)
                        else reply.answer?.let(playback::choose)
                    }
                }
            playback.bindActors(
                { role ->
                    require(role.source == ActorSource.MODEL && role.reference == "guard")
                    MarketGuard(player)
                },
                { _, _, _ ->
                    player.position.let { Vec3(it.x(), it.y() + player.eyeHeight, it.z()) }
                },
            )
            playback.bindStory(document.graph, ::track)
            playback.bindVisuals {
                document.chapters.getValue(playback.currentScene ?: id).visuals.open(visuals)
            }
            playback.bindAudio { plan ->
                sceneSounds(
                    player,
                    plan,
                    document.chapters.getValue(playback.currentScene ?: id).audio,
                )
            }
            playback.bindDialogue(track(id))
            return Viewer(playback, dialogue, packed)
        } catch (failure: Exception) {
            playback.close()
            throw failure
        }
    }
}
