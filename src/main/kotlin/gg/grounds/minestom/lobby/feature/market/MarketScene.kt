package gg.grounds.minestom.lobby.feature.market

import gg.grounds.cinematic.actor.ActorSource
import gg.grounds.cinematic.asset.SceneDocument
import gg.grounds.cinematic.core.Vec3
import gg.grounds.cinematic.dialogue.ReplyKind
import gg.grounds.cinematic.minestom.playback.DisplayCamera
import gg.grounds.cinematic.minestom.playback.Playback
import gg.grounds.cinematic.scene.Transition
import gg.grounds.cinematic.story.DecisionEnd
import gg.grounds.cinematic.story.DecisionRule
import gg.grounds.cinematic.template.SceneActor
import gg.grounds.cinematic.template.TemplateBindings
import gg.grounds.minestom.lobby.feature.dialogue.CinematicDialogues
import kotlin.math.abs
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Player

/** Bind once so every viewer in a group starts with the same compiled plan. */
internal class MarketScene(private val document: SceneDocument, hotbarFont: Boolean = false) {
    private val host = lazy { CinematicDialogues(hotbarFont) }
    val dialogues by host

    fun closeDialogues() {
        if (host.isInitialized()) dialogues.close()
    }

    private val id = document.id
    private val pivot = requireNotNull(document.template).origin
    private val entry = document.chapters.getValue(id)
    private val question = requireNotNull(entry.dialogue.lastOrNull())
    // CueTrack owns the entire post-effect list until the client fade and its grace period end.
    private val fadeEnd =
        entry.sequence.shots
            .first()
            .cues[0]
            ?.takeIf { it.transition == Transition.FADE_IN }
            ?.let { it.effects.durationMs / 1000.0 + 0.15 } ?: 0.0
    private val story =
        document.instantiate(
            pivot,
            0.0,
            TemplateBindings()
                .actor("host", SceneActor(ActorSource.MODEL, "guard"))
                .text("question", question.text)
                .position("door", pivot),
        )

    init {
        val choices = setOf("gate", "square")
        require(entry.branches.keys == choices && question.choices.map { it.id }.toSet() == choices)
        for ((key, chapter) in story.chapters) {
            require(document.chapters.getValue(key).rule == DecisionRule.INDIVIDUAL)
            require(
                chapter.plan.stage.actors.all {
                    it.id == "guard" && it.reference == "guard" && it.source == ActorSource.MODEL
                }
            )
            require(chapter.audio.all { it.asset in setOf("gate", "step") })
            require(chapter.dialogue.flatMap { it.choices }.all { it.id in choices })
        }
    }

    class Viewer(val playback: Playback, val dialogue: MarketDialogue, val packed: Boolean)

    fun open(player: Player, packed: Boolean): Viewer {
        val visuals = marketEffects(player, packed, pivot, fadeEnd)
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
        val playback =
            Playback.sequence(story.chapters.getValue(id).plan, Vec.ZERO, player, terrain, packed)
        try {
            val dialogue = MarketDialogue(player, dialogues)
            fun track(key: String) =
                story.chapters.getValue(key).let { chapter ->
                    dialogue.track(chapter.plan, chapter.dialogue) { reply ->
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
            playback.bindStory(story.graph, ::track)
            playback.bindVisuals {
                story.visuals.getValue(playback.currentScene ?: id).open(visuals)
            }
            playback.bindAudio { plan ->
                marketSounds(
                    player,
                    plan,
                    story.chapters.getValue(playback.currentScene ?: id).audio,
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
