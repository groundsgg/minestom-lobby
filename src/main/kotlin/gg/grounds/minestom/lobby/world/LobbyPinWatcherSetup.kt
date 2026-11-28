package gg.grounds.minestom.lobby.world

import gg.grounds.GameServerRetirement
import io.nats.client.Connection
import io.nats.client.Nats
import io.nats.client.Options
import java.util.concurrent.ScheduledExecutorService
import org.slf4j.LoggerFactory

/** Wires published-map retirement; [LobbyPinWatcher] owns the subscription and CDN poller. */
internal object LobbyPinWatcherSetup {
    private val logger = LoggerFactory.getLogger(LobbyPinWatcherSetup::class.java)

    /** Local fallback maps cannot benefit from retirement when the map service is unreachable. */
    fun start(
        loaded: LoadedLobbyMap,
        settings: LobbyPinWatcherSettings,
        mapDistribution: MapDistributionSettings,
        retirement: () -> GameServerRetirement?,
        connect: (Options) -> Connection = Nats::connectReconnectOnConnect,
        createScheduler: () -> ScheduledExecutorService = LobbyPinWatcher::createScheduler,
    ): LobbyPinWatcher? {
        val source = loaded.source as? LobbyMapSource.Published ?: return null
        val natsUrl = settings.natsUrl
        if (natsUrl.isNullOrBlank()) {
            logger.info(
                "Lobby map pin watcher disabled (map={}, reason=nats_unset)",
                source.address,
            )
            return null
        }
        val distribution = MapDistribution(mapDistribution)
        return LobbyPinWatcher.start(
            source = source,
            subject = "maps.pins.${distribution.environment}",
            pinnedOnCdn = { distribution.pinnedDigest(source.address) },
            retire = {
                retirement()?.retire()
                    ?: logger.warn(
                        "Lobby map retirement unavailable (map={}, reason=service_missing)",
                        source.address,
                    )
            },
            connect = {
                connect(Options.Builder().server(natsUrl).connectionName("lobby-pins").build())
            },
            createScheduler = createScheduler,
        )
    }
}
