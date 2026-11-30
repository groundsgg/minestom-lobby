package gg.grounds.minestom.lobby.feature.guide.speech

import java.time.Duration
import java.util.UUID
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class GuideRecordedSpeechOutputTest {
    private class Fixture {
        var valid = true
        val played = mutableListOf<String>()
        val stopped = mutableListOf<String>()
        val scheduled = mutableListOf<Runnable>()
        val output =
            GuideRecordedSpeechOutput(
                { valid },
                { played.add(it.soundKey) },
                { stopped.add(it) },
                { delay, task ->
                    assertEquals(Duration.ofSeconds(3), delay)
                    scheduled.add(task)
                    AutoCloseable {}
                },
            )

        fun visit(number: Long) = GuideRecordedVisit(UUID(0, 1), number, "start")

        val voice = GuideUtterance("welcome", "dialogue:guide/language/v03/welcome", 3_000_000_000)
    }

    @Test
    fun `natural completion leaves the same visit unreplayed without truncating sound`() {
        val f = Fixture()
        f.output.start(f.visit(1), f.voice)
        f.output.start(f.visit(1), f.voice)
        assertEquals(listOf(f.voice.soundKey), f.played)
        assertTrue(f.stopped.isEmpty())
        f.scheduled.single().run()
        assertFalse(f.output.isSpeaking)
        assertTrue(
            f.stopped.isEmpty(),
            "Natural clip completion must not send an early stop packet",
        )
        f.output.start(f.visit(1), f.voice)
        assertEquals(1, f.played.size)
    }

    @Test
    fun `late old completion and interruption never stop a new visit using the same sound key`() {
        val f = Fixture()
        f.output.start(f.visit(1), f.voice)
        val oldCompletion = f.scheduled.single()
        f.output.start(f.visit(2), f.voice)
        assertEquals(1, f.stopped.size)
        oldCompletion.run()
        f.output.stop(f.visit(1))
        assertTrue(f.output.isSpeaking)
        assertEquals(1, f.stopped.size)
        f.output.stop(f.visit(2))
        assertFalse(f.output.isSpeaking)
        assertEquals(2, f.stopped.size)
        f.output.start(f.visit(2), f.voice)
        assertEquals(2, f.played.size)
    }

    @Test
    fun `recipient outputs have independent state and an invalid connection cannot start`() {
        val one = Fixture()
        val two = Fixture()
        one.output.start(one.visit(1), one.voice)
        two.output.start(two.visit(1), two.voice)
        one.output.close()
        assertTrue(two.output.isSpeaking)
        assertTrue(two.stopped.isEmpty())
        one.output.start(one.visit(2), one.voice)
        assertEquals(1, one.played.size)
        two.valid = false
        two.output.start(two.visit(2), two.voice)
        assertEquals(1, two.played.size)
        two.output.close()
        assertEquals(1, two.stopped.size)
    }

    @Test
    fun `failed playback cannot leave an owned sound or scheduled lifetime`() {
        var scheduled = false
        val output =
            GuideRecordedSpeechOutput(
                { true },
                { error("connection expired") },
                {},
                { _, _ ->
                    scheduled = true
                    AutoCloseable {}
                },
            )
        output.start(
            GuideRecordedVisit(UUID(0, 1), 1, "start"),
            GuideUtterance("welcome", "dialogue:guide/language/v03/welcome", 3_000_000_000),
        )
        assertFalse(output.isSpeaking)
        assertFalse(scheduled)
    }
}
