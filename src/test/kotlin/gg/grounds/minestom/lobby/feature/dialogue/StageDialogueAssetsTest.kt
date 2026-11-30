package gg.grounds.minestom.lobby.feature.dialogue

import gg.grounds.dialogue.minestom.asset.AssetBundle
import gg.grounds.dialogue.minestom.asset.MinecraftPackProfile
import java.io.ByteArrayInputStream
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StageDialogueAssetsTest {
    @Test
    fun `missing or corrupt optional recording discards generation and keeps verified fallback`() {
        val base = "/grounds-dialogue/grounds-26.3/"
        val clip = base + "assets/dialogue/sounds/guide/language/v03/welcome.ogg"
        val fallback = AssetBundle.loadDefault(MinecraftPackProfile.grounds263())
        for (corrupt in listOf(false, true)) {
            val actual =
                StageDialogueAssets.load { path ->
                    if (path == clip) {
                        if (corrupt) ByteArrayInputStream(byteArrayOf(1, 2, 3)) else null
                    } else StageDialogueAssets::class.java.getResourceAsStream(path)
                }
            assertEquals(fallback.pin, actual.pin)
            assertFalse(actual.entries().containsKey("assets/dialogue/guide/utterances.json"))
            assertNotNull(actual.metrics)
        }
    }
}
