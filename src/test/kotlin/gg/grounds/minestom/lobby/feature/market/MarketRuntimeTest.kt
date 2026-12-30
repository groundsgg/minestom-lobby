package gg.grounds.minestom.lobby.feature.market

import gg.grounds.cinematic.asset.SceneDocument
import gg.grounds.cinematic.asset.SceneStore
import gg.grounds.cinematic.minestom.playback.Result
import gg.grounds.minestom.lobby.feature.dialogue.DialoguePackReadiness
import java.net.SocketAddress
import java.nio.file.Path
import java.util.UUID
import kotlin.test.*
import net.minestom.server.MinecraftServer
import net.minestom.server.command.CommandManager
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.event.EventNode
import net.minestom.server.event.player.*
import net.minestom.server.network.packet.server.SendablePacket
import net.minestom.server.network.packet.server.common.PostEffectsPacket
import net.minestom.server.network.packet.server.play.*
import net.minestom.server.network.player.GameProfile
import net.minestom.server.network.player.PlayerConnection
import org.junit.jupiter.api.BeforeAll

class MarketRuntimeTest {
    private val world = MinecraftServer.getInstanceManager().createInstanceContainer()
    private val commands = CommandManager()
    private val node = EventNode.all("market-test")
    private val root = Path.of("src/test/resources")
    private val document = SceneStore(root.resolve("cinematics/scenes")).load("market").document!!
    private val scene = MarketScene(document)
    private var now = 0L
    private val pin = "a".repeat(64)
    private val runtime = MarketRuntime(scene, world, pin, { it.username != "Guest" }) { now }

    private class Connection : PlayerConnection() {
        val packets = mutableListOf<SendablePacket>()
        val cameras
            get() = packets.filterIsInstance<CameraPacket>().map { it.cameraId }

        override fun sendPacket(packet: SendablePacket) {
            packets.add(packet)
        }

        override fun getRemoteAddress(): SocketAddress? = null
    }

    private fun join(name: String): Pair<Player, Connection> {
        val connection = Connection()
        val player = Player(connection, GameProfile(UUID.randomUUID(), name))
        player.setInstance(world, Pos(36.5, 65.0, 30.0)).join()
        connection.packets.clear()
        return player to connection
    }

    @BeforeTest
    fun prepare() {
        for (x in 0..3) for (z in 0..3) world.loadChunk(x, z).join()
        runtime.register(node, commands)
    }

    @AfterTest
    fun close() {
        runtime.close()
        world.players.toList().forEach { it.remove() }
        MinecraftServer.getInstanceManager().unregisterInstance(world)
    }

    @Test
    fun independentChoicesTravelAndCutThroughBothEndings() {
        val (a, first) = join("First")
        val (b, second) = join("Second")
        val gate = scene.open(a, true)
        val square = scene.open(b, false)
        for ((viewer, offset) in listOf(gate to 0L, square to 1000000000L)) {
            val playback = viewer.playback
            playback.start(offset)
            for (i in 1..7) playback.tick(offset + i * 100000000L)
            if (viewer === gate) {
                val opening = first.packets.filterIsInstance<PostEffectsPacket>()
                assertTrue(opening.last().postEffects.any { it.value() == "fade_in" })
            }
            for (i in 8..71) playback.tick(offset + i * 100000000L)
            assertTrue(playback.awaitingInput)
            val choice = if (viewer === gate) "gate" else "square"
            viewer.dialogue.answer(choice)
            for (i in 72..200) if (playback.result == null) playback.tick(offset + i * 100000000L)
            assertEquals(choice, playback.currentScene)
            assertEquals(Result.COMPLETED, playback.result)
        }
        assertEquals(a.entityId, first.cameras.last())
        assertEquals(b.entityId, second.cameras.last())
        for (connection in listOf(first, second)) {
            assertTrue(connection.packets.any { it is EntityEquipmentPacket })
            assertTrue(connection.packets.any { it is SoundEffectPacket })
            assertTrue(connection.packets.any { it is DestroyEntitiesPacket })
        }
        val effects = first.packets.filterIsInstance<PostEffectsPacket>()
        assertTrue(
            effects.any { packet -> packet.postEffects.any { it.value().startsWith("vignette_") } }
        )
        assertTrue(effects.last().postEffects.isEmpty())
        assertTrue(second.packets.none { it is PostEffectsPacket })
        assertTrue(second.packets.any { it is ParticlePacket })
    }

