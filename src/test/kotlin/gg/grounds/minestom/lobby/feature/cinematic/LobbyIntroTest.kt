package gg.grounds.minestom.lobby.feature.cinematic

import gg.grounds.cinematic.asset.SceneStore
import gg.grounds.lobby.CosmeticRestriction
import gg.grounds.minestom.lobby.world.LobbyMapSource
import gg.grounds.minestom.lobby.world.LobbySpawn
import java.net.SocketAddress
import java.nio.file.Path
import java.util.UUID
import kotlin.test.*
import net.kyori.adventure.resource.ResourcePackStatus
import net.minestom.server.MinecraftServer
import net.minestom.server.command.CommandManager
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Player
import net.minestom.server.event.EventNode
import net.minestom.server.event.player.*
import net.minestom.server.network.packet.server.SendablePacket
import net.minestom.server.network.packet.server.play.CameraPacket
import net.minestom.server.network.player.GameProfile
import net.minestom.server.network.player.PlayerConnection
import org.junit.jupiter.api.BeforeAll

class LobbyIntroTest {
    private val map = Path.of("src/main/resources/gg/grounds/lobby")
    private val spawn = Pos(-3.5, 142.0, 117.5, -179.85037f, -1.4999816f)
    private val plan =
        checkNotNull(SceneStore(map.resolve("cinematics")).load("intro").document).plan
    private val world = MinecraftServer.getInstanceManager().createInstanceContainer()
    private val commands = CommandManager()
    private val node = EventNode.all("intro-test")
    private var now = 0L
    private val intro = LobbyIntro(world, spawn, plan) { now }

    private class Connection : PlayerConnection() {
        val cameras = mutableListOf<Int>()

        override fun sendPacket(packet: SendablePacket) {
            if (packet is CameraPacket) cameras.add(packet.cameraId)
        }

        override fun getRemoteAddress(): SocketAddress? = null
    }

    private fun join(name: String): Pair<Player, Connection> {
        val connection = Connection()
        val player = Player(connection, GameProfile(UUID.randomUUID(), name))
        player.setInstance(world, spawn).join()
        node.call(PlayerSpawnEvent(player, world, true))
        node.call(PlayerTickEvent(player))
        assertTrue(connection.cameras.isEmpty())
        node.call(PlayerLoadedEvent(player))
        node.call(PlayerTickEvent(player))
        assertEquals(1, connection.cameras.size)
        return player to connection
    }

    @BeforeTest
    fun prepare() {
        for (x in -2..0) for (z in 5..8) world.loadChunk(x, z).join()
        intro.register(node, commands)
    }

    @AfterTest
    fun close() {
        intro.close()
        world.players.toList().forEach { it.remove() }
        MinecraftServer.getInstanceManager().unregisterInstance(world)
    }

    @Test
    fun waitsForEveryPackAndIgnoresUnrelatedAndIntermediateReplies() {
        val connection = Connection()
        val p = Player(connection, GameProfile(UUID.randomUUID(), "Loading"))
        p.setInstance(world, spawn).join()
        val first = UUID.randomUUID()
        val second = UUID.randomUUID()
        intro.expectPack(p, first)
        fun status(id: UUID, status: ResourcePackStatus) {
            node.call(PlayerResourcePackStatusEvent(p, id, status))
            node.call(PlayerTickEvent(p))
        }
        status(first, ResourcePackStatus.SUCCESSFULLY_LOADED)
        node.call(PlayerSpawnEvent(p, world, true))
        intro.expectPack(p, second)
        commands.execute(p, "intro")
        node.call(PlayerLoadedEvent(p))
        status(UUID.randomUUID(), ResourcePackStatus.SUCCESSFULLY_LOADED)
        status(second, ResourcePackStatus.ACCEPTED)
        status(second, ResourcePackStatus.DOWNLOADED)
        assertTrue(connection.cameras.isEmpty())
        status(second, ResourcePackStatus.SUCCESSFULLY_LOADED)
        assertEquals(1, connection.cameras.size)
        intro.stop(p)
        status(second, ResourcePackStatus.SUCCESSFULLY_LOADED)
        assertEquals(p.entityId, connection.cameras.last())
    }

    @Test
    fun declineFailureAndSkipNeverStartALateIntro() {
        for (result in
            listOf(
                ResourcePackStatus.DECLINED,
                ResourcePackStatus.FAILED_DOWNLOAD,
                ResourcePackStatus.SUCCESSFULLY_LOADED,
            )) {
            val connection = Connection()
            val p = Player(connection, GameProfile(UUID.randomUUID(), "Waiting"))
            p.setInstance(world, spawn).join()
            val id = UUID.randomUUID()
            node.call(PlayerSpawnEvent(p, world, true))
            intro.expectPack(p, id)
            node.call(PlayerLoadedEvent(p))
            if (result == ResourcePackStatus.SUCCESSFULLY_LOADED) intro.stop(p)
            node.call(PlayerResourcePackStatusEvent(p, id, result))
            if (result != ResourcePackStatus.SUCCESSFULLY_LOADED) commands.execute(p, "intro")
            node.call(PlayerTickEvent(p))
            assertTrue(connection.cameras.isEmpty())
            node.call(PlayerDisconnectEvent(p))
            p.remove()
        }
    }

