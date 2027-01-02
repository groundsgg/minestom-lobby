package gg.grounds.minestom.lobby.feature.cinematic

import gg.grounds.cinematic.actor.*
import gg.grounds.cinematic.asset.SceneDocument
import gg.grounds.cinematic.asset.SceneStore
import gg.grounds.cinematic.core.Pose
import gg.grounds.cinematic.core.Vec3
import gg.grounds.cinematic.minestom.playback.Result
import gg.grounds.cinematic.scene.Cinematic
import gg.grounds.cinematic.scene.Shot
import gg.grounds.dialogue.core.definition.DialogueBuilder
import gg.grounds.dialogue.core.definition.DialogueDefinition
import gg.grounds.dialogue.core.text.TextCatalog
import gg.grounds.dialogue.core.validation.*
import gg.grounds.lobby.CosmeticRestriction
import gg.grounds.minestom.lobby.feature.dialogue.*
import gg.grounds.minestom.lobby.feature.spawn.SpawnCommand
import gg.grounds.minestom.lobby.scene.decodeNpcModel
import gg.grounds.minestom.lobby.scene.lobbySceneFixture
import gg.grounds.resourcepacks.catalog.GroundsAssetCatalog
import gg.grounds.scene.format.LocalId
import gg.grounds.scene.format.Npc
import gg.grounds.scene.format.SceneId
import gg.grounds.scene.minestom.SceneRuntimeIdentity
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

class CinematicRuntimeTest {
    private val world = MinecraftServer.getInstanceManager().createInstanceContainer()
    private val commands = CommandManager()
    private val node = EventNode.all("market-test")
    private val root = Path.of("src/test/resources")
    private val document = SceneStore(root.resolve("cinematics/scenes")).load("market").document!!
    private val scene = CinematicScene(document)
    private val harbor =
        CinematicScene(SceneStore(root.resolve("cinematics/scenes")).load("harbor").document!!)
    private var now = 0L
    private val pin = gg.grounds.minestom.lobby.feature.dialogue.CinematicDialogues.assets.pin
    private val spawn = Pos(36.5, 65.0, 30.0)
    private val introPlan = Cinematic(listOf(Shot("market"))).compile(document.paths::getValue)
    private val intro = LobbyIntro(world, spawn, introPlan) { now }
    private val runtime =
        CinematicRuntime(
            mapOf(scene.id to scene, harbor.id to harbor),
            world,
            pin,
            { it.username != "Guest" },
            intro,
            true,
        ) {
            now
        }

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
            assertEquals(command != "spawn", CosmeticRestriction.CAMERA.active(player))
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
        val gate = scene.open(a, true, runtime.dialogues)
        val square = scene.open(b, false, runtime.dialogues)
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
    fun unrelatedSceneHasIndependentQueueAndAuthoredBranches() {
        val (a, first) = join("Pier")
        val (b, second) = join("Beacon")
        val (c, third) = join("Waiting")
        val (guest, other) = join("Guest")
        commands.execute(guest, "cineplay harbor")
        commands.execute(c, "market join")
        commands.execute(a, "cineplay harbor join")
        commands.execute(b, "cineplay harbor join")
        commands.execute(a, "cineplay harbor start")
        fun frame(t: Int) {
            now = t * 100000000L
            for (player in listOf(a, b, c, guest)) node.call(PlayerTickEvent(player))
            drainDialogue()
        }
        for (i in 0..12) frame(i)
        assertTrue(other.cameras.isEmpty())
        assertTrue(third.cameras.isEmpty())
        assertEquals(1, first.cameras.size)
        assertEquals(1, second.cameras.size)
        commands.execute(a, "market skip")
        assertEquals(1, first.cameras.size)
        commands.execute(a, "cineplay harbor answer pier")
        commands.execute(b, "cineplay harbor answer beacon")
        drainDialogue()
        for (i in 13..80) frame(i)
        assertEquals(a.entityId, first.cameras.last())
        assertEquals(b.entityId, second.cameras.last())
        assertTrue(first.packets.any { it is SoundEffectPacket })
        assertFalse(second.packets.any { it is SoundEffectPacket })
        commands.execute(c, "market start")
        frame(81)
        assertEquals(1, third.cameras.size)
    }

