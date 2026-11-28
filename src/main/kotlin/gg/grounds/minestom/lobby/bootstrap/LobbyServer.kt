package gg.grounds.minestom.lobby.bootstrap

import gg.grounds.minestom.lobby.config.LobbyConfiguration
import gg.grounds.minestom.lobby.integration.AnalyticsModule
import gg.grounds.runtime.core.GroundsServer
import gg.grounds.runtime.core.MapBlockRenderingModule
import gg.grounds.runtime.core.RuntimeConfig
import net.minestom.server.ServerFlag

object LobbyServer {

    fun start() {
        buildLobbyServer().start()
    }
}

internal fun buildLobbyServer(env: Map<String, String> = System.getenv()): GroundsServer {
    // This must precede configuration/provider discovery: either may initialize ServerFlag.
    // Grounds owns the single JVM shutdown sequence: scene, providers, then Minestom/ticks.
    System.setProperty("minestom.shutdown-on-signal", "false")
    check(!ServerFlag.SHUTDOWN_ON_SIGNAL) {
        "Lobby bootstrap must run before Minestom ServerFlag initializes signal shutdown"
    }
    val configuration = LobbyConfiguration.capture(env, System.getProperty("grounds.npc.content"))
    val runtimeConfig = configuration.runtimeConfig()
    lateinit var server: GroundsServer

    val builder =
        GroundsServer.builder()
            .config(runtimeConfig)
            .discoverProviders()
            .use(MapBlockRenderingModule())
            .use(LobbyModule(fatalStop = { server.stop() }, configuration = configuration))

    // On unless switched off: analytics is a fire-and-forget publisher that becomes a no-op
    // when NATS is unreachable, so there is no backend whose absence should keep it out.
    if (configuration.analyticsEnabled()) builder.use(AnalyticsModule(minigameId = "lobby"))

    configuration.selectedRuntimeProviderIds().forEach { providerId ->
        builder.useProvider(providerId)
    }

    server = builder.build()
    return server
}

internal fun lobbyRuntimeConfig(env: Map<String, String> = System.getenv()): RuntimeConfig =
    LobbyConfiguration.runtimeConfig(env)

internal fun selectedRuntimeProviderIds(env: Map<String, String> = System.getenv()): List<String> =
    LobbyConfiguration.selectedRuntimeProviderIds(env)
