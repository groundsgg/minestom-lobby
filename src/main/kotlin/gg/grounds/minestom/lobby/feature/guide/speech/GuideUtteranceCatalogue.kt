package gg.grounds.minestom.lobby.feature.guide.speech

import com.google.gson.JsonParser
import java.security.MessageDigest

internal data class GuideUtterance(
    val textKey: String,
    val soundKey: String,
    val durationNanos: Long,
)

/** Optional, immutable catalogue tied to the same verified asset payload as its recordings. */
internal class GuideUtteranceCatalogue
private constructor(private val entries: Map<String, Entry>) {
    private data class Entry(val utterance: GuideUtterance, val texts: Map<String, String>)

    /** Reveal timing is admitted only for the same canonical, unchanged bundled sentences. */
    fun messageDurations(
        dialogueId: String,
        speakerRole: String,
        localizedTexts: Map<String, Map<String, String>>,
        actualNodes: Map<String, gg.grounds.dialogue.core.definition.DialogueDefinition.Node>,
    ): Map<String, java.time.Duration> {
        if (dialogueId != "grounds:lobby-guide" || speakerRole != "guide") return emptyMap()
        return entries
            .filter { (node, entry) ->
                val message =
                    actualNodes[node]
                        as? gg.grounds.dialogue.core.definition.DialogueDefinition.Message
                message?.speaker == speakerRole &&
                    message.text == entry.utterance.textKey &&
                    entry.texts.all { (locale, hash) ->
                        localizedTexts[locale]?.get(entry.utterance.textKey)?.let {
                            digest(it.toByteArray(Charsets.UTF_8)) == hash
                        } == true
                    }
            }
            .mapValues { (_, entry) -> java.time.Duration.ofNanos(entry.utterance.durationNanos) }
    }

    fun resolve(
        dialogueId: String,
        speakerRole: String,
        node: String,
        locale: String,
        text: String,
    ): GuideUtterance? {
        if (dialogueId != "grounds:lobby-guide" || speakerRole != "guide") return null
        val entry = entries[node] ?: return null
        val sourceHash =
            entry.texts[locale.lowercase(java.util.Locale.ROOT).substringBefore('-')] ?: return null
        return entry.utterance.takeIf { sourceHash == digest(text.toByteArray(Charsets.UTF_8)) }
    }

    companion object {
        const val PATH = "assets/dialogue/guide/utterances.json"
        private val mapping =
            mapOf(
                "welcome" to "start",
                "games" to "games",
                "travel" to "travel",
                "orientation" to "orientation",
                "unavailable" to "menu_unavailable",
                "farewell" to "farewell",
            )
        private val hash = Regex("[0-9a-f]{64}")

        private fun digest(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
                "%02x".format(it)
            }

        fun load(assets: Map<String, ByteArray>): GuideUtteranceCatalogue? {
            val bytes = assets[PATH] ?: return null
            if (bytes.size > 65536) return null
            return try {
                val root = JsonParser.parseString(bytes.toString(Charsets.UTF_8)).asJsonObject
                require(
                    root.keySet() ==
                        setOf(
                            "schemaVersion",
                            "dialogueId",
                            "speakerRole",
                            "utteranceVersion",
                            "messages",
                        )
                )
                require(root["schemaVersion"].asBigDecimal.intValueExact() == 1)
                require(root["dialogueId"].asString == "grounds:lobby-guide")
                require(root["speakerRole"].asString == "guide")
                require(root["utteranceVersion"].asString == "v03")
                val messages = root.getAsJsonObject("messages")
                require(messages.keySet() == mapping.keys)
                val entries =
                    mapping
                        .map { (key, node) ->
                            val row = messages.getAsJsonObject(key)
                            require(
                                row.keySet() ==
                                    setOf(
                                        "nodeId",
                                        "textKey",
                                        "groundsText",
                                        "spokenText",
                                        "soundEvent",
                                        "fileSha256",
                                        "durationMillis",
                                        "expectedTextSha256",
                                    )
                            )
                            require(
                                row["nodeId"].asString == node && row["textKey"].asString == key
                            )
                            val soundKey = "dialogue:guide/language/v03/$key"
                            require(row["soundEvent"].asString == soundKey)
                            require(row["groundsText"].asString.length in 1..4096)
                            require(row["spokenText"].asString.length in 1..4096)
                            val duration = row["durationMillis"].asBigDecimal.intValueExact()
                            require(duration in 250..30000)
                            val payload =
                                assets["assets/dialogue/sounds/guide/language/v03/$key.ogg"]
                            require(payload != null && payload.size in 1..2 * 1024 * 1024)
                            require(
                                row["fileSha256"].asString.matches(hash) &&
                                    digest(payload) == row["fileSha256"].asString
                            )
                            val expectedTexts = row.getAsJsonObject("expectedTextSha256")
                            require(expectedTexts.keySet() == setOf("de", "en"))
                            val texts =
                                expectedTexts.keySet().associateWith { locale ->
                                    expectedTexts[locale].asString.also {
                                        require(it.matches(hash))
                                    }
                                }
                            node to
                                Entry(GuideUtterance(key, soundKey, duration * 1_000_000L), texts)
                        }
                        .toMap()
                GuideUtteranceCatalogue(entries)
            } catch (_: RuntimeException) {
                null
            }
        }
    }
}
