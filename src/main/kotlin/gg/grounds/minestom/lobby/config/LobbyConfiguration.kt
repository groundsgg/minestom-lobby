package gg.grounds.minestom.lobby.config

import gg.grounds.minestom.lobby.development.LobbyDevelopmentSettings
import gg.grounds.minestom.lobby.development.LobbyNpcAddonSelection
import gg.grounds.minestom.lobby.development.stageDialoguePreviewEnabled
import gg.grounds.minestom.lobby.development.stageNpcDemoEnabled
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogueDistributionSelection
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialoguePresentationSettings
import gg.grounds.minestom.lobby.feature.lod.LobbyLodPilot
import gg.grounds.minestom.lobby.feature.lod.LobbyLodPilotSettings
import gg.grounds.minestom.lobby.feature.lod.LobbyLodServing
import gg.grounds.minestom.lobby.feature.lod.LobbyLodServingSettings
import gg.grounds.minestom.lobby.scene.LobbyNpcContentSelection
import gg.grounds.minestom.lobby.world.LobbyPinWatcherSettings
import gg.grounds.minestom.lobby.world.LobbyWorldSettings
import gg.grounds.minestom.lobby.world.MapDistributionSettings
import gg.grounds.runtime.ServerType
import gg.grounds.runtime.core.RuntimeConfig
import java.util.Collections

