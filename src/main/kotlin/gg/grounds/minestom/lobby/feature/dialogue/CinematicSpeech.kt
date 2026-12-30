package gg.grounds.minestom.lobby.feature.dialogue

import gg.grounds.cinematic.core.Vec3
import gg.grounds.dialogue.core.definition.DialogueDefinition
import gg.grounds.dialogue.core.runtime.DialogueView
import gg.grounds.dialogue.minestom.*
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player

/**
 * The SDK observes world NPCs directly. HUD sessions have no borrowed world speaker. Forward each
 * visible visit once to the session's recording channel at the cinematic head.
 */
internal class CinematicSpeech(
    private val player: Player,
    private val generation: String,
    private val graph: DialogueDefinition,
    private val recordings: MinestomDialogueRecordedSpeech,
) {
    private var visit: Long? = null
    private var locale: String? = null
    private var head: Vec3? = null
    private val speaker =
        MinestomSpeakerBinding(
            generation,
            requireNotNull(player.instance),
            {
                val point = head?.let { Pos(it.x, it.y, it.z) } ?: player.position
                MinestomSpeakerBinding.AnchorSnapshot(point, point.yaw(), point, player.isOnline)
            },
        )

    fun update(view: DialogueView, hud: Boolean, position: Vec3?) {
        head = position
        if (
            !hud ||
                (view.state != DialogueView.State.REVEALING &&
                    view.state != DialogueView.State.WAITING_FOR_INPUT)
        ) {
            stop()
            return
        }
        if (visit == view.nodeVisitId) {
            if (locale != view.localeTag) stop()
            return
        }
        stop()
        val message = graph.nodes[view.nodeId] as? DialogueDefinition.Message ?: return
        visit = view.nodeVisitId
        locale = view.localeTag
        recordings.onMessagePresented(MinestomDialogueMessageEvent(view, message.speaker, speaker))
    }

    fun stop() {
        if (visit != null) recordings.stopCurrent()
    }
}
