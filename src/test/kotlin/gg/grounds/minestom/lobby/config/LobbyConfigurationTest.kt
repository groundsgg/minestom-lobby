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