/** Captures host inputs once; owner validation still runs at its original lifecycle phase. */
internal class LobbyConfiguration
private constructor(private val environment: Map<String, String>, npcContentProperty: String?) {
    val introEnabled = environment["GROUNDS_LOBBY_INTRO"] == "true"
    val world =
        LobbyWorldSettings(
            environment["GROUNDS_LOBBY_MAP"],
            environment["GROUNDS_LOBBY_MAP_PATH"] ?: "lobby",
        )
    val mapDistribution =
        MapDistributionSettings(
            environment["MAPS_CDN_BASE"] ?: "https://maps.grounds.gg",
            environment["MAPS_ENVIRONMENT"] ?: "stage",
            environment["MAPS_CACHE_DIR"] ?: "/tmp/grounds-maps",
        )
    val cinematicPackPin = environment["GROUNDS_CINEMATIC_PACK_SHA256"]
    val wardrobePreview =
        environment["GROUNDS_WARDROBE_STAGE_PREVIEW"] == "true" &&
            environment["GROUNDS_PERMISSION_ENVIRONMENT"] == "stage"
    val cosmeticsPackPin =
        environment["GROUNDS_COSMETICS_PACK_SHA256"]?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
    val cinematicHotbarFont = environment["GROUNDS_CINEMATIC_HOTBAR_FONT"] == "true"
    val pinWatcher = LobbyPinWatcherSettings(environment["NATS_URL"])
    val dialogueDistribution =
        LobbyDialogueDistributionSelection(
            environment["GROUNDS_DIALOGUE_DISTRIBUTION"],
            environment["GROUNDS_DIALOGUE_BINDING_SHA256"],
        )
    val dialoguePresentation =
        LobbyDialoguePresentationSettings(
            replaceNpcLabels = environment["GROUNDS_DIALOGUE_REPLACE_NPC_LABELS"] != "false",
            faceViewer = environment["GROUNDS_DIALOGUE_NPC_FACE_VIEWER"] == "true",
        )
    val npcContent =
        LobbyNpcContentSelection(npcContentProperty ?: environment["GROUNDS_NPC_CONTENT"])

    fun runtimeConfig(): RuntimeConfig = runtimeConfig(environment)

    fun selectedRuntimeProviderIds(): List<String> = selectedRuntimeProviderIds(environment)

    fun analyticsEnabled(): Boolean = analyticsEnabled(environment)

    fun developmentSettings(): LobbyDevelopmentSettings {
        val demo = stageNpcDemoEnabled(environment)
        val preview = stageDialoguePreviewEnabled(environment)
        require(!preview || demo) { "Stage dialogue preview requires the NPC demo" }
        val native = environment["GROUNDS_NPC_NATIVE_SOLID_POC"] == "true"
        require(!native || demo) { "Native SOLID probe requires the Stage demo" }
        return LobbyDevelopmentSettings(
            demo,
            preview,
            native,
            environment["GROUNDS_NPC_IN_CONTENT_PACK"] == "true",
        )
    }

    fun npcAddonSelection(): LobbyNpcAddonSelection =
        LobbyNpcAddonSelection(
            environment["GROUNDS_NPC_ADDON_URL"],
            environment["GROUNDS_NPC_ADDON_SHA1"],
        )

    fun lodSettings(): LobbyLodSettings =
        if (environment["GROUNDS_LOD_SERVING_ENABLED"] == "true")
            LobbyLodSettings(null, LobbyLodServing.settingsFromEnvironment(environment))
        else LobbyLodSettings(LobbyLodPilot.settingsFromEnvironment(environment), null)

    override fun toString(): String = "LobbyConfiguration(redacted)"

    companion object {
        fun capture(
            environment: Map<String, String>,
            npcContentProperty: String?,
        ): LobbyConfiguration =
            LobbyConfiguration(
                Collections.unmodifiableMap(LinkedHashMap(environment)),
                npcContentProperty,
            )

        fun runtimeConfig(environment: Map<String, String>): RuntimeConfig =
            RuntimeConfig.fromEnvironment(environment).copy(serverType = ServerType.LOBBY)

        fun analyticsEnabled(environment: Map<String, String>): Boolean =
            !environment["ANALYTICS_ENABLED"].orEmpty().trim().equals("false", ignoreCase = true)

        fun selectedRuntimeProviderIds(env: Map<String, String>): List<String> =
            java.util.List.copyOf(
                buildList {
                    val permissionsConfigured = hasPermissionsRuntime(env)
                    val notificationsConfigured = hasNotificationsRuntime(env)
                    check(!notificationsConfigured || permissionsConfigured) {
                        "Notifications runtime requires the permissions runtime"
                    }
                    // Unconditional: the navigator talks to the proxy over the player's own
                    // connection, so
                    // there is no service to be configured and nothing to degrade to. Every other
                    // entry here
                    // is gated because it would fail without its backend; this one would only be
                    // missing.
                    add("grounds.lobby.navigator")
                    // Unconditional for the same reason, and it was missing entirely: the
                    // dependency was
                    // declared and the provider was discovered, but never selected, so Minestom's
                    // own
                    // `<name> message` was what players actually saw and nothing ever reached the
                    // proxy.
                    // Like the navigator it needs no backend — with CHAT_GLOBAL_ENABLED unset it
                    // broadcasts
                    // inside this lobby instead of failing.
                    add("grounds.chat")
                    // `/settings`: without a backend it says the settings cannot be loaded, it does
                    // not fail.
                    add("grounds.settings")
                    if (hasAgonesSidecar(env)) {
                        add("grounds.agones")
                    }
                    if (permissionsConfigured) {
                        add("grounds.permissions")
                    }
                    if (notificationsConfigured) {
                        add("grounds.notifications")
                    }
                    // Set by the gamemode chart's voice block, together with the relay key and
                    // POD_IP.
                    if (!env["VOICE_HOST"].isNullOrBlank()) {
                        add("grounds.voice")
                    }
                }
            )

        private fun hasAgonesSidecar(env: Map<String, String>): Boolean =
            !env["AGONES_SDK_HTTP_PORT"].isNullOrBlank() ||
                !env["AGONES_SDK_GRPC_PORT"].isNullOrBlank()

        private fun hasPermissionsRuntime(env: Map<String, String>): Boolean {
            val serviceUrl = env["PERMISSIONS_SERVICE_URL"]?.takeIf { it.isNotBlank() }
            val tokenFile = env["PERMISSIONS_TOKEN_FILE"]?.takeIf { it.isNotBlank() }
            check((serviceUrl == null) == (tokenFile == null)) {
                "PERMISSIONS_SERVICE_URL and PERMISSIONS_TOKEN_FILE must be configured together"
            }
            return serviceUrl != null
        }

        private fun hasNotificationsRuntime(env: Map<String, String>): Boolean {
            val configurationKeys =
                listOf("NOTIFICATIONS_SERVICE_URL", "NOTIFICATIONS_SERVER_ID", "PORTAL_BASE_URL")
            val configuredKeys = configurationKeys.filter { !env[it].isNullOrBlank() }
            check(configuredKeys.isEmpty() || configuredKeys.size == configurationKeys.size) {
                "${configurationKeys.joinToString()} must be configured together"
            }
            val channelToken = env["NOTIFICATIONS_CHANNEL_TOKEN"]?.takeIf { it.isNotBlank() }
            check(channelToken == null || configuredKeys.size == configurationKeys.size) {
                "NOTIFICATIONS_CHANNEL_TOKEN requires ${configurationKeys.joinToString()}"
            }
            return channelToken != null && configuredKeys.size == configurationKeys.size
        }
    }
}

internal class LobbyLodSettings(
    val pilot: LobbyLodPilotSettings?,
    val serving: LobbyLodServingSettings?,
) {
    override fun toString(): String = "LobbyLodSettings(redacted)"
}
