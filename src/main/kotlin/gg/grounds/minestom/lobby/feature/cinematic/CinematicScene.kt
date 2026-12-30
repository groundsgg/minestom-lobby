package gg.grounds.minestom.lobby.feature.cinematic

import gg.grounds.cinematic.asset.SceneDocument
import gg.grounds.cinematic.minestom.playback.DisplayCamera
import gg.grounds.cinematic.minestom.playback.Playback
import gg.grounds.cinematic.scene.Transition
import gg.grounds.cinematic.story.DecisionRule
import gg.grounds.minestom.lobby.feature.dialogue.CinematicDialogues
import kotlin.math.abs
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Player

/** Bind once so every viewer in a group starts with the same compiled plan. */
internal class CinematicScene(
    private val document: SceneDocument,
    private val actors: CinematicActors = CinematicActors(),
) {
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
            document.graph.scenes.getValue(key).plan.stage.actors.forEach(actors::validate)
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
            playback.bindScene(
                document,
                dialogue.providers({ role -> actors.bind(player, role) }, visuals),
            )
            return Viewer(playback, dialogue, packed)
        } catch (failure: Exception) {
            playback.close()
            throw failure
        }
    }
}
