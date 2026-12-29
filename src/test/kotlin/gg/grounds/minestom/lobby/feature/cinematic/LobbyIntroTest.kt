package gg.grounds.minestom.lobby.feature.cinematic

import gg.grounds.cinematic.asset.SceneStore
import gg.grounds.minestom.lobby.world.LobbySpawn
import java.net.SocketAddress
import java.nio.file.Path
import java.util.UUID
import kotlin.test.*
import net.minestom.server.MinecraftServer
import net.minestom.server.command.CommandManager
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
    private val map = Path.of("lobby")
    private val spawn = LobbySpawn.resolve(map)
    private val plan =
        checkNotNull(SceneStore(map.resolve("cinematics/scenes")).load("intro").document).plan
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
        for (x in -1..1) for (z in -1..1) world.loadChunk(x, z).join()
        intro.register(node, commands)
    }

    @AfterTest
    fun close() {
        intro.close()
        world.players.toList().forEach { it.remove() }
        MinecraftServer.getInstanceManager().unregisterInstance(world)
    }

    @Test
    fun firstSpawnSkipReplayAndIndependentCompletion() {
        val (a, first) = join("First")
        val (b, second) = join("Second")
        commands.execute(a, "intro")
        node.call(PlayerTickEvent(a))
        assertEquals(1, first.cameras.size)
        a.inputs().refresh(false, false, false, false, false, true, false)
        node.call(PlayerInputEvent(a, false, false, false, false, false, false, false))
        assertEquals(a.entityId, first.cameras.last())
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
        now = 15_000_000_000
        node.call(PlayerTickEvent(b))
        assertEquals(b.entityId, second.cameras.last())
        intro.close()
        assertEquals(2, second.cameras.size)
    }

    @Test
    fun shutdownDetachesCameraAndMissingSceneDisablesIntro() {
        assertNull(LobbyIntro.load(Path.of("fixtures/neutral-lobby"), world, spawn))
        val (player, connection) = join("Viewer")
        intro.close()
        assertEquals(player.entityId, connection.cameras.last())
        assertNull(commands.getCommand("intro"))
    }

    @Test
    fun arrivalEndsAtSpawnEyeHeightFacingNorth() {
        assertTrue(plan.duration in 7.0..12.0)
        val end = plan.sample(plan.duration)
        val eye = Vec(end.position.x, end.position.y, end.position.z)
        assertTrue(eye.distance(spawn.add(0.0, 1.62, 0.0)) < 1e-6)
        assertEquals(end.position.x, end.lookAt.x, 1e-6)
        assertTrue(end.lookAt.z < end.position.z)
    }

    @Test
    fun flightStaysClearOfTheBundledLobby() {
        val manager = MinecraftServer.getInstanceManager()
        val terrain =
            manager.createInstanceContainer(
                net.minestom.server.instance.anvil.AnvilLoader(
                    map.resolve("dimensions/minecraft/overworld")
                )
            )
        try {
            for (x in -1..1) for (z in -1..1) terrain.loadChunk(x, z).join()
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