    @Test
    fun optInGroupPausesTogetherAndSurvivesLeaderDisconnect() {
        val (a, first) = join("First")
        val (b, second) = join("Second")
        val (guest, other) = join("Guest")
        commands.execute(guest, "market")
        commands.execute(a, "market join")
        commands.execute(b, "market join")
        commands.execute(a, "market start")
        fun frame(ms: Long) {
            now = ms * 1000000
            node.call(PlayerTickEvent(a))
            node.call(PlayerTickEvent(b))
            node.call(PlayerTickEvent(guest))
        }
        frame(0)
        assertEquals(1, first.cameras.size)
        assertEquals(1, second.cameras.size)
        assertTrue(other.cameras.isEmpty())
        frame(500)
        fun particles() =
            listOf(first, second).map { connection ->
                connection.packets.count { it is ParticlePacket }
            }
        val beforePause = particles()
        commands.execute(b, "market pause")
        frame(9000)
        assertEquals(beforePause, particles())
        commands.execute(a, "market resume")
        frame(9100)
        frame(11100)
        assertTrue(particles().zip(beforePause).all { (after, before) -> after > before })
        node.call(PlayerDisconnectEvent(a))
        assertEquals(a.entityId, first.cameras.last())
        assertEquals(1, second.cameras.size)
        frame(16500)
        commands.execute(b, "market square")
        for (i in 166..260) frame(i * 100L)
        assertEquals(b.entityId, second.cameras.last())
    }

    @Test
    fun packLossAndSkipReleaseOnlyTheirOwnCamera() {
        val (a, first) = join("First")
        val (b, second) = join("Second")
        runtime.confirmPack(a, DialoguePackReadiness.State(1, true, pin))
        runtime.confirmPack(b, DialoguePackReadiness.State(1, true, "b".repeat(64)))
        for (player in listOf(a, b)) {
            commands.execute(player, "market")
            node.call(PlayerTickEvent(player))
        }
        now = 2000000000L
        for (player in listOf(a, b)) node.call(PlayerTickEvent(player))
        assertTrue(first.packets.any { it is PostEffectsPacket })
        assertTrue(second.packets.none { it is PostEffectsPacket })
        runtime.confirmPack(a, DialoguePackReadiness.State(2, false, pin))
        assertEquals(a.entityId, first.cameras.last())
        assertEquals(1, second.cameras.size)
        commands.execute(b, "market skip")
        assertEquals(b.entityId, second.cameras.last())
        commands.execute(b, "market")
        node.call(PlayerTickEvent(b))
        runtime.close()
        assertEquals(b.entityId, second.cameras.last())
        assertNull(commands.getCommand("market"))
    }

    @Test
    fun missingFallbackFailsBeforeAttachingCamera() {
        val (player, connection) = join("Viewer")
        val unsupported =
            MarketScene(
                SceneDocument.fromJson(document.toJson().replace("demo:sparks", "demo:missing"))
            )
        assertFailsWith<IllegalArgumentException> { unsupported.open(player, false) }
        assertTrue(connection.cameras.isEmpty())
        unsupported.open(player, true).playback.close()
    }

    @Test
    fun shiftLeavesOnlyOneMemberAndShutdownReleasesTheOther() {
        val (a, first) = join("First")
        val (b, second) = join("Second")
        commands.execute(a, "market join")
        commands.execute(b, "market join")
        commands.execute(a, "market start")
        node.call(PlayerTickEvent(a))
        b.inputs().refresh(false, false, false, false, false, true, false)
        node.call(PlayerInputEvent(b, false, false, false, false, false, false, false))
        assertEquals(b.entityId, second.cameras.last())
        assertEquals(1, first.cameras.size)
        runtime.close()
        assertEquals(a.entityId, first.cameras.last())
    }

    @Test
    fun onlyMapSuppliedSceneActivatesCommand() {
        assertNull(MarketRuntime.load(root.resolve("absent"), world, null) { true })
        assertNotNull(MarketRuntime.load(root, world, null) { true })
    }

    companion object {
        @BeforeAll
        @JvmStatic
        fun boot() {
            MinecraftServer.init()
        }
    }
}
