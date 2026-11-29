package gg.grounds.minestom.lobby.bootstrap

import gg.grounds.runtime.GroundsModuleProvider
import gg.grounds.runtime.ServerType
import gg.grounds.runtime.core.ProxyMode
import java.nio.file.Path
import java.util.ServiceLoader
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LobbyRuntimeTest {
    @Test
    fun `packaged runtime discovers every provider selectable by the lobby`() {
        val discoveredProviderIds =
            ServiceLoader.load(GroundsModuleProvider::class.java).map { it.id }.toSet()
        val selectableProviderIds =
            setOf(
                "grounds.lobby.navigator",
                "grounds.chat",
                "grounds.settings",
                "grounds.agones",
                "grounds.permissions",
                "grounds.notifications",
            )

        assertEquals(
            emptySet<String>(),
            selectableProviderIds - discoveredProviderIds,
            "Every provider selected by LobbyServer must be packaged for runtime discovery",
        )
    }

    @Test
    fun `map rendering is installed before the lobby world`() {
        assertTrue(runProbe("map-module-order").contains("MAP_RENDERING_BEFORE_LOBBY"))
    }

    private fun runProbe(argument: String): String {
        val process =
            ProcessBuilder(
                    Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "-ea",
                    "-cp",
                    checkNotNull(System.getProperty("lobby.test.runtimeClasspath")),
                    LobbyShutdownProcessProbe::class.java.name,
                    argument,
                )
                .redirectErrorStream(true)
                .start()
        try {
            assertTrue(
                process.waitFor(12, TimeUnit.SECONDS),
                "Module-order subprocess exceeded 12 seconds",
            )
            val output = process.inputStream.bufferedReader().readText()
            assertEquals(0, process.exitValue(), output)
            return output
        } finally {
            if (process.isAlive) process.destroyForcibly().waitFor(5, TimeUnit.SECONDS)
        }
    }

    @Test
    fun `lobby runtime config delegates bind address and brand to runtime env`() {
        val config =
            lobbyRuntimeConfig(
                mapOf(
                    "GROUNDS_BIND_HOST" to "127.0.0.1",
                    "GROUNDS_BIND_PORT" to "25577",
                    "GROUNDS_SERVER_BRAND" to "Grounds Lobby",
                )
            )

        assertEquals(ServerType.LOBBY, config.serverType)
        assertEquals("127.0.0.1", config.host)
        assertEquals(25577, config.port)
        assertEquals("Grounds Lobby", config.serverBrand)
    }

    @Test
    fun `lobby runtime config delegates velocity auth config to runtime`() {
        val config =
            lobbyRuntimeConfig(
                mapOf(
                    "GROUNDS_PROXY_MODE" to "velocity",
                    "GROUNDS_VELOCITY_FORWARDING_SECRET" to "secret",
                )
            )

        assertEquals(ProxyMode.VELOCITY, config.proxy.mode)
        assertEquals("secret", config.proxy.velocityForwardingSecret)
    }

    /**
     * Chat was on the classpath and discovered by the SPI for months, but never named here, so
     * players saw Minestom's own `<name> message` and nothing reached the proxy. Being discovered
     * is not being selected — this is the test that would have caught it.
     */
    @Test
    fun `lobby always selects chat, with or without any backend configured`() {
        assertTrue(selectedRuntimeProviderIds(emptyMap()).contains("grounds.chat"))
        assertTrue(
            selectedRuntimeProviderIds(mapOf("AGONES_SDK_HTTP_PORT" to "9358"))
                .contains("grounds.chat")
        )
    }

    @Test
    fun `lobby selects navigator before chat without backend configuration`() {
        assertEquals(
            listOf("grounds.lobby.navigator", "grounds.chat", "grounds.settings"),
            selectedRuntimeProviderIds(emptyMap()),
        )
    }

    @Test
    fun `lobby selects voice only when the chart configured a voice host`() {
        assertFalse(selectedRuntimeProviderIds(emptyMap()).contains("grounds.voice"))
        assertTrue(
            selectedRuntimeProviderIds(
                    mapOf("VOICE_HOST" to "de-nbg1.voice.stage.grounds.gg:24455")
                )
                .contains("grounds.voice")
        )
    }

    @Test
    fun `lobby selects agones provider only when sidecar is detected`() {
        val standalone = selectedRuntimeProviderIds(emptyMap())
        val withAgones = selectedRuntimeProviderIds(mapOf("AGONES_SDK_HTTP_PORT" to "9358"))

        assertFalse(standalone.contains("grounds.agones"))
        assertTrue(withAgones.contains("grounds.agones"))
    }

    @Test
    fun `lobby selects permissions provider only when REST runtime is fully configured`() {
        val standalone = selectedRuntimeProviderIds(emptyMap())
        val withPermissions =
            selectedRuntimeProviderIds(
                mapOf(
                    "PERMISSIONS_SERVICE_URL" to "http://service-permissions-runtime:8080",
                    "PERMISSIONS_TOKEN_FILE" to "/var/run/secrets/grounds/permissions-token",
                )
            )

        assertFalse(standalone.contains("grounds.permissions"))
        assertTrue(withPermissions.contains("grounds.permissions"))
    }

    @Test
    fun `lobby rejects partial permissions REST runtime configuration`() {
        assertThrows(IllegalStateException::class.java) {
            selectedRuntimeProviderIds(
                mapOf("PERMISSIONS_SERVICE_URL" to "http://service-permissions-runtime:8080")
            )
        }
        assertThrows(IllegalStateException::class.java) {
            selectedRuntimeProviderIds(
                mapOf("PERMISSIONS_TOKEN_FILE" to "/var/run/secrets/grounds/permissions-token")
            )
        }
    }

    @Test
    fun `lobby selects notifications only with its complete runtime configuration`() {
        assertFalse(selectedRuntimeProviderIds(emptyMap()).contains("grounds.notifications"))

        val providers =
            selectedRuntimeProviderIds(
                permissionsEnvironment() +
                    mapOf(
                        "NOTIFICATIONS_SERVICE_URL" to "http://service-notifications:8080",
                        "NOTIFICATIONS_CHANNEL_TOKEN" to "channel-token",
                        "NOTIFICATIONS_SERVER_ID" to "lobby-eu-1",
                        "PORTAL_BASE_URL" to "https://portal.grounds.gg",
                    )
            )

        assertTrue(providers.contains("grounds.notifications"))
        assertTrue(
            providers.indexOf("grounds.permissions") < providers.indexOf("grounds.notifications")
        )
    }

    @Test
    fun `lobby rejects partial notification configuration`() {
        assertThrows(IllegalStateException::class.java) {
            selectedRuntimeProviderIds(
                permissionsEnvironment() +
                    mapOf("NOTIFICATIONS_SERVICE_URL" to "http://service-notifications:8080")
            )
        }
    }

    @Test
    fun `lobby leaves notifications disabled while optional channel token is absent`() {
        val providers =
            selectedRuntimeProviderIds(
                permissionsEnvironment() +
                    mapOf(
                        "NOTIFICATIONS_SERVICE_URL" to "http://service-notifications:8080",
                        "NOTIFICATIONS_SERVER_ID" to "lobby-eu-1",
                        "PORTAL_BASE_URL" to "https://portal.grounds.gg",
                    )
            )

        assertFalse(providers.contains("grounds.notifications"))
    }

    @Test
    fun `lobby rejects notification configuration without permissions runtime`() {
        assertThrows(IllegalStateException::class.java) {
            selectedRuntimeProviderIds(
                mapOf(
                    "NOTIFICATIONS_SERVICE_URL" to "http://service-notifications:8080",
                    "NOTIFICATIONS_CHANNEL_TOKEN" to "channel-token",
                    "NOTIFICATIONS_SERVER_ID" to "lobby-eu-1",
                    "PORTAL_BASE_URL" to "https://portal.grounds.gg",
                )
            )
        }
    }

    @Test
    fun `lobby selects agones and permissions providers together`() {
        val providers =
            selectedRuntimeProviderIds(
                mapOf(
                    "AGONES_SDK_GRPC_PORT" to "9357",
                    "PERMISSIONS_SERVICE_URL" to "http://service-permissions-runtime:8080",
                    "PERMISSIONS_TOKEN_FILE" to "/var/run/secrets/grounds/permissions-token",
                )
            )

        assertEquals(
            listOf(
                "grounds.lobby.navigator",
                "grounds.chat",
                "grounds.settings",
                "grounds.agones",
                "grounds.permissions",
            ),
            providers,
        )
    }

    @Test
    fun `lobby always selects the navigator`() {
        assertTrue(selectedRuntimeProviderIds(emptyMap()).contains("grounds.lobby.navigator"))
    }

    private fun permissionsEnvironment(): Map<String, String> =
        mapOf(
            "PERMISSIONS_SERVICE_URL" to "http://service-permissions-runtime:8080",
            "PERMISSIONS_TOKEN_FILE" to "/var/run/secrets/grounds/permissions-token",
        )
}
