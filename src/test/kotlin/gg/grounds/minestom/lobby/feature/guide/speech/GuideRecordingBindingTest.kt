package gg.grounds.minestom.lobby.feature.guide.speech

import gg.grounds.dialogue.core.runtime.*
import gg.grounds.dialogue.core.validation.ContentPin
import gg.grounds.dialogue.minestom.*
import gg.grounds.minestom.lobby.feature.dialogue.StageDialogueAssets
import gg.grounds.minestom.lobby.feature.guide.LobbyGuideContent
import gg.grounds.minestom.lobby.scene.RendererFixture
import java.util.UUID
import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import net.minestom.server.network.packet.server.play.SoundEffectPacket
import net.minestom.server.network.packet.server.play.StopSoundPacket
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class GuideRecordingBindingTest {
    @Test
    fun `fixed speech is private content pinned and survives natural typewriter stop`() {
        RendererFixture().use { fixture ->
            val player = fixture.player(Pos.ZERO)
            val neighbor = fixture.player(Pos.ZERO)
            val pin = ContentPin("0".repeat(64))
            val catalogue =
                checkNotNull(GuideUtteranceCatalogue.load(StageDialogueAssets.load().entries()))
            val listener =
                MinestomDialogueRecordedSpeech(
                    player,
                    fixture.instance,
                    pin,
                    { true },
                    { event ->
                        catalogue
                            .resolve(
                                "grounds:lobby-guide",
                                event.speakerRole,
                                event.view.nodeId,
                                event.view.localeTag,
                                event.view.text,
                            )
                            ?.let {
                                MinestomDialogueRecording(
                                    it.soundKey,
                                    java.time.Duration.ofNanos(it.durationNanos),
                                )
                            }
                    },
                )
            val speaker =
                MinestomSpeakerBinding("guide", fixture.instance) {
                    MinestomSpeakerBinding.AnchorSnapshot(Pos.ZERO, 0f, Pos(0.0, 1.6, 0.0), true)
                }
            fun event(
                locale: String = "en",
                role: String = "guide",
                content: ContentPin = pin,
                visit: Long = 1,
            ) =
                MinestomDialogueMessageEvent(
                    DialogueView(
                        UUID(0, 1),
                        content,
                        "start",
                        visit,
                        DialogueView.State.REVEALING,
                        1,
                        1,
                        locale,
                        role,
                        LobbyGuideContent.texts.locales.getValue(locale).getValue("welcome"),
                        emptyList(),
                        null,
                        50,
                        1,
                        DialogueView.HintPhase.REVEAL,
                        "",
                        null,
                    ),
                    role,
                    speaker,
                )
            fun sounds() = player.connection.packets.filterIsInstance<SoundEffectPacket>()
            fun stops() = player.connection.packets.filterIsInstance<StopSoundPacket>()
            listener.onMessagePresented(event(role = "other"))
            listener.onMessagePresented(event(content = ContentPin("1".repeat(64))))
            assertTrue(sounds().isEmpty())
            val message = event(visit = 2)
            listener.onMessagePresented(message)
            listener.onStop(MinestomDialogueSpeechListener.StopReason.PAUSED)
            listener.onMessagePresented(event(locale = "de", visit = 2))
            assertEquals(1, sounds().size)
            assertTrue(stops().isEmpty())
            assertTrue(
                neighbor.connection.packets.none {
                    it is SoundEffectPacket || it is StopSoundPacket
                }
            )
            listener.onMessageInterrupted(
                MinestomDialogueMessageInterruption(
                    message,
                    MinestomDialogueMessageInterruption.Reason.MANUAL_REVEAL,
                )
            )
            assertEquals(1, stops().size)
            listener.onMessagePresented(message)
            assertEquals(1, sounds().size)
            listener.onMessagePresented(event(visit = 3))
            assertEquals(2, sounds().size)
            listener.close()
            assertEquals(2, stops().size)
        }
    }

    companion object {
        @BeforeAll
        @JvmStatic
        fun init() {
            MinecraftServer.init()
        }
    }
}