    @Test
    fun catalogueUsesTerminalNodesInsteadOfIntermediateChoiceIds(
        @org.junit.jupiter.api.io.TempDir dir: Path
    ) {
        val id = StageDialogueContent.DIALOGUE_ID
        val owner =
            LobbyDialogues(
                world,
                SceneRuntimeIdentity(SceneId("test:harbor"), "test:map", 1),
                listOf(LobbyDialogueBinding(LocalId("guide"), spawn, id, "guide")),
                content = { name, generation ->
                    val graph =
                        DialogueBuilder.dialogue(name)
                            .node(
                                "start",
                                DialogueDefinition.Message(
                                    "guide",
                                    "question",
                                    null,
                                    listOf(
                                        DialogueDefinition.Choice(
                                            "left",
                                            "one",
                                            "confirm",
                                            false,
                                            null,
                                        ),
                                        DialogueDefinition.Choice(
                                            "right",
                                            "two",
                                            "beacon",
                                            false,
                                            null,
                                        ),
                                    ),
                                    null,
                                ),
                            )
                            .node(
                                "confirm",
                                DialogueDefinition.Message(
                                    "guide",
                                    "detail",
                                    null,
                                    emptyList(),
                                    "pier",
                                ),
                            )
                            .node("pier", DialogueDefinition.End("completed"))
                            .node("beacon", DialogueDefinition.End("completed"))
                            .build()
                    val texts =
                        TextCatalog(
                            mapOf(
                                "en" to
                                    mapOf(
                                        "speaker.guide" to "Guide",
                                        "question" to "Where?",
                                        "one" to "Dock",
                                        "two" to "Tower",
                                        "detail" to "Follow me.",
                                    )
                            )
                        )
                    val report =
                        DialogueValidator()
                            .validate(
                                graph,
                                texts,
                                HostCatalog(
                                    generation,
                                    setOf("guide"),
                                    emptyMap(),
                                    emptyMap(),
                                    emptySet(),
                                    setOf("dialogue.choices"),
                                    false,
                                ),
                                ValidationLimits.defaults(),
                            )
                    requireNotNull(report.validated) { report.problems.toString() }
                },
            )
        val files = java.nio.file.Files.createDirectories(dir.resolve("cinematics/scenes"))
        val source = java.nio.file.Files.readString(root.resolve("cinematics/scenes/harbor.json"))
        val json =
            source.substringBefore("\"text\":") +
                """ "dialogueId":"$id","outcomes":["pier","beacon"]}],"decision":""" +
                source.substringAfter("\"decision\":")
        java.nio.file.Files.writeString(files.resolve("harbor.json"), json)
        val doc = requireNotNull(SceneStore(files).load("harbor").document)
        assertNull(CinematicRuntime.load(dir, world, pin) { true })
        assertEquals("$.dialogue[0].outcomes", doc.checkDialogues { setOf("left", "right") }?.path)
        assertNull(doc.checkDialogues(owner::cinematicOutcomes))
        val playback =
            CinematicRuntime(
                mapOf("harbor" to CinematicScene(doc)),
                world,
                pin,
                { true },
                dialogueOwner = owner,
            ) {
                now
            }
        val events = EventNode.all("catalogue")
        val local = CommandManager()
        playback.register(events, local)
        try {
            val (a, first) = join("Pier")
            val (b, second) = join("Beacon")
            fun frame(i: Int) {
                now = i * 100000000L
                for (player in listOf(a, b)) events.call(PlayerTickEvent(player))
                drainDialogue()
            }
            for (player in listOf(a, b)) local.execute(player, "cineplay harbor")
            for (i in 0..12) frame(i)
            local.execute(a, "cineplay harbor answer left")
            local.execute(b, "cineplay harbor answer right")
            drainDialogue()
            for (i in 13..60) frame(i)
            assertEquals(1, first.cameras.size)
            assertEquals(b.entityId, second.cameras.last())
            repeat(2) {
                a.inputs().refresh(false, false, false, false, true, false, false)
                events.call(PlayerInputEvent(a, false, false, false, false, false, false, false))
                a.inputs().refresh(false, false, false, false, false, false, false)
                drainDialogue()
            }
            for (i in 61..125) frame(i)
            assertEquals(a.entityId, first.cameras.last())
            assertTrue(first.packets.any { it is SoundEffectPacket })
            assertFalse(second.packets.any { it is SoundEffectPacket })
        } finally {
            playback.close()
            owner.closeAsync()
            drainDialogue()
        }
    }

