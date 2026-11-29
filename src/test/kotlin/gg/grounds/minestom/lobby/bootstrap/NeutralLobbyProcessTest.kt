package gg.grounds.minestom.lobby.bootstrap

import gg.grounds.minestom.lobby.world.LoadedLobbyMap
import gg.grounds.minestom.lobby.world.LobbyMap
import gg.grounds.minestom.lobby.world.LobbyMapSource
import gg.grounds.minestom.lobby.world.LobbySpawn
import gg.grounds.minestom.lobby.world.NeutralLobbyWorldFixture
import java.net.SocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import net.minestom.server.MinecraftServer
import net.minestom.server.ServerFlag
import net.minestom.server.entity.Player
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import net.minestom.server.instance.block.Block
import net.minestom.server.network.packet.server.SendablePacket
import net.minestom.server.network.player.GameProfile
import net.minestom.server.network.player.PlayerConnection
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class NeutralLobbyProcessTest {
    @Test
    fun `checked in neutral fixture contains persisted terrain and spawn metadata`() {
        val root = Path.of("fixtures/neutral-lobby")
        assertTrue(Files.isRegularFile(root.resolve("map.json")), "Missing original spawn metadata")
        assertTrue(Files.size(root.resolve("region/r.0.0.mca")) > 8192, "Missing persisted terrain")
    }

    @Test
    fun `real builder starts original terrain ticks and spawn admission then shuts down by JVM hook`(
        @TempDir root: Path
    ) {
        val output = runProbe(copyFixture(root), root)
        val ready =
            output.indexOf("NEUTRAL_READY terrain=true spawn=true ticks=true admission=true")
        assertTrue(ready >= 0, output)
        val lobbyStop = output.indexOf("Stopping Grounds module grounds.lobby", ready)
        val providerStop =
            output.indexOf("Stopping Grounds module grounds.lobby.navigator", lobbyStop)
        val runtimeStop = output.indexOf("Stopping Grounds server.", providerStop)
        assertTrue(lobbyStop > ready, output)
        assertTrue(providerStop > lobbyStop, output)
        assertTrue(runtimeStop > providerStop, output)
        assertFalse(output.contains("TimeoutException"), output)
        assertFalse(output.contains("cleanup did not complete successfully"), output)
    }

    @Test
    fun `real builder rejects partial Story sidecars and cleans initialized runtime`(
        @TempDir root: Path
    ) {
        val map = copyFixture(root)
        Files.createDirectory(map.resolve("texts"))
        Files.writeString(map.resolve("texts/en.json"), "{}")
        assertStartupRejected(map, root, "Incomplete Story sidecars")
    }

    @Test
    fun `real builder rejects malformed selected scene and cleans initialized runtime`(
        @TempDir root: Path
    ) {
        val map = copyFixture(root)
        Files.writeString(map.resolve("scene.json"), "{malformed")
        assertStartupRejected(map, root, "Invalid lobby scene")
    }

    private fun assertStartupRejected(map: Path, root: Path, reason: String) {
        val output = runProbe(map, root, failureExpected = true)
        assertTrue(output.contains(reason), output)
        assertFalse(output.contains("NEUTRAL_READY"), output)
        assertTrue(output.contains("NEUTRAL_FAILURE_CLEANUP worlds=0"), output)
        assertFalse(output.contains("TimeoutException"), output)
        assertFalse(output.contains("cleanup did not complete successfully"), output)
    }

    private fun copyFixture(root: Path): Path {
        val source = Path.of("fixtures/neutral-lobby")
        val target = Files.createDirectory(root.resolve("map"))
        // Copy only original persisted world inputs; the checked-in world remains read-only.
        for (name in listOf("map.json", "region/r.0.0.mca")) {
            val output = target.resolve(name)
            Files.createDirectories(output.parent)
            Files.copy(source.resolve(name), output)
        }
        return target
    }

    private fun runProbe(map: Path, root: Path, failureExpected: Boolean = false): String {
        val log = root.resolve("process.log")
        val builder =
            ProcessBuilder(
                    Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "-ea",
                    "-Dminestom.shutdown-on-signal=true",
                    "-cp",
                    checkNotNull(System.getProperty("lobby.test.runtimeClasspath")),
                    NeutralLobbyProcessProbe::class.java.name,
                )
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
        // Providers also read System.getenv(): do not inherit host service/map/proxy/content
        // selections or JVM options that could select private assets via a system property.
        val inherited = builder.environment().toMap()
        builder.environment().clear()
        for (key in listOf("PATH", "HOME", "TMPDIR", "TEMP", "TMP", "SystemRoot", "LANG", "TZ")) {
            inherited[key]?.let { builder.environment()[key] = it }
        }
        builder
            .environment()
            .putAll(
                mapOf(
                    "GROUNDS_SERVER_TYPE" to "lobby",
                    "GROUNDS_ENV" to "test",
                    "GROUNDS_BIND_HOST" to "127.0.0.1",
                    "GROUNDS_BIND_PORT" to "0",
                    "GROUNDS_PROXY_MODE" to "offline",
                    "GROUNDS_ONLINE_MODE" to "false",
                    "GROUNDS_METRICS_ENABLED" to "false",
                    "CHAT_GLOBAL_ENABLED" to "false",
                    "CHAT_GROUP" to "",
                    "ANALYTICS_ENABLED" to "false",
                    "GROUNDS_LOBBY_MAP_PATH" to map.toAbsolutePath().toString(),
                )
            )
        val process = builder.start()
        try {
            assertTrue(process.waitFor(45, TimeUnit.SECONDS)) {
                "Neutral subprocess exceeded 45 seconds:\n${Files.readString(log)}"
            }
            val output = Files.readString(log)
            println(output)
            if (failureExpected) assertNotEquals(0, process.exitValue(), output)
            else assertEquals(0, process.exitValue(), output)
            return output
        } finally {
            if (process.isAlive) {
                process.destroyForcibly()
                assertTrue(
                    process.waitFor(5, TimeUnit.SECONDS),
                    "Neutral subprocess survived force kill",
                )
            }
        }
    }
}

