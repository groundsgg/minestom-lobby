package gg.grounds.minestom.lobby.feature.guide.speech

import com.google.gson.JsonObject
import java.security.MessageDigest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class GuideUtteranceCatalogueTest {
    private val nodes =
        mapOf(
            "welcome" to "start",
            "games" to "games",
            "travel" to "travel",
            "orientation" to "orientation",
            "unavailable" to "menu_unavailable",
            "farewell" to "farewell",
        )

    private fun sha(value: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(value).joinToString("") { "%02x".format(it) }

    private fun assets(mutate: (JsonObject) -> Unit = {}): Map<String, ByteArray> {
        val files = mutableMapOf<String, ByteArray>()
        val messages = JsonObject()
        for ((key, node) in nodes) {
            val payload = key.toByteArray()
            files["assets/dialogue/sounds/guide/language/v03/$key.ogg"] = payload
            messages.add(
                key,
                JsonObject().apply {
                    addProperty("nodeId", node)
                    addProperty("textKey", key)
                    addProperty("groundsText", "Mi vemi ti.")
                    addProperty("spokenText", "Mi vemi ti.")
                    addProperty("soundEvent", "dialogue:guide/language/v03/$key")
                    addProperty("fileSha256", sha(payload))
                    addProperty("durationMillis", 3000)
                    add(
                        "expectedTextSha256",
                        JsonObject().apply {
                            addProperty("de", sha("Deutsch $key".toByteArray()))
                            addProperty("en", sha("English $key".toByteArray()))
                        },
                    )
                },
            )
        }
        val root =
            JsonObject().apply {
                addProperty("schemaVersion", 1)
                addProperty("dialogueId", "grounds:lobby-guide")
                addProperty("speakerRole", "guide")
                addProperty("utteranceVersion", "v03")
                add("messages", messages)
            }
        mutate(root)
        files["assets/dialogue/guide/utterances.json"] = root.toString().toByteArray()
        return files
    }

    @Test
    fun `all six approved nodes resolve the same fixed recording in German and English`() {
        val catalogue = checkNotNull(GuideUtteranceCatalogue.load(assets()))
        for ((key, node) in nodes) {
            val de =
                checkNotNull(
                    catalogue.resolve("grounds:lobby-guide", "guide", node, "de-DE", "Deutsch $key")
                )
            val en =
                checkNotNull(
                    catalogue.resolve("grounds:lobby-guide", "guide", node, "en", "English $key")
                )
            assertEquals(de, en)
            assertEquals("dialogue:guide/language/v03/$key", de.soundKey)
            assertEquals(3_000_000_000L, de.durationNanos)
        }
    }

    @Test
    fun `different story role source text or missing locale never gets unrelated speech`() {
        val catalogue = checkNotNull(GuideUtteranceCatalogue.load(assets()))
        assertNull(catalogue.resolve("authored:guide", "guide", "start", "de", "Deutsch welcome"))
        assertNull(
            catalogue.resolve("grounds:lobby-guide", "mechanic", "start", "de", "Deutsch welcome")
        )
        assertNull(
            catalogue.resolve("grounds:lobby-guide", "guide", "start", "de", "Changed meaning")
        )
        assertNull(
            catalogue.resolve("grounds:lobby-guide", "guide", "start", "fr", "Deutsch welcome")
        )
        assertNull(
            catalogue.resolve(
                "grounds:lobby-guide",
                "guide",
                "unavailable",
                "de",
                "Deutsch unavailable",
            )
        )
    }

    @Test
    fun `corrupt payload wrong mappings unknown fields and fractional duration disable optional audio`() {
        val corrupt = assets().toMutableMap()
        corrupt["assets/dialogue/sounds/guide/language/v03/games.ogg"] = byteArrayOf(9)
        assertNull(GuideUtteranceCatalogue.load(corrupt))
        assertNull(GuideUtteranceCatalogue.load(emptyMap()))
        for (mutation in
            listOf<(JsonObject) -> Unit>(
                { it.addProperty("schemaVersion", 2) },
                { it.addProperty("extra", true) },
                {
                    it.getAsJsonObject("messages")
                        .getAsJsonObject("unavailable")
                        .addProperty("nodeId", "start")
                },
                {
                    it.getAsJsonObject("messages")
                        .getAsJsonObject("welcome")
                        .addProperty("durationMillis", 1.5)
                },
                {
                    it.getAsJsonObject("messages")
                        .getAsJsonObject("welcome")
                        .addProperty("soundEvent", "dialogue:guide/speech/bwa")
                },
            )) assertNull(GuideUtteranceCatalogue.load(assets(mutation)))
    }
}
