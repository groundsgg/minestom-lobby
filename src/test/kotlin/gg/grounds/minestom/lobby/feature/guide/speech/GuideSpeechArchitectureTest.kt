package gg.grounds.minestom.lobby.feature.guide.speech

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GuideSpeechArchitectureTest {
    @Test
    fun `Guide speech content never owns Minestom audio transport or schedulers`() {
        val directory = Path.of("src/main/kotlin/gg/grounds/minestom/lobby/feature/guide/speech")
        val violations =
            Files.walk(directory).use { paths ->
                paths
                    .filter { it.toString().endsWith(".kt") }
                    .toList()
                    .filter { path ->
                        val source = Files.readString(path)
                        listOf("net.minestom.server.", ".playSound(", ".stopSound(", "TaskSchedule")
                            .any { it in source }
                    }
            }
        assertTrue(
            violations.isEmpty(),
            "Playback belongs to Dialogue SDK, not Guide content: $violations",
        )
    }
}
