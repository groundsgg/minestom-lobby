package gg.grounds.minestom.lobby.feature.market

import gg.grounds.cinematic.asset.SceneDocument
import gg.grounds.cinematic.asset.SceneStore
import gg.grounds.cinematic.minestom.playback.Result
import gg.grounds.cinematic.scene.Cinematic
import gg.grounds.cinematic.scene.Shot
import gg.grounds.minestom.lobby.feature.cinematic.LobbyIntro
import gg.grounds.minestom.lobby.feature.dialogue.DialoguePackReadiness
import gg.grounds.minestom.lobby.feature.spawn.SpawnCommand
import java.net.SocketAddress
import java.nio.file.Path
import java.util.UUID
import kotlin.test.*
import net.kyori.adventure.resource.ResourcePackStatus
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.minestom.server.MinecraftServer
import net.minestom.server.command.CommandManager
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.Player
import net.minestom.server.event.EventDispatcher
import net.minestom.server.event.EventNode
import net.minestom.server.event.player.*
import net.minestom.server.network.packet.client.play.ClientHeldItemChangePacket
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
    private val scene = MarketScene(document, hotbarFont = true)
    private var now = 0L
    private val pin = gg.grounds.minestom.lobby.feature.dialogue.CinematicDialogues.assets.pin
    private val spawn = Pos(36.5, 65.0, 30.0)
    private val introPlan = Cinematic(listOf(Shot("market"))).compile(document.paths::getValue)
    private val intro = LobbyIntro(world, spawn, introPlan) { now }
    private val runtime =
        MarketRuntime(scene, world, pin, { it.username != "Guest" }, intro) { now }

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
        intro.register(node, commands, runtime::stopPlayback)
        runtime.register(node, commands)
        commands.register(
            SpawnCommand(spawn) { player ->
                runtime.leave(player)
                intro.stop(player)
            }
        )
    }

    private fun drainDialogue() {
        repeat(50) { world.scheduler().process() }
    }

    @AfterTest
    fun close() {
        runtime.close()
        drainDialogue()
        intro.close()
        world.players.toList().forEach { it.remove() }
        MinecraftServer.getInstanceManager().unregisterInstance(world)
    }

    @Test
    fun switchingCamerasRestoresTheViewerBeforeAttachingTheNextCamera() {
        val (player, client) = join("First")
        node.call(PlayerSpawnEvent(player, world, true))
        node.call(PlayerLoadedEvent(player))
        node.call(PlayerTickEvent(player))
        for (command in listOf("market", "intro", "market", "spawn")) {
            commands.execute(player, command)
            node.call(PlayerTickEvent(player))
        }
        assertEquals(8, client.cameras.size)
        client.cameras.chunked(2).forEach { (camera, restored) ->
            assertNotEquals(player.entityId, camera)
            assertEquals(player.entityId, restored)
        }
    }

    @Test
    fun groupStartCancelsPendingIntroAndReplayOnlyReplacesOneCamera() {
        val (a, first) = join("First")
        val (b, second) = join("Second")
        val pack = UUID.randomUUID()
        for (player in listOf(a, b)) {
            node.call(PlayerSpawnEvent(player, world, true))
            intro.expectPack(player, pack)
            node.call(PlayerLoadedEvent(player))
            commands.execute(player, "market join")
        }
        commands.execute(a, "market start")
        node.call(PlayerTickEvent(a))
        for (player in listOf(a, b)) {
            node.call(
                PlayerResourcePackStatusEvent(player, pack, ResourcePackStatus.SUCCESSFULLY_LOADED)
            )
            node.call(PlayerTickEvent(player))
        }
        assertEquals(1, first.cameras.size)
        assertEquals(1, second.cameras.size)
        commands.execute(a, "intro")
        node.call(PlayerTickEvent(a))
        assertEquals(3, first.cameras.size)
        assertEquals(a.entityId, first.cameras[1])
        now = 2000000000L
        node.call(PlayerTickEvent(b))
        assertEquals(1, second.cameras.size)
        assertTrue(second.packets.any { it is ParticlePacket })
    }

    @Test
    fun nativeHudPresentsNarrationAndSpeakerWithoutChatCopies() {
        val (player, client) = join("First")
        runtime.confirmPack(player, DialoguePackReadiness.State(1, true, pin))
        commands.execute(player, "market")
        for (i in 0..71) {
            now = i * 100000000L
            node.call(PlayerTickEvent(player))
            drainDialogue()
            if (i in listOf(8, 22, 51, 71)) {
                val bar = client.packets.filterIsInstance<ActionBarPacket>().last().text()
                val plain = PlainTextComponentSerializer.plainText().serialize(bar)
                assertTrue(plain.contains(if (i < 50) "Narrator" else "Guard"), plain)
                assertTrue(bar.toString().contains("grounds:cinematic/hud_below"))
            }
        }
        assertTrue(client.packets.none { it is SystemChatPacket })
        commands.execute(player, "market skip")
        drainDialogue()
        assertEquals(
            Component.empty(),
            client.packets.filterIsInstance<ActionBarPacket>().last().text(),
        )
    }

    @Test
    fun wheelRoutesSlotChangesThroughTheNativeHostOnlyWhileChoosing() {
        val (player, client) = join("Wheel")
        val original = player.gameMode
        val slot = player.heldSlot
        runtime.confirmPack(player, DialoguePackReadiness.State(1, true, pin))
        commands.execute(player, "market")
        fun frame(i: Int) {
            now = i * 100000000L
            node.call(PlayerTickEvent(player))
            drainDialogue()
        }
        fun infoMode() =
            client.packets
                .filterIsInstance<PlayerInfoUpdatePacket>()
                .flatMap { it.entries }
                .last { it.uuid == player.uuid }
                .gameMode
        fun label() =
            PlainTextComponentSerializer.plainText()
                .serialize(client.packets.filterIsInstance<ActionBarPacket>().last().text())
        fun scroll(index: Int) {
            val packet = PlayerPacketEvent(player, ClientHeldItemChangePacket(index.toShort()))
            EventDispatcher.call(packet)
            assertTrue(packet.isCancelled)
            node.call(packet)
            drainDialogue()
        }
        for (i in 0..65) frame(i)
        assertEquals(GameMode.SPECTATOR, infoMode())
        val camera = client.cameras.last()
        for (i in 66..72) frame(i)
        assertEquals(GameMode.ADVENTURE, infoMode())
        assertEquals(original, player.gameMode)
        player.inputs().refresh(false, false, false, false, true, false, false)
        node.call(PlayerInputEvent(player, false, false, false, false, false, false, false))
        drainDialogue()
        val before = label()
        scroll((slot + 8) % 9)
        assertNotEquals(before, label())
        scroll(slot.toInt())
        assertEquals(before, label())
        assertEquals(slot, player.heldSlot)
        assertEquals(camera, client.cameras.last())
        commands.execute(player, "market skip")
        drainDialogue()
        assertEquals(original, infoMode())
        assertEquals(player.entityId, client.cameras.last())
    }

    @Test
    fun lockedCameraUsesPerViewerKeysAndClearsBothPanels() {
        val (a, first) = join("First")
        val (b, second) = join("Second")
        commands.execute(a, "market join")
        commands.execute(b, "market join")
        commands.execute(a, "market start")
        fun frame(ms: Long) {
            now = ms * 1000000
            node.call(PlayerTickEvent(a))
            node.call(PlayerTickEvent(b))
        }
        fun press(
            player: Player,
            left: Boolean = false,
            right: Boolean = false,
            jump: Boolean = false,
            shift: Boolean = false,
        ) {
            player.inputs().refresh(false, false, left, right, jump, shift, false)
            node.call(PlayerInputEvent(player, false, false, false, false, false, false, false))
            player.inputs().refresh(false, false, false, false, false, false, false)
            node.call(PlayerInputEvent(player, false, false, left, right, jump, shift, false))
            drainDialogue()
        }
        for (player in listOf(a, b)) runtime.confirmPack(
            player,
            DialoguePackReadiness.State(1, true, pin),
        )
        fun Connection.bar() = packets.filterIsInstance<ActionBarPacket>().last().text()
        fun Connection.label() = PlainTextComponentSerializer.plainText().serialize(bar())
        for (i in 0..71) frame(100L * i)
        drainDialogue()
        val revealing = first.label()
        assertTrue(first.bar().toString().contains("grounds:cinematic/hud_below"))
        press(a, jump = true)
        press(b, jump = true)
        val initial = first.label()
        assertNotEquals(revealing, initial)
        assertTrue(initial.contains("Where would you like to go?"), initial)
        assertEquals(initial, second.label())
        press(a, right = true)
        val changed = first.label()
        assertNotEquals(initial, changed)
        assertEquals(initial, second.label())
        press(a, left = true)
        assertEquals(initial, first.label())
        press(a, right = true)
        assertEquals(changed, first.label())
        press(a, jump = true)
        frame(7200)
        drainDialogue()
        assertEquals(Component.empty(), first.bar())
        assertEquals(initial, second.label())
        press(b, shift = true, jump = true)
        assertEquals(Component.empty(), second.bar())
        assertEquals(b.entityId, second.cameras.last())
        assertNotEquals(a.entityId, first.cameras.last())
    }

    @Test
    fun independentChoicesTravelAndCutThroughBothEndings() {
        val (a, first) = join("First")
        val (b, second) = join("Second")
        runtime.confirmPack(a, DialoguePackReadiness.State(1, true, pin))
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
            drainDialogue()
            if (viewer === gate) assertTrue(first.packets.any { it is ActionBarPacket })
            else assertTrue(second.packets.any { it is SystemChatPacket })
            val choice = if (viewer === gate) "gate" else "square"
            viewer.dialogue.answer(choice)
            drainDialogue()
            viewer.dialogue.tick()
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
        drainDialogue()
        commands.execute(b, "market square")
        drainDialogue()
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
