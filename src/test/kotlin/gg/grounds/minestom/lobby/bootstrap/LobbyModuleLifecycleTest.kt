package gg.grounds.minestom.lobby.bootstrap

import gg.grounds.lobby.LobbyNavigatorService
import gg.grounds.lobby.scene.LobbySceneCatalogs
import gg.grounds.minestom.lobby.config.LobbyConfiguration
import gg.grounds.minestom.lobby.development.StageLobbyDialogue
import gg.grounds.minestom.lobby.scene.*
import gg.grounds.minestom.lobby.scene.ControlledRuntime
import gg.grounds.minestom.lobby.scene.TestPlayer
import gg.grounds.minestom.lobby.scene.lobbySceneFixture
import gg.grounds.minestom.lobby.scene.with
import gg.grounds.minestom.lobby.world.LoadedLobbyMap
import gg.grounds.minestom.lobby.world.LobbyMap
import gg.grounds.minestom.lobby.world.LobbyMapSource
import gg.grounds.modules.ServiceRegistry
import gg.grounds.modules.core.DefaultServiceRegistry
import gg.grounds.modules.register
import gg.grounds.resourcepacks.catalog.GroundsAssetCatalog
import gg.grounds.runtime.GroundsServerContext
import gg.grounds.runtime.RuntimeEnvironment
import gg.grounds.runtime.ServerType
import gg.grounds.scene.format.*
import gg.grounds.scene.minestom.*
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.event.Event
import net.minestom.server.event.EventNode
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class LobbyModuleLifecycleTest {
    @TempDir lateinit var root: Path

    @Test
    fun `disabled malformed demo addon and LOD inputs still admit the base world`() {
        val module =
            LobbyModule(
                fatalStop = {},
                configuration =
                    LobbyConfiguration.capture(
                        mapOf(
                            "GROUNDS_NPC_DEMO_ENABLED" to "TRUE",
                            "GROUNDS_NPC_ADDON_URL" to "malformed URI",
                            "GROUNDS_NPC_ADDON_SHA1" to "invalid",
                            "GROUNDS_LOD_SERVING_ENABLED" to "TRUE",
                            "GROUNDS_LOD_SERVING_CAPABILITY_FILE" to "relative",
                            "GROUNDS_LOD_PILOT_GENERATOR_SHA256" to "invalid",
                        ),
                        null,
                    ),
                createWorld = ::world,
            )
        try {
            module.install(SceneContext())
            assertNotNull(MinecraftServer.getCommandManager().getCommand("spawn"))
        } finally {
            module.stop()
        }
    }

    @Test
    fun `invalid enabled LOD and conflicting modes stay optional during installation`() {
        listOf(
                mapOf(
                    "GROUNDS_LOD_SERVING_ENABLED" to "true",
                    "GROUNDS_LOD_SERVING_GENERATOR_SHA256" to "invalid",
                ),
                mapOf(
                    "GROUNDS_LOD_SERVING_ENABLED" to "true",
                    "GROUNDS_LOD_PILOT_ENABLED" to "true",
                ),
            )
            .forEach { env ->
                val module =
                    LobbyModule(
                        fatalStop = {},
                        configuration = LobbyConfiguration.capture(env, null),
                        createWorld = ::world,
                    )
                try {
                    module.install(SceneContext())
                    assertNotNull(MinecraftServer.getCommandManager().getCommand("spawn"))
                } finally {
                    module.stop()
                }
            }
    }

    @Test
    fun `bad enabled demo fails before world creation and configured content loading`() {
        var worlds = 0
        val module =
            LobbyModule(
                fatalStop = {},
                configuration =
                    LobbyConfiguration.capture(
                        mapOf("GROUNDS_NPC_DEMO_ENABLED" to "true", "GROUNDS_NPC_CONTENT" to ""),
                        null,
                    ),
                createWorld = {
                    worlds++
                    world()
                },
            )
        val failure =
            assertThrows(IllegalArgumentException::class.java) { module.install(SceneContext()) }
        assertEquals("NPC demo may only activate on Stage", failure.message)
        assertEquals(0, worlds)
    }

    @Test
    fun `enabled demo pack validation precedes world creation and unused configured content`() {
        var worlds = 0
        val module =
            LobbyModule(
                fatalStop = {},
                configuration =
                    LobbyConfiguration.capture(
                        mapOf(
                            "GROUNDS_NPC_DEMO_ENABLED" to "true",
                            "GROUNDS_PERMISSION_ENVIRONMENT" to "stage",
                            "GROUNDS_NPC_CONTENT" to "",
                        ),
                        null,
                    ),
                createWorld = {
                    worlds++
                    world()
                },
            )
        try {
            val failure =
                assertThrows(IllegalArgumentException::class.java) {
                    module.install(SceneContext())
                }
            assertEquals("NPC demo addon digest missing", failure.message)
            assertEquals(0, worlds)
            assertNull(MinecraftServer.getCommandManager().getCommand("spawn"))
            assertNull(MinecraftServer.getCommandManager().getCommand("npctest"))
        } finally {
            module.stop()
        }
    }

    @Test
    fun `partial authored Story failure precedes invalid configured content and cleans the world`() {
        Files.createDirectories(root.resolve("texts"))
        Files.writeString(root.resolve("texts/en.json"), "{}")
        val created = world()
        val neutral =
            LobbyModule(
                fatalStop = {},
                configuration = LobbyConfiguration.capture(emptyMap(), null),
                createWorld = { created },
            )
        val expected =
            assertThrows(IllegalArgumentException::class.java) { neutral.install(SceneContext()) }
        val repeated = world()
        val configured =
            LobbyModule(
                fatalStop = {},
                configuration =
                    LobbyConfiguration.capture(mapOf("GROUNDS_NPC_CONTENT" to ""), null),
                createWorld = { repeated },
            )
        val actual =
            assertThrows(IllegalArgumentException::class.java) {
                configured.install(SceneContext())
            }
        assertEquals(expected.message, actual.message)
        assertFalse(MinecraftServer.getInstanceManager().instances.contains(repeated.instance))
        assertNull(MinecraftServer.getCommandManager().getCommand("spawn"))
    }

    @Test
    fun `partial authored sidecars prevent readiness before commands even without scene`() {
        Files.createDirectories(root.resolve("texts"))
        Files.writeString(root.resolve("texts/en.json"), "{}")
        val context = SceneContext()
        val module =
            LobbyModule(
                fatalStop = {},
                configuration = LobbyConfiguration.capture(emptyMap(), null),
                createWorld = ::world,
            )
        try {
            assertThrows(IllegalArgumentException::class.java) { module.install(context) }
            assertNull(MinecraftServer.getCommandManager().getCommand("spawn"))
            assertEquals(0, context.nodes.size)
        } finally {
            module.stop()
        }
    }

    @Test
    fun `runtime startup failure reaches the injected fatal stop callback`() {
        val fixture = scene()
        writeScene(fixture.with(elements = fixture.elements.filterIsInstance<Prop>()))
        val fatal = CountDownLatch(1)
        val creation = CompletableFuture<SceneRuntimeCreationResult>()
        val module =
            LobbyModule(
                fatalStop = { fatal.countDown() },
                configuration = LobbyConfiguration.capture(emptyMap(), null),
                createWorld = ::world,
                createRuntime = { creation },
            )
        try {
            module.install(SceneContext())
            module.start()
            creation.completeExceptionally(IllegalStateException("renderer failed"))
            assertTrue(fatal.await(2, TimeUnit.SECONDS))
        } finally {
            module.stop()
        }
    }

    @Test
    fun `cleanup failure prevents a successful shutdown return`() {
        val fixture = scene()
        writeScene(fixture.with(elements = fixture.elements.filterIsInstance<Prop>()))
        val runtime = ControlledRuntime()
        val module =
            LobbyModule(
                fatalStop = {},
                configuration = LobbyConfiguration.capture(emptyMap(), null),
                createWorld = ::world,
                createRuntime = {
                    CompletableFuture.completedFuture(SceneRuntimeCreationResult.Success(runtime))
                },
            )
        module.install(SceneContext())
        module.start()
        runtime.closed.completeExceptionally(IllegalStateException("cleanup failed"))
        assertThrows(IllegalStateException::class.java) { module.stop() }
        assertNull(MinecraftServer.getCommandManager().getCommand("spawn"))
    }

    @Test
    fun `bad selected scene fails installation before listeners or commands`() {
        Files.writeString(root.resolve("scene.json"), "invalid")
        val context = SceneContext()
        val module =
            LobbyModule(
                fatalStop = {},
                configuration =
                    LobbyConfiguration.capture(mapOf("GROUNDS_DIALOGUE_DISTRIBUTION" to ""), null),
                createWorld = ::world,
            )
        try {
            assertThrows(IllegalStateException::class.java) { module.install(context) }
            assertNull(MinecraftServer.getCommandManager().getCommand("spawn"))
            assertEquals(0, context.nodes.size)
        } finally {
            module.stop()
        }
    }

    @Test
    fun `selected navigator action requires the installed service before registration`() {
        writeScene()
        val context = SceneContext()
        val module =
            LobbyModule(
                fatalStop = {},
                configuration = LobbyConfiguration.capture(emptyMap(), null),
                createWorld = ::world,
            )
        try {
            val failure =
                assertThrows(IllegalStateException::class.java) { module.install(context) }
            assertTrue(failure.message.orEmpty().contains("navigator", ignoreCase = true))
            assertNull(MinecraftServer.getCommandManager().getCommand("spawn"))
            assertEquals(0, context.nodes.size)
        } finally {
            module.stop()
        }
    }

    @Test
    fun `scene without navigator action does not require its service`() {
        val fixture = scene()
        writeScene(fixture.with(elements = fixture.elements.filterIsInstance<Prop>()))
        var request: SceneRuntimeRequest? = null
        val module =
            LobbyModule(
                fatalStop = {},
                configuration = LobbyConfiguration.capture(emptyMap(), null),
                createWorld = ::world,
                createRuntime = {
                    request = it
                    CompletableFuture.completedFuture(
                        SceneRuntimeCreationResult.Success(
                            ControlledRuntime().apply { closed.complete(null) }
                        )
                    )
                },
            )
        try {
            module.install(SceneContext())
            assertNotNull(MinecraftServer.getCommandManager().getCommand("spawn"))
            module.start()
            assertNotNull(request)
        } finally {
            module.stop()
        }
    }

    @Test
    fun `module starts runtime after install and waits cleanup before returning to provider teardown`() {
        writeScene()
        val context = SceneContext()
        val opened = CompletableFuture<Boolean>()
        val requestedPlayers = mutableListOf<Player>()
        context.services.register<LobbyNavigatorService>(
            object : LobbyNavigatorService {
                override fun open(player: Player): CompletableFuture<Boolean> {
                    requestedPlayers += player
                    return opened
                }
            }
        )
        val creation = CompletableFuture<SceneRuntimeCreationResult>()
        var request: SceneRuntimeRequest? = null
        val world = world()
        val module =
            LobbyModule(
                fatalStop = {},
                configuration = LobbyConfiguration.capture(emptyMap(), null),
                createWorld = { world },
                createRuntime = {
                    request = it
                    creation
                },
            )
        var stopping: Thread? = null
        val runtimeClosed = CompletableFuture<Void>()
        val closeEntered = CountDownLatch(1)
        val runtime =
            object : SceneRuntime {
                override val identity
                    get() = request!!.identity

                override val isClosed
                    get() = closeEntered.count == 0L

                override fun close(): CompletableFuture<Void> {
                    closeEntered.countDown()
                    return runtimeClosed
                }
            }
        try {
            module.install(context)
            assertNull(request, "Install must not create a runtime before ticks begin")
            module.start()
            assertNotNull(request)
            val startedRequest = request!!
            assertSame(world.instance, startedRequest.instance)
            assertEquals(
                "local:" + root.toAbsolutePath().normalize(),
                startedRequest.identity.mapId,
            )
            assertFalse(
                startedRequest.effects.supports(AssetKey("grounds:editor/marker"), AssetKind.SOUND)
            )
            val player = TestPlayer()
            player.setInstance(world.instance, Pos.ZERO).join()
            assertFalse(startedRequest.playerPolicy.hasPermission(player, "lobby.anything"))
            val action =
                startedRequest.actionRegistry.handlerFor(LobbySceneCatalogs.OPEN_NAVIGATOR)!!
            val actionResult =
                action
                    .execute(
                        SceneActionContext(
                            startedRequest.identity,
                            player,
                            LocalId("navigator"),
                            SceneTrigger.RIGHT_CLICK,
                            SceneHand.MAIN,
                            0,
                            emptyMap(),
                            SceneViewerVisualState(),
                        )
                    )
                    .toCompletableFuture()
            assertEquals(listOf(player), requestedPlayers)
            opened.complete(true)
            assertEquals(SceneActionResult.Success, actionResult.join())

            creation.complete(SceneRuntimeCreationResult.Success(runtime))
            val returned = CompletableFuture<Void>()
            stopping =
                Thread.ofPlatform().start {
                    module.stop()
                    returned.complete(null)
                }
            assertTrue(closeEntered.await(2, TimeUnit.SECONDS))
            assertFalse(returned.isDone, "Provider teardown cannot begin before scene cleanup")
            val joining = AsyncPlayerConfigurationEvent(TestPlayer(), true)
            // Keep a reference to the removed node to exercise an already-dispatched event.
            Thread.startVirtualThread { context.nodes.single().call(joining) }.join()
            assertNull(joining.spawningInstance)
            runtimeClosed.complete(null)
            returned.get(2, TimeUnit.SECONDS)
            assertNull(MinecraftServer.getCommandManager().getCommand("spawn"))
        } finally {
            creation.complete(SceneRuntimeCreationResult.Success(runtime))
            runtimeClosed.complete(null)
            stopping?.join(2000)
            module.stop()
            world.instance.entities.toList().forEach { it.remove() }
            MinecraftServer.getInstanceManager().unregisterInstance(world.instance)
        }
    }

    @Test
    fun `terrain preparation failure leaves no registered world or admission listener`() {
        val fixture = scene()
        val npc = fixture.elements.filterIsInstance<Npc>().single()
        val dialogue =
            npc.with(
                bindings =
                    listOf(
                        TriggerBinding(
                            SceneTrigger.RIGHT_CLICK,
                            listOf(HandCondition(SceneHand.MAIN)),
                            0,
                            0,
                            listOf(
                                ApplicationAction(
                                    LobbySceneCatalogs.START_DIALOGUE,
                                    mapOf(
                                        LobbySceneCatalogs.DIALOGUE_ID to
                                            StringArgument(StageLobbyDialogue.DIALOGUE_ID),
                                        LobbySceneCatalogs.SPEAKER to
                                            StringArgument(StageLobbyDialogue.SPEAKER_ROLE),
                                    ),
                                )
                            ),
                        )
                    )
            )
        writeScene(
            fixture.with(
                catalogs =
                    fixture.catalogs.copy(
                        actions =
                            CatalogReference(
                                LobbySceneCatalogs.DIALOGUE.id,
                                LobbySceneCatalogs.DIALOGUE.version,
                            )
                    ),
                elements = listOf(dialogue),
            )
        )
        val created = world()
        val global = MinecraftServer.getGlobalEventHandler()
        val before = global.children.toSet()
        val terrainFailure = IllegalStateException("broken terrain fixture")
        val loads = java.util.concurrent.atomic.AtomicInteger()
        val observedOwners = java.util.concurrent.ConcurrentHashMap.newKeySet<EventNode<Event>>()
        created.instance.setChunkLoader(
            object : net.minestom.server.instance.ChunkLoader {
                override fun loadChunk(
                    instance: net.minestom.server.instance.Instance,
                    x: Int,
                    z: Int,
                ): net.minestom.server.instance.Chunk? {
                    assertSame(created.instance, instance)
                    loads.incrementAndGet()
                    val owner =
                        (global.children.toSet() - before).single {
                            it.name.startsWith("lobby-dialogues-")
                        }
                    observedOwners.add(owner)
                    throw terrainFailure
                }

                override fun saveChunk(chunk: net.minestom.server.instance.Chunk) = Unit
            }
        )
        val context = SceneContext()
        val module =
            LobbyModule(
                fatalStop = {},
                configuration = LobbyConfiguration.capture(emptyMap(), null),
                createWorld = { created },
            )
        try {
            val failure = assertThrows(Exception::class.java) { module.install(context) }
            assertTrue(
                generateSequence<Throwable>(failure) { it.cause }.any { it === terrainFailure }
            )
            assertTrue(loads.get() > 0, "The failing terrain loader must actually run")
            assertEquals(
                1,
                observedOwners.size,
                "The terrain loader must see the one actual dialogue owner",
            )
            assertTrue(observedOwners.none { it in global.children })
            assertFalse(MinecraftServer.getInstanceManager().instances.contains(created.instance))
            assertTrue(context.nodes.isEmpty())
            assertEquals(before, MinecraftServer.getGlobalEventHandler().children.toSet())
            assertNull(MinecraftServer.getCommandManager().getCommand("spawn"))
        } finally {
            module.stop()
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(
        strings = ["directory", "digest", "blank", "malformed"]
    )
    fun `configured verification denial preserves runtime handlers commands and cleanup`(
        mode: String
    ) {
        val base = scene()
        val npc = base.elements.filterIsInstance<Npc>().single()
        val dialogueNpc =
            npc.with(
                bindings =
                    npc.bindings +
                        listOf(
                            TriggerBinding(
                                SceneTrigger.RIGHT_CLICK,
                                listOf(HandCondition(SceneHand.MAIN)),
                                0,
                                0,
                                listOf(
                                    ApplicationAction(
                                        LobbySceneCatalogs.START_DIALOGUE,
                                        mapOf(
                                            LobbySceneCatalogs.DIALOGUE_ID to
                                                StringArgument(StageLobbyDialogue.DIALOGUE_ID),
                                            LobbySceneCatalogs.SPEAKER to
                                                StringArgument(StageLobbyDialogue.SPEAKER_ROLE),
                                        ),
                                    )
                                ),
                            )
                        )
            )
        writeScene(
            base.with(
                catalogs =
                    SceneCatalogReferences(
                        base.catalogs.assets,
                        CatalogReference(
                            LobbySceneCatalogs.DIALOGUE.id,
                            LobbySceneCatalogs.DIALOGUE.version,
                        ),
                    ),
                elements = listOf(dialogueNpc) + base.elements.filterIsInstance<Prop>(),
            )
        )
        val environment =
            when (mode) {
                "directory" -> mapOf("GROUNDS_DIALOGUE_DISTRIBUTION" to root.toString())
                "digest" -> mapOf("GROUNDS_DIALOGUE_BINDING_SHA256" to "a".repeat(64))
                "blank" ->
                    mapOf(
                        "GROUNDS_DIALOGUE_DISTRIBUTION" to "",
                        "GROUNDS_DIALOGUE_BINDING_SHA256" to "",
                    )
                else ->
                    mapOf(
                        "GROUNDS_DIALOGUE_DISTRIBUTION" to root.toString(),
                        "GROUNDS_DIALOGUE_BINDING_SHA256" to "invalid",
                    )
            }
        val created = world()
        var requested: SceneRuntimeRequest? = null
        val runtime = ControlledRuntime().apply { closed.complete(null) }
        var fatal = false
        val module =
            LobbyModule(
                fatalStop = { fatal = true },
                configuration = LobbyConfiguration.capture(environment, null),
                createWorld = { created },
                createRuntime = {
                    requested = it
                    CompletableFuture.completedFuture(SceneRuntimeCreationResult.Success(runtime))
                },
            )
        val player = TestPlayer()
        try {
            val context = SceneContext()
            var menusOpened = 0
            context.services.register<LobbyNavigatorService>(
                object : LobbyNavigatorService {
                    override fun open(player: Player): CompletableFuture<Boolean> {
                        menusOpened++
                        return CompletableFuture.completedFuture(true)
                    }
                }
            )
            module.install(context)
            assertNotNull(MinecraftServer.getCommandManager().getCommand("spawn"))
            assertTrue(context.nodes.isNotEmpty())
            module.start()
            val request = requested!!
            player.setInstance(created.instance, Pos.ZERO).join()
            val handler = request.actionRegistry.handlerFor(LobbySceneCatalogs.START_DIALOGUE)!!
            val result =
                handler
                    .execute(
                        SceneActionContext(
                            request.identity,
                            player,
                            npc.id,
                            SceneTrigger.RIGHT_CLICK,
                            SceneHand.MAIN,
                            0,
                            mapOf(
                                LobbySceneCatalogs.DIALOGUE_ID to
                                    StringArgument(StageLobbyDialogue.DIALOGUE_ID),
                                LobbySceneCatalogs.SPEAKER to
                                    StringArgument(StageLobbyDialogue.SPEAKER_ROLE),
                            ),
                            SceneViewerVisualState(),
                        )
                    )
                    .toCompletableFuture()
                    .join()
            assertInstanceOf(SceneActionResult.Rejected::class.java, result)
            assertTrue(
                (result as SceneActionResult.Rejected).toString().contains("admission"),
                result.toString(),
            )
            assertFalse(fatal)
            val menuResult =
                request.actionRegistry
                    .handlerFor(LobbySceneCatalogs.OPEN_NAVIGATOR)!!
                    .execute(
                        SceneActionContext(
                            request.identity,
                            player,
                            npc.id,
                            SceneTrigger.RIGHT_CLICK,
                            SceneHand.MAIN,
                            0,
                            emptyMap(),
                            SceneViewerVisualState(),
                        )
                    )
                    .toCompletableFuture()
                    .join()
            assertEquals(SceneActionResult.Success, menuResult)
            assertEquals(1, menusOpened)
            val joining = AsyncPlayerConfigurationEvent(TestPlayer(), true)
            Thread.startVirtualThread { context.nodes.single().call(joining) }.join()
            assertSame(created.instance, joining.spawningInstance)
        } finally {
            module.stop()
            player.remove()
        }
        assertNull(MinecraftServer.getCommandManager().getCommand("spawn"))
        assertEquals(1, runtime.closeCalls)
        MinecraftServer.getInstanceManager().unregisterInstance(created.instance)
    }

    @Test
    fun `configured denial with absent scene keeps spawn admission and stop safe`() {
        val created = world()
        val module =
            LobbyModule(
                fatalStop = {},
                configuration =
                    LobbyConfiguration.capture(
                        mapOf("GROUNDS_DIALOGUE_BINDING_SHA256" to ""),
                        null,
                    ),
                createWorld = { created },
            )
        try {
            val context = SceneContext()
            module.install(context)
            module.start()
            assertNotNull(MinecraftServer.getCommandManager().getCommand("spawn"))
            val joining = AsyncPlayerConfigurationEvent(TestPlayer(), true)
            Thread.startVirtualThread { context.nodes.single().call(joining) }.join()
            assertSame(created.instance, joining.spawningInstance)
        } finally {
            module.stop()
            MinecraftServer.getInstanceManager().unregisterInstance(created.instance)
        }
    }

    private fun scene() =
        lobbySceneFixture(GroundsAssetCatalog.catalog, Vec3(10.0, 64.0, 8.0), Vec3(5.0, 64.0, 2.0))

    private fun writeScene(scene: SceneDocument = scene()) {
        Files.write(
            root.resolve("scene.json"),
            (SceneJson.encode(scene) as SceneEncodeResult.Success).bytes,
        )
    }

    private fun world() =
        LobbyMap(
            MinecraftServer.getInstanceManager().createInstanceContainer(),
            Pos.ZERO,
            LoadedLobbyMap(root, LobbyMapSource.Local(root)),
        )

    private class SceneContext : GroundsServerContext {
        override val serverType = ServerType.LOBBY
        override val environment = RuntimeEnvironment.TEST
        override val services = DefaultServiceRegistry()
        val nodes = mutableListOf<EventNode<Event>>()

        override fun eventNode(name: String) = EventNode.all(name).also { nodes += it }

        override fun onShutdown(action: () -> Unit) = Unit
    }

    @Test
    fun `install registers spawn command and stop unregisters it`() {
        val commandManager = MinecraftServer.getCommandManager()
        val module =
            LobbyModule(
                fatalStop = {},
                configuration = LobbyConfiguration.capture(emptyMap(), null),
            )
        assertNull(commandManager.getCommand("spawn"))

        try {
            module.install(TestContext)

            assertNotNull(commandManager.getCommand("spawn"))

            module.stop()

            assertNull(commandManager.getCommand("spawn"))
        } finally {
            module.stop()
        }
    }

    private object TestContext : GroundsServerContext {
        override val serverType: ServerType = ServerType.LOBBY
        override val environment: RuntimeEnvironment = RuntimeEnvironment.TEST
        override val services: ServiceRegistry
            get() = error("LobbyModule does not use services")

        override fun eventNode(name: String): EventNode<Event> = EventNode.all(name)

        override fun onShutdown(action: () -> Unit) = Unit
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun bootMinestom() {
            MinecraftServer.init()
        }
    }
}
