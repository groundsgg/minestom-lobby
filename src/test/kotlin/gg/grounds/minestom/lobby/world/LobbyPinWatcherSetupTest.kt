package gg.grounds.minestom.lobby.world

import com.sun.net.httpserver.HttpServer
import gg.grounds.GameServerRetirement
import gg.grounds.modules.core.DefaultServiceRegistry
import gg.grounds.modules.get
import gg.grounds.modules.register
import io.nats.client.Connection
import io.nats.client.Dispatcher
import io.nats.client.Message
import io.nats.client.MessageHandler
import io.nats.client.Options
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.lang.reflect.Proxy
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class LobbyPinWatcherSetupTest {
    @Test
    fun `local maps skip distribution construction NATS scheduler and retirement lookup`() {
        val local = Path.of("local")
        val watcher =
            LobbyPinWatcherSetup.start(
                LoadedLobbyMap(local, LobbyMapSource.Local(local)),
                LobbyPinWatcherSettings("nats://unused:4222"),
                invalidDistribution(),
                retirement = { error("Retirement lookup must be deferred") },
                connect = { error("Local maps cannot connect to NATS") },
                createScheduler = { error("Local maps cannot allocate a poller") },
            )

        assertNull(watcher)
    }

    @Test
    fun `published maps without NATS skip all resource factories and log only bounded context`() {
        for (url in listOf(null, "", " \t")) {
            val output = ByteArrayOutputStream()
            val original = System.err
            try {
                System.setErr(PrintStream(output, true, StandardCharsets.UTF_8))
                assertNull(
                    LobbyPinWatcherSetup.start(
                        published(),
                        LobbyPinWatcherSettings(url),
                        invalidDistribution(),
                        retirement = { error("Disabled watcher cannot resolve retirement") },
                        connect = { error("Disabled watcher cannot connect") },
                        createScheduler = { error("Disabled watcher cannot allocate a poller") },
                    )
                )
            } finally {
                System.setErr(original)
            }
            assertTrue(
                output
                    .toString(StandardCharsets.UTF_8)
                    .contains("Lobby map pin watcher disabled (map=lobby/main, reason=nats_unset)")
            )
        }
    }

    @Test
    fun `configured distribution drives subject CDN pin and late retirement service`(
        @TempDir cache: Path
    ) {
        val requestedPaths = mutableListOf<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            requestedPaths += exchange.requestURI.path
            val body =
                """{"maps":{"lobby/main":{"version":4,"bundleSha256":"$NEW","bundleUrl":"http://unused/bundle"},"lobby/other":{"version":8,"bundleSha256":"${"c".repeat(64)}","bundleUrl":"http://unused/other"}}}"""
                    .toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        val fixture = Transport()
        val services = DefaultServiceRegistry()
        var lookups = 0
        var retired = 0
        var watcher: LobbyPinWatcher? = null
        try {
            watcher =
                LobbyPinWatcherSetup.start(
                    published(),
                    LobbyPinWatcherSettings("nats://configured.example:4333"),
                    MapDistributionSettings(
                        "http://127.0.0.1:${server.address.port}",
                        "configured-stage",
                        cache.toString(),
                    ),
                    retirement = {
                        lookups++
                        services.get<GameServerRetirement>()
                    },
                    connect = fixture::connect,
                    createScheduler = { fixture.scheduler },
                )
            val activeWatcher = requireNotNull(watcher)
            assertEquals("maps.pins.configured-stage", fixture.subject)
            assertEquals("lobby-pins", fixture.options.connectionName)
            assertEquals(
                listOf("nats://configured.example:4333"),
                fixture.options.servers.map { it.toString() },
            )
            assertEquals(0, lookups)
            assertTrue(requestedPaths.isEmpty())
            services.register<GameServerRetirement>(
                object : GameServerRetirement {
                    override fun retire() {
                        retired++
                    }
                }
            )

            fixture.announce()
            assertEquals(0, lookups)
            fixture.scheduler.runNext()

            assertEquals(listOf("/pins/configured-stage.json"), requestedPaths)
            assertEquals(1, lookups)
            assertEquals(1, retired)
            assertTrue(fixture.scheduler.tasks.isEmpty())
            activeWatcher.close()
            activeWatcher.close()
            fixture.announce()
            assertTrue(fixture.scheduler.tasks.isEmpty())
            assertEquals(1, fixture.connectionCloses)
        } finally {
            watcher?.close()
            server.stop(0)
        }
    }

    @Test
    fun `missing late retirement service retains bounded warning`(@TempDir cache: Path) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val body =
                """{"maps":{"lobby/main":{"version":4,"bundleSha256":"$NEW","bundleUrl":"http://unused/bundle"}}}"""
                    .toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        val fixture = Transport()
        val output = ByteArrayOutputStream()
        val original = System.err
        var watcher: LobbyPinWatcher? = null
        try {
            watcher =
                LobbyPinWatcherSetup.start(
                    published(),
                    LobbyPinWatcherSettings("nats://configured.example:4333"),
                    MapDistributionSettings(
                        "http://127.0.0.1:${server.address.port}",
                        "configured-stage",
                        cache.toString(),
                    ),
                    retirement = { null },
                    connect = fixture::connect,
                    createScheduler = { fixture.scheduler },
                )
            System.setErr(PrintStream(output, true, StandardCharsets.UTF_8))
            fixture.announce()
            fixture.scheduler.runNext()
            assertTrue(
                output
                    .toString(StandardCharsets.UTF_8)
                    .contains(
                        "Lobby map retirement unavailable (map=lobby/main, reason=service_missing)"
                    )
            )
        } finally {
            System.setErr(original)
            watcher?.close()
            server.stop(0)
        }
    }

    /**
     * Only the network transport is faked; setup, options, watcher, poller and CDN reader are real.
     */
    private class Transport {
        val scheduler = ManualScheduler()
        lateinit var options: Options
        var subject: String? = null
        var connectionCloses = 0
        private lateinit var handler: MessageHandler
        private val dispatcher =
            proxy<Dispatcher> { method, args ->
                when (method) {
                    "subscribe" -> {
                        subject = args!![0] as String
                        null
                    }
                    else -> error("Unexpected dispatcher call: $method")
                }
            }
        private val connection =
            proxy<Connection> { method, args ->
                when (method) {
                    "createDispatcher" -> {
                        handler = args!![0] as MessageHandler
                        dispatcher
                    }
                    "closeDispatcher" -> {
                        assertSame(dispatcher, args!![0])
                        null
                    }
                    "close" -> {
                        connectionCloses++
                        null
                    }
                    else -> error("Unexpected connection call: $method")
                }
            }

        fun connect(selected: Options): Connection {
            options = selected
            return connection
        }

        fun announce() {
            handler.onMessage(
                proxy<Message> { method, _ ->
                    when (method) {
                        "getData" ->
                            """{"maps":{"lobby/main":{"bundleSha256":"$NEW"}}}"""
                                .encodeToByteArray()
                        else -> error("Unexpected message call: $method")
                    }
                }
            )
        }
    }

    private companion object {
        val NEW = "b".repeat(64)

        fun published() =
            LoadedLobbyMap(
                Path.of("unused"),
                LobbyMapSource.Published("lobby/main", 3, "a".repeat(64)),
                environment = "loaded-environment-must-not-be-used",
            )

        fun invalidDistribution() =
            MapDistributionSettings("invalid URI", "unused", "invalid\u0000cache")

        inline fun <reified T> proxy(crossinline call: (String, Array<out Any?>?) -> Any?): T =
            Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) {
                _,
                method,
                args ->
                call(method.name, args)
            } as T
    }
}