/** Actual production builder and persisted map loader; no world or SceneRuntime injection. */
internal object NeutralLobbyProcessProbe {
    @JvmStatic
    fun main(arguments: Array<String>) {
        check(arguments.isEmpty())
        val env = System.getenv()
        check(
            selectedRuntimeProviderIds(env) ==
                listOf("grounds.lobby.navigator", "grounds.chat", "grounds.settings")
        )
        val server = buildLobbyServer(env)
        try {
            server.start()
            check(!ServerFlag.SHUTDOWN_ON_SIGNAL)
            val instance = MinecraftServer.getInstanceManager().instances.single()
            val root = Path.of(checkNotNull(env["GROUNDS_LOBBY_MAP_PATH"]))
            val map =
                LobbyMap(
                    instance as net.minestom.server.instance.InstanceContainer,
                    LobbySpawn.resolve(root),
                    LoadedLobbyMap(root, LobbyMapSource.Local(root)),
                )
            NeutralLobbyWorldFixture.verify(map)
            check(instance.getBlock(-1, 64, 8) == Block.AIR)
            check(instance.getBlock(16, 64, 8) == Block.AIR)
            val tick = CompletableFuture<Void>()
            instance.scheduler().execute { tick.complete(null) }
            tick.get(5, TimeUnit.SECONDS)
            val player = Player(ProbeConnection(), GameProfile(UUID.randomUUID(), "FixtureProbe"))
            val event = AsyncPlayerConfigurationEvent(player, true)
            val configured = CompletableFuture<Void>()
            Thread.startVirtualThread {
                try {
                    MinecraftServer.getGlobalEventHandler().call(event)
                    configured.complete(null)
                } catch (failure: Throwable) {
                    configured.completeExceptionally(failure)
                }
            }
            configured.get(5, TimeUnit.SECONDS)
            check(event.spawningInstance === instance) {
                "Real admission did not select the neutral instance"
            }
            check(player.respawnPoint == NeutralLobbyWorldFixture.spawn)
            println("NEUTRAL_READY terrain=true spawn=true ticks=true admission=true")
        } catch (failure: Throwable) {
            // install() can throw before Grounds installs its hook. Harness owns failure cleanup;
            // production lifecycle and strict authored-input rejection stay unchanged.
            try {
                server.stop()
            } finally {
                MinecraftServer.stopCleanly()
            }
            check(MinecraftServer.getInstanceManager().instances.isEmpty())
            println("NEUTRAL_FAILURE_CLEANUP worlds=0")
            throw failure
        }
        // Normal JVM exit exercises the real hook installed by GroundsServer.start().
        kotlin.system.exitProcess(0)
    }

    private class ProbeConnection : PlayerConnection() {
        override fun sendPacket(packet: SendablePacket) = Unit

        override fun getRemoteAddress(): SocketAddress? = null
    }
}