    @Test
    fun guideHudSpeaksOnlyOnceToTheViewerAndStopsOnSkip(
        @org.junit.jupiter.api.io.TempDir dir: Path
    ) {
        val id = "grounds:lobby-guide"
        val owner =
            LobbyDialogues(
                world,
                SceneRuntimeIdentity(SceneId("test:harbor"), "test:map", 1),
                listOf(LobbyDialogueBinding(LocalId("spawn-guide"), spawn, id, "guide")),
                proxyPackEnabled = true,
                locale = { "en" },
                observeLocale = { _, _ -> AutoCloseable {} },
            )
        val files = java.nio.file.Files.createDirectories(dir.resolve("cinematics/scenes"))
        val source =
            com.google.gson.JsonParser.parseString(
                    java.nio.file.Files.readString(root.resolve("cinematics/scenes/harbor.json"))
                )
                .asJsonObject
        source.getAsJsonArray("dialogue")[0].asJsonObject.apply {
            remove("text")
            remove("choices")
            addProperty("dialogueId", id)
            add("outcomes", com.google.gson.JsonArray().apply { add("end") })
        }
        source.getAsJsonObject("decision").getAsJsonObject("branches").apply {
            add("end", remove("pier"))
            remove("beacon")
        }
        source.getAsJsonObject("chapters").remove("tower")
        java.nio.file.Files.writeString(files.resolve("harbor.json"), source.toString())
        val result = SceneStore(files).load("harbor")
        val doc = requireNotNull(result.document) { result.problem.toString() }
        assertNull(doc.checkDialogues(owner::cinematicOutcomes))
        val playback =
            CinematicRuntime(
                mapOf("harbor" to CinematicScene(doc)),
                world,
                pin,
                { true },
                dialogueOwner = owner,
            ) {
                now
            }
        val events = EventNode.all("guide")
        val local = CommandManager()
        playback.register(events, local)
        try {
            val (a, viewer) = join("Viewer")
            val (_, other) = join("Neighbour")
            playback.confirmPack(a, DialoguePackReadiness.State(1, true, pin))
            local.execute(a, "cineplay harbor")
            fun Connection.voices() =
                packets
                    .filterIsInstance<SoundEffectPacket>()
                    .map { it.soundEvent().key().asString() }
                    .filter { it.startsWith("dialogue:guide/") }
            for (i in 0..18) {
                now = i * 100000000L
                events.call(PlayerTickEvent(a))
                drainDialogue()
            }
            assertEquals(listOf("dialogue:guide/language/v03/welcome"), viewer.voices())
            assertTrue(other.voices().isEmpty())
            local.execute(a, "cineplay harbor skip")
            drainDialogue()
            assertTrue(viewer.packets.any { it is StopSoundPacket })
            assertEquals(a.entityId, viewer.cameras.last())
        } finally {
            playback.close()
            owner.closeAsync()
            drainDialogue()
        }
    }