    @Test
    fun firstSpawnSkipReplayAndIndependentCompletion() {
        val (a, first) = join("First")
        val (b, second) = join("Second")
        assertTrue(CosmeticRestriction.CAMERA.active(a))
        assertTrue(CosmeticRestriction.CAMERA.active(b))
        commands.execute(a, "intro")
        node.call(PlayerTickEvent(a))
        assertEquals(1, first.cameras.size)
        a.inputs().refresh(false, false, false, false, false, true, false)
        node.call(PlayerInputEvent(a, false, false, false, false, false, false, false))
        assertEquals(a.entityId, first.cameras.last())
        assertTrue(!CosmeticRestriction.CAMERA.active(a))
        assertEquals(1, second.cameras.size)
        node.call(PlayerSpawnEvent(a, world, false))
        node.call(PlayerLoadedEvent(a))
        node.call(PlayerTickEvent(a))
        assertEquals(2, first.cameras.size)
        commands.execute(a, "intro")
        node.call(PlayerTickEvent(a))
        assertEquals(3, first.cameras.size)
        node.call(PlayerDisconnectEvent(a))
        assertEquals(a.entityId, first.cameras.last())
        assertTrue(!CosmeticRestriction.CAMERA.active(a))
        now = 15_000_000_000
        node.call(PlayerTickEvent(b))
        assertEquals(b.entityId, second.cameras.last())
        assertTrue(!CosmeticRestriction.CAMERA.active(b))
        intro.close()
        assertEquals(2, second.cameras.size)
    }

    @Test
    fun shutdownDetachesCameraAndMissingSceneDisablesIntro() {
        assertNull(LobbyIntro.load(Path.of("fixtures/neutral-lobby"), world, spawn))
        val (player, connection) = join("Viewer")
        intro.close()
        assertTrue(!CosmeticRestriction.CAMERA.active(player))
        assertEquals(player.entityId, connection.cameras.last())
        assertNull(commands.getCommand("intro"))
    }

    @Test
    fun arrivalEndsAtSpawnEyeHeightFacingNorth() {
        assertTrue(plan.duration in 7.0..12.0)
        val end = plan.sample(plan.duration)
        val eye = Vec(end.position.x, end.position.y, end.position.z)
        assertTrue(eye.distance(spawn.add(0.0, 1.62, 0.0)) < 1e-6)
        assertTrue(
            eye.add(spawn.direction().mul(18.0))
                .distance(Vec(end.lookAt.x, end.lookAt.y, end.lookAt.z)) < 1e-5
        )
        assertTrue(end.lookAt.z < end.position.z)
    }

    @Test
    fun onlyExactRewiVersionUsesThePackagedFlight() {
        val source =
            LobbyMapSource.Published(
                "lobby/mainlobby",
                23,
                "043246eacdf7b2c0f4cb1fae7429f6156e6107ed552c2330e4f14d257a1dfff7",
            )
        val missing = Path.of("fixtures/neutral-lobby")
        assertNotNull(LobbyIntro.load(missing, world, spawn, source)).close()
        assertFalse(LobbyIntro.rewiPreview(source.copy(version = 24)))
        assertFalse(LobbyIntro.rewiPreview(source.copy(sha256 = "0".repeat(64))))
        assertFalse(LobbyIntro.rewiPreview(source.copy(address = "lobby/other")))
    }

    @Test
    fun flightStaysClearOfTheRewiLobby() {
        val path = System.getenv("GROUNDS_REWI_TEST_MAP")
        org.junit.jupiter.api.Assumptions.assumeTrue(path != null)
        val root = Path.of(checkNotNull(path))
        assertEquals(spawn, LobbySpawn.resolve(root))
        val manager = MinecraftServer.getInstanceManager()
        val terrain =
            manager.createInstanceContainer(net.minestom.server.instance.anvil.AnvilLoader(root))
        try {
            for (x in -2..0) for (z in 5..8) terrain.loadChunk(x, z).join()
            for (frame in 0..(plan.duration * 60).toInt()) {
                val eye = plan.sample(frame / 60.0).position
                val point = Vec(eye.x, eye.y, eye.z)
                assertTrue(
                    terrain.getBlock(point) == net.minestom.server.instance.block.Block.AIR,
                    "Camera intersects the map at $point",
                )
            }
        } finally {
            manager.unregisterInstance(terrain)
        }
    }

    companion object {
        @BeforeAll
        @JvmStatic
        fun boot() {
            MinecraftServer.init()
        }
    }
}
