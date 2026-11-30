package gg.grounds.minestom.lobby.config

import gg.grounds.minestom.lobby.bootstrap.lobbyRuntimeConfig
import gg.grounds.minestom.lobby.bootstrap.selectedRuntimeProviderIds
import gg.grounds.minestom.lobby.development.stageDialoguePreviewEnabled
import gg.grounds.minestom.lobby.development.stageNpcDemoEnabled
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogueRuntimeVerification
import gg.grounds.minestom.lobby.integration.analyticsEnabled
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class LobbyConfigurationTest {
    @Test
    fun `dialogue presentation retains exact Stage flag defaults and frozen inputs`() {
        val defaults = LobbyConfiguration.capture(emptyMap(), null).dialoguePresentation
        assertTrue(defaults.replaceNpcLabels)
        assertFalse(defaults.faceViewer)
        for ((value, replace, face) in
            listOf(
                Triple("", true, false),
                Triple("true", true, true),
                Triple("false", false, false),
                Triple("TRUE", true, false),
                Triple("FALSE", true, false),
                Triple(" false ", true, false),
                Triple(" true ", true, false),
            )) {
            val env =
                mutableMapOf(
                    "GROUNDS_DIALOGUE_REPLACE_NPC_LABELS" to value,
                    "GROUNDS_DIALOGUE_NPC_FACE_VIEWER" to value,
                )
            val captured = LobbyConfiguration.capture(env, null)
            env.clear()
            assertEquals(replace, captured.dialoguePresentation.replaceNpcLabels, value)
            assertEquals(face, captured.dialoguePresentation.faceViewer, value)
        }
    }

    @Test
    fun `valid pilot-only aggregate selection retains settings without reading capability`(
        @org.junit.jupiter.api.io.TempDir root: java.nio.file.Path
    ) {
        val run = java.util.UUID.fromString("5f679485-b53b-4aa5-b8d3-7fcc7340c6d1")
        val player = java.util.UUID.fromString("9a1a0ccd-9632-4c4d-af5a-94d77a93640b")
        val generator = "d".repeat(64)
        val capability = root.resolve("missing-pilot-capability")
        val selected =
            LobbyConfiguration.capture(
                    mapOf(
                        "GROUNDS_LOD_PILOT_ENABLED" to "true",
                        "GROUNDS_LOD_PILOT_RUN_ID" to run.toString(),
                        "GROUNDS_LOD_PILOT_PLAYERS" to player.toString(),
                        "GROUNDS_LOD_PILOT_GENERATOR_SHA256" to generator,
                        "GROUNDS_LOD_PILOT_CAPABILITY_FILE" to capability.toString(),
                        "MAPS_ENVIRONMENT" to "stage",
                    ),
                    null,
                )
                .lodSettings()
        val pilot = requireNotNull(selected.pilot)
        assertNull(selected.serving)
        assertEquals(run, pilot.run)
        assertEquals(setOf(player), pilot.players)
        assertEquals(generator, pilot.generatorSha256)
        assertFalse(java.nio.file.Files.exists(capability))
    }

    @Test
    fun `valid serving-only aggregate selection retains settings without reading capability`(
        @org.junit.jupiter.api.io.TempDir root: java.nio.file.Path
    ) {
        val generator = "d".repeat(64)
        val capability = root.resolve("missing-serving-capability")
        val selected =
            LobbyConfiguration.capture(
                    mapOf(
                        "GROUNDS_LOD_SERVING_ENABLED" to "true",
                        "GROUNDS_LOD_SERVING_GENERATOR_SHA256" to generator,
                        "GROUNDS_LOD_SERVING_CAPABILITY_FILE" to capability.toString(),
                        "MAPS_ENVIRONMENT" to "stage",
                    ),
                    null,
                )
                .lodSettings()
        assertNull(selected.pilot)
        val serving = requireNotNull(selected.serving)
        assertEquals(generator, serving.generatorSha256)
        assertEquals(java.net.URI("https://api.grounds.gg"), serving.origin)
        assertFalse(java.nio.file.Files.exists(capability))
    }

    @Test
    fun `defaults and blank local and property selections retain original meaning`() {
        val defaults = LobbyConfiguration.capture(emptyMap(), null)
        assertEquals("lobby", defaults.world.localPath)
        assertEquals("https://maps.grounds.gg", defaults.mapDistribution.cdnBase)
        assertEquals("stage", defaults.mapDistribution.environment)
        assertEquals("/tmp/grounds-maps", defaults.mapDistribution.cacheDirectory)
        assertNull(defaults.npcContent.configuredPath)
        val blank =
            LobbyConfiguration.capture(
                mapOf("GROUNDS_LOBBY_MAP_PATH" to "", "GROUNDS_NPC_CONTENT" to "env"),
                "",
            )
        assertEquals("", blank.world.localPath)
        assertEquals("", blank.npcContent.configuredPath)
    }

    @Test
    fun `literal LOD flags select one owner and conflicting modes have no pilot fallback`() {
        listOf(
                emptyMap(),
                mapOf("GROUNDS_LOD_SERVING_ENABLED" to "TRUE"),
                mapOf("GROUNDS_LOD_PILOT_ENABLED" to " true "),
                mapOf("GROUNDS_LOD_SERVING_ENABLED" to "true"),
                mapOf(
                    "GROUNDS_LOD_SERVING_ENABLED" to "true",
                    "GROUNDS_LOD_PILOT_ENABLED" to "true",
                ),
            )
            .forEach { env ->
                val settings = LobbyConfiguration.capture(env, null).lodSettings()
                assertNull(settings.pilot)
                assertNull(settings.serving)
            }
    }

    @Test
    fun `capture freezes inputs and property precedence without parsing optional features`() {
        val env =
            mutableMapOf(
                "GROUNDS_LOBBY_MAP_PATH" to "original-path",
                "GROUNDS_NPC_CONTENT" to "environment-content",
                "MAPS_CDN_BASE" to "invalid URI",
                "GROUNDS_NPC_ADDON_URL" to "invalid addon",
                "GROUNDS_LOD_PILOT_GENERATOR_SHA256" to "invalid digest",
                "ANALYTICS_ENABLED" to " FaLsE ",
                "GROUNDS_BIND_PORT" to "25577",
            )
        val captured = LobbyConfiguration.capture(env, "property-content")
        env.clear()
        env["GROUNDS_NPC_DEMO_ENABLED"] = "true"
        env["GROUNDS_LOD_SERVING_ENABLED"] = "true"
        assertEquals("original-path", captured.world.localPath)
        assertEquals("property-content", captured.npcContent.configuredPath)
        assertEquals("invalid URI", captured.mapDistribution.cdnBase)
        assertFalse(captured.analyticsEnabled())
        assertEquals(25577, captured.runtimeConfig().port)
        assertFalse(captured.developmentSettings().npcDemoEnabled)
        assertNull(captured.lodSettings().pilot)
        assertNull(captured.lodSettings().serving)
        assertEquals(
            listOf("grounds.lobby.navigator", "grounds.chat", "grounds.settings"),
            captured.selectedRuntimeProviderIds(),
        )
    }

    @Test
    fun `config values redact paths URLs tokens and distribution selections`() {
        val sentinel = "private-sentinel"
        val config =
            LobbyConfiguration.capture(
                mapOf(
                    "GROUNDS_LOBBY_MAP" to sentinel,
                    "GROUNDS_LOBBY_MAP_PATH" to sentinel,
                    "MAPS_CDN_BASE" to sentinel,
                    "MAPS_ENVIRONMENT" to sentinel,
                    "MAPS_CACHE_DIR" to sentinel,
                    "NATS_URL" to sentinel,
                    "GROUNDS_DIALOGUE_DISTRIBUTION" to sentinel,
                    "GROUNDS_DIALOGUE_BINDING_SHA256" to sentinel,
                    "GROUNDS_NPC_ADDON_URL" to sentinel,
                    "GROUNDS_NPC_ADDON_SHA1" to sentinel,
                    "GROUNDS_LOD_SERVING_CAPABILITY" to sentinel,
                ),
                sentinel,
            )
        listOf(
                config,
                config.world,
                config.mapDistribution,
                config.pinWatcher,
                config.dialogueDistribution,
                config.npcContent,
                config.npcAddonSelection(),
                config.lodSettings(),
            )
            .forEach { assertFalse(it.toString().contains(sentinel)) }
    }

    @Test
    fun `present blank dialogue pair remains required and denied rather than absent`() {
        val absent = LobbyConfiguration.capture(emptyMap(), null)
        assertFalse(absent.dialogueDistribution.required)
        assertSame(
            LobbyDialogueRuntimeVerification.Unconfigured,
            LobbyDialogueRuntimeVerification.prepare(absent.dialogueDistribution),
        )
        listOf("GROUNDS_DIALOGUE_DISTRIBUTION", "GROUNDS_DIALOGUE_BINDING_SHA256").forEach { key ->
            val config = LobbyConfiguration.capture(mapOf(key to ""), null)
            assertTrue(config.dialogueDistribution.required)
            assertEquals(
                LobbyDialogueRuntimeVerification.Denied("configuration_invalid"),
                LobbyDialogueRuntimeVerification.prepare(config.dialogueDistribution),
            )
        }
    }

    @Test
    fun `independent helper seams ignore unrelated malformed configuration`() {
        val env =
            mapOf(
                "GROUNDS_NPC_DEMO_ENABLED" to "true",
                "GROUNDS_DIALOGUE_STAGE_DEMO_ENABLED" to "true",
                "GROUNDS_NPC_NATIVE_SOLID_POC" to "true",
                "GROUNDS_LOD_SERVING_ENABLED" to "true",
                "GROUNDS_NPC_CONTENT" to "",
            )
        assertNotNull(lobbyRuntimeConfig(env))
        assertEquals(3, selectedRuntimeProviderIds(env).size)
        assertTrue(analyticsEnabled(env))
        assertFalse(stageNpcDemoEnabled(mapOf("GROUNDS_DIALOGUE_STAGE_DEMO_ENABLED" to "true")))
        assertFalse(stageDialoguePreviewEnabled(mapOf("GROUNDS_NPC_DEMO_ENABLED" to "true")))
    }

    @Test
    fun `development switches are literal and preserve guard precedence`() {
        val disabled =
            LobbyConfiguration.capture(
                mapOf(
                    "GROUNDS_NPC_DEMO_ENABLED" to "TRUE",
                    "GROUNDS_DIALOGUE_STAGE_DEMO_ENABLED" to " true ",
                    "GROUNDS_NPC_NATIVE_SOLID_POC" to "1",
                ),
                null,
            )
        assertEquals(
            gg.grounds.minestom.lobby.development.LobbyDevelopmentSettings(false, false, false),
            disabled.developmentSettings(),
        )
        val failure =
            assertThrows(IllegalArgumentException::class.java) {
                LobbyConfiguration.capture(
                        mapOf(
                            "GROUNDS_NPC_DEMO_ENABLED" to "true",
                            "GROUNDS_DIALOGUE_STAGE_DEMO_ENABLED" to "true",
                        ),
                        null,
                    )
                    .developmentSettings()
            }
        assertEquals("NPC demo may only activate on Stage", failure.message)
    }
}