    @Test
    fun mapActorsAnimatePrivateCopiesAndNeverClaimSharedCharacters() {
        val zero = gg.grounds.scene.format.Vec3(0.0, 0.0, 0.0)
        val npc =
            lobbySceneFixture(GroundsAssetCatalog.catalog, zero, zero)
                .elements
                .filterIsInstance<Npc>()
                .single()
        val model =
            decodeNpcModel(
                """{"schemaVersion":1,"asset":"grounds:editor/guide","bounds":{"center":[0,1,0],"size":[1,2,1]},"bones":[{"id":"body","parent":null,"origin":[0,0,0],"rotation":[0,0,0]}],"parts":[{"bone":"body","model":"grounds:npc_parts/test/body","center":[0,1,0],"pivot":[0,1,0],"rotation":[0,0,0]}],"animations":{"wave":{"loop":"once","length":2,"tracks":{"body":{"position":[{"time":0,"value":[0,0,0],"interpolation":"linear"},{"time":2,"value":[0,2,0],"interpolation":"linear"}]}}}},"sounds":{}}"""
            )
        val actors = CinematicActors(mapOf(npc.body to model), listOf(npc))
        val point = Vec3(36.0, 65.0, 30.0)
        fun role(ref: String, source: ActorSource, clip: String = "wave") =
            Actor("guide", ref, listOf(Waypoint(point)), source, listOf(ClipWindow(0.0, 1.0, clip)))
        val template = role(npc.id.value, ActorSource.TEMPLATE)
        val direct = role(npc.body.value, ActorSource.MODEL)
        actors.validate(template)
        actors.validate(direct)
        assertFailsWith<IllegalArgumentException> {
            actors.validate(role("missing", ActorSource.TEMPLATE))
        }
        assertFailsWith<IllegalArgumentException> {
            actors.validate(role(npc.id.value, ActorSource.WORLD))
        }
        assertFailsWith<IllegalArgumentException> {
            actors.validate(role(npc.body.value, ActorSource.MODEL, "missing"))
        }
        val (a, first) = join("First")
        val (b, second) = join("Second")
        first.packets.clear()
        second.packets.clear()
        val before = world.entities.toSet()
        val pose = Pose(point, Vec3(36.0, 65.0, 31.0))
        val one = actors.bind(a, template)
        val two = actors.bind(b, direct)
        one.render(template.root(0.0), ClipPose("wave", 0.0, 0.0), pose)
        assertTrue(second.packets.isEmpty())
        two.render(direct.root(0.0), ClipPose("wave", 0.0, 0.0), pose)
        one.render(template.root(0.0), ClipPose("wave", 1.0, 0.0), pose)
        assertEquals(2, first.packets.filterIsInstance<EntityMetaDataPacket>().size)
        assertNotEquals(
            first.packets.filterIsInstance<SpawnEntityPacket>().single().entityId,
            second.packets.filterIsInstance<SpawnEntityPacket>().single().entityId,
        )
        one.close()
        one.close()
        assertEquals(1, first.packets.filterIsInstance<DestroyEntitiesPacket>().size)
        assertTrue(second.packets.none { it is DestroyEntitiesPacket })
        two.close()
        assertEquals(1, second.packets.filterIsInstance<DestroyEntitiesPacket>().size)
        assertEquals(before, world.entities.toSet())
    }

    @Test
    fun catalogueDoesNotRequireMarketAndRejectsBrokenSiblings() {
        val directory = java.nio.file.Files.createTempDirectory("cine-catalogue")
        val files = java.nio.file.Files.createDirectories(directory.resolve("cinematics/scenes"))
        try {
            val text = java.nio.file.Files.readString(root.resolve("cinematics/scenes/harbor.json"))
            java.nio.file.Files.writeString(files.resolve("harbor.json"), text)
            java.nio.file.Files.writeString(
                files.resolve("broken.json"),
                text
                    .replace("harbor", "broken")
                    .replace("minecraft:block.bell.use", "minecraft:missing"),
            )
            val local = CommandManager()
            assertNotNull(CinematicRuntime.load(directory, world, null) { true }).use { host ->
                val events = EventNode.all("catalogue")
                host.register(events, local)
                assertNull(local.getCommand("market"))
                assertNotNull(local.getCommand("cineplay"))
                val (player, client) = join("Visitor")
                local.execute(player, "cineplay broken")
                local.execute(player, "cineplay ../market")
                events.call(PlayerTickEvent(player))
                assertTrue(client.cameras.isEmpty())
                local.execute(player, "cineplay harbor")
                events.call(PlayerTickEvent(player))
                host.leave(player)
                assertTrue(client.cameras.isNotEmpty())
            }
            assertNull(local.getCommand("cineplay"))
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun missingFallbackFailsBeforeAttachingCamera() {
        val (player, connection) = join("Viewer")
        val unsupported =
            CinematicScene(
                SceneDocument.fromJson(document.toJson().replace("demo:sparks", "demo:missing"))
            )
        assertFailsWith<IllegalArgumentException> {
            unsupported.open(player, false, runtime.dialogues)
        }
        assertTrue(connection.cameras.isEmpty())
        unsupported.open(player, true, runtime.dialogues).playback.close()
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
        assertNull(CinematicRuntime.load(root.resolve("absent"), world, null) { true })
        assertNotNull(CinematicRuntime.load(root, world, null) { true })
    }

    companion object {
        @BeforeAll
        @JvmStatic
        fun boot() {
            MinecraftServer.init()
        }
    }
}
