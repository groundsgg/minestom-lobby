package gg.grounds.minestom.lobby.feature.guide.speech

import gg.grounds.dialogue.core.validation.ContentPin
import gg.grounds.dialogue.minestom.*
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.sound.SoundStop
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance
import net.minestom.server.timer.TaskSchedule

/** A fixed recording belongs to one validated message and one concrete player connection. */
internal class GuideRecordedSpeechListener(
    player: Player,
    instance: Instance,
    position: Pos,
    private val dialogueId: String,
    private val speakerRole: String,
    private val contentPin: ContentPin,
    valid: () -> Boolean,
    private val catalogue: GuideUtteranceCatalogue,
) : MinestomDialogueMessageListener, AutoCloseable {
    private val connection = player.playerConnection

    private fun sameConnection(player: Player): Boolean =
        player.playerConnection === connection && player.isOnline

    private val output =
        GuideRecordedSpeechOutput(
            { valid() && sameConnection(player) && player.instance === instance },
            { voice ->
                if (sameConnection(player) && player.instance === instance) {
                    player.playSound(
                        Sound.sound(Key.key(voice.soundKey), Sound.Source.VOICE, .8f, 1f),
                        position.x(),
                        position.y() + 1.6,
                        position.z(),
                    )
                }
            },
            { key ->
                if (sameConnection(player))
                    player.stopSound(SoundStop.namedOnSource(Key.key(key), Sound.Source.VOICE))
            },
            { delay, runnable ->
                val task =
                    player
                        .scheduler()
                        .buildTask(runnable)
                        .delay(TaskSchedule.duration(delay))
                        .schedule()
                AutoCloseable { task.cancel() }
            },
        )

    private fun visit(event: MinestomDialogueMessageEvent) =
        GuideRecordedVisit(event.view.sessionId, event.view.nodeVisitId, event.view.nodeId)

    override fun onMessagePresented(event: MinestomDialogueMessageEvent) {
        if (event.speakerRole != speakerRole || event.view.contentPin != contentPin) return
        val view = event.view
        val voice =
            catalogue.resolve(dialogueId, speakerRole, view.nodeId, view.localeTag, view.text)
                ?: return
        output.start(visit(event), voice)
    }

    override fun onMessageInterrupted(event: MinestomDialogueMessageInterruption) {
        if (event.message.speakerRole == speakerRole && event.message.view.contentPin == contentPin)
            output.stop(visit(event.message))
    }

    // These legacy callbacks describe typewriter effects, not the lifetime of a recording.
    override fun onRevealed(event: MinestomDialogueSpeechEvent) = Unit

    override fun onStop(reason: MinestomDialogueSpeechListener.StopReason) = Unit

    fun invalidate(@Suppress("UNUSED_PARAMETER") locale: String? = null) = output.stopCurrent()

    override fun close() = output.close()
}
