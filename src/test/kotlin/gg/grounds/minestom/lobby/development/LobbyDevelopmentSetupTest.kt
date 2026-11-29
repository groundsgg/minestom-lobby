package gg.grounds.minestom.lobby.development

import gg.grounds.minestom.lobby.feature.spawn.SpawnCommand
import gg.grounds.minestom.lobby.scene.CapturingConnection
import gg.grounds.minestom.lobby.scene.ControlledRuntime
import gg.grounds.minestom.lobby.scene.GroundsNpcModelSource
import gg.grounds.minestom.lobby.scene.LobbyNpcContentSelection
import gg.grounds.minestom.lobby.scene.LobbySceneHost
import gg.grounds.minestom.lobby.scene.RendererFixture
import gg.grounds.minestom.lobby.scene.TestPlayer
import gg.grounds.minestom.lobby.scene.lobbySceneFixture
import gg.grounds.minestom.lobby.scene.with
import gg.grounds.resourcepacks.catalog.GroundsAssetCatalog
import gg.grounds.scene.format.*
import gg.grounds.scene.minestom.SceneRuntimeCreationResult
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.LockSupport
import kotlin.math.roundToInt
import net.kyori.adventure.resource.ResourcePackStatus
import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Entity
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.Player
import net.minestom.server.entity.PlayerHand
import net.minestom.server.event.Event
import net.minestom.server.event.EventDispatcher
import net.minestom.server.event.EventNode
import net.minestom.server.event.entity.EntityTeleportEvent
import net.minestom.server.event.instance.RemoveEntityFromInstanceEvent
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import net.minestom.server.event.player.PlayerEntityInteractEvent
import net.minestom.server.event.player.PlayerSwapItemEvent
import net.minestom.server.item.ItemStack
import net.minestom.server.network.packet.server.common.ResourcePackPushPacket
import net.minestom.server.network.player.GameProfile
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class LobbyDevelopmentSetupTest {
    @Test
    fun `disabled setup avoids invalid unused pack content and player services`() {
        val settings = LobbyDevelopmentSettings(false, false, false)
        val pack =
            LobbyDevelopmentSetup.configurePack(
                settings,
                { error("Disabled setup must not read the addon selection") },
                GroundsNpcModelSource.configured(LobbyNpcContentSelection("")),
            )
        assertNull(pack)
        RendererFixture().use { fixture ->
            LobbyDevelopmentSetup(settings, fixture.instance, null, pack).use { setup ->
                val restore =
                    setup.prepareAccess { error("Disabled setup must not query permissions") }
                val node = EventNode.all("disabled-development")
                setup.registerDemo(node)
                setup.registerPackOffer(node)
                setup.start(null)
                val player = fixture.player()
                restore(player)
                configure(node, player, fixture.instance)
                assertNull(MinecraftServer.getCommandManager().getCommand("npctest"))
                assertTrue(player.connection.packets.none { it is ResourcePackPushPacket })
                assertTrue(
                    fixture.instance.eventNode().children.none {
                        it.name.startsWith("native-solid-poc-")
                    }
                )
            }
        }
    }

    @Test
    fun `demo command and movement hooks install later and spawn uses the same access restore`() {
        RendererFixture().use { fixture ->
            val manager = MinecraftServer.getCommandManager()
            val player = fixture.player(Pos(-7.0, 173.0, 17.0))
            player.gameMode = GameMode.ADVENTURE
            var permitted = false
            val queries = mutableListOf<UUID>()
            LobbyDevelopmentSetup(settings(), fixture.instance, scene(), pack()).use { setup ->
                setup.start(null)
                val restore =
                    setup.prepareAccess {
                        queries += it.uuid
                        permitted
                    }
                val spawnDestination = Pos(-5.0, 174.0, 15.0)
                val modesAtSpawn = mutableListOf<GameMode>()
                val spawn = SpawnCommand(spawnDestination, restore)
                manager.register(spawn)
                val node = EventNode.all("staged-demo-access")
                node.addListener(EntityTeleportEvent::class.java) {
                    if (it.entity === player && it.newPosition == spawnDestination)
                        modesAtSpawn += player.gameMode
                }
                try {
                    assertNull(manager.getCommand("npctest"))
                    assertTrue(queries.isEmpty(), "Install must not query player permissions")
                    setup.registerDemo(node)
                    MinecraftServer.getGlobalEventHandler().addChild(node)
                    manager.execute(player, "npctest mode")
                    assertEquals(GameMode.ADVENTURE, player.gameMode)
                    permitted = true
                    manager.execute(player, "npctest mode")
                    assertEquals(listOf(player.uuid, player.uuid), queries)
                    assertEquals(GameMode.CREATIVE, player.gameMode)
                    manager.execute(player, "spawn")
                    assertEquals(listOf(GameMode.ADVENTURE), modesAtSpawn)
                    assertEquals(GameMode.ADVENTURE, player.gameMode)
                    player.teleport(Pos(-7.0, 173.0, 17.0)).join()
                    manager.execute(player, "npctest mode")
                    assertEquals(GameMode.CREATIVE, player.gameMode)
                    player.teleport(Pos(100.0, 173.0, 100.0)).join()
                    assertEquals(GameMode.ADVENTURE, player.gameMode)
                    setup.close()
                    assertNull(manager.getCommand("npctest"))
                    assertSame(spawn, manager.getCommand("spawn"), "Spawn stays module-owned")
                } finally {
                    MinecraftServer.getGlobalEventHandler().removeChild(node)
                    manager.unregister(spawn)
                }
            }
        }
    }

    @Test
    fun `registered offhand hook uses the selected hands station and closes with its access`() {
        RendererFixture().use { fixture ->
            val target = Entity(EntityType.INTERACTION)
            target.setInstance(fixture.instance, Pos(10.0, 173.0, 0.0)).join()
            val player = fixture.player(Pos(10.0, 173.0, -3.0, 0f, 0f))
            LobbyDevelopmentSetup(settings(), fixture.instance, scene(), pack()).use { setup ->
                setup.prepareAccess { true }
                val node = EventNode.all("setup-offhand")
                val seen = mutableListOf<PlayerEntityInteractEvent>()
                node.addListener(PlayerEntityInteractEvent::class.java) { seen += it }
                setup.registerDemo(node)
                MinecraftServer.getGlobalEventHandler().addChild(node)
                try {
                    fun swap() {
                        EventDispatcher.call(
                            PlayerSwapItemEvent(player, ItemStack.AIR, ItemStack.AIR).also {
                                it.isCancelled = true
                            }
                        )
                    }
                    swap()
                    assertSame(target, seen.single().target)
                    assertEquals(PlayerHand.OFF, seen.single().hand)
                    setup.close()
                    swap()
                    assertEquals(1, seen.size)
                } finally {
                    MinecraftServer.getGlobalEventHandler().removeChild(node)
                }
            }
        }
    }

    @Test
    fun `pack hook sees prior world admission and requires the same instance and online player`() {
        RendererFixture().use { fixture ->
            RendererFixture().use { other ->
                val pack = pack()
                LobbyDevelopmentSetup(settings(), fixture.instance, scene(), pack).use { setup ->
                    setup.prepareAccess { true }
                    val node = EventNode.all("staged-demo-pack")
                    val player = fixture.player()
                    node.addListener(AsyncPlayerConfigurationEvent::class.java) {
                        it.spawningInstance = fixture.instance
                    }
                    configure(node, player, null)
                    assertTrue(player.connection.packets.none { it is ResourcePackPushPacket })
                    setup.registerPackOffer(node)
                    configure(node, player, null)
                    val offered =
                        player.connection.packets
                            .filterIsInstance<ResourcePackPushPacket>()
                            .single()
                    assertEquals(pack.id, offered.id())
                    val future = player.resourcePackFuture!!
                    assertFalse(future.isDone)
                    player.onResourcePackStatus(pack.id, ResourcePackStatus.SUCCESSFULLY_LOADED)
                    assertTrue(future.isDone)
                    player.connection.packets.clear()
                    val guard = EventNode.all("demo-pack-world-guard")
                    setup.registerPackOffer(guard)
                    configure(guard, player, other.instance)
                    assertTrue(player.connection.packets.none { it is ResourcePackPushPacket })
                    player.connection.disconnect()
                    assertFalse(player.isOnline)
                    configure(guard, player, fixture.instance)
                    assertTrue(player.connection.packets.none { it is ResourcePackPushPacket })
                }
            }
        }
    }

    @Test
    fun `native probes wait for the supplied scene host and close before command and access`() {
        RendererFixture().use { fixture ->
            val manager = MinecraftServer.getCommandManager()
            val player = fixture.player(Pos(-7.0, 173.0, 17.0))
            player.gameMode = GameMode.ADVENTURE
            val creation = CompletableFuture<SceneRuntimeCreationResult>()
            val runtime = ControlledRuntime().apply { closed.complete(null) }
            val host = LobbySceneHost({ creation }) { fail("Unexpected fatal stop") }
            fixture.instance.loadChunk(0, 0).join()
            LobbyDevelopmentSetup(settings(native = true), fixture.instance, scene(), pack()).use {
                setup ->
                setup.prepareAccess { true }
                setup.registerDemo(EventNode.all("native-demo-access"))
                manager.execute(player, "npctest mode")
                host.start()
                setup.start(host)
                repeat(5) { fixture.instance.tick(it * 50L) }
                assertTrue(fixture.instance.entities.none { it.entityType == EntityType.SHULKER })
                creation.complete(SceneRuntimeCreationResult.Success(runtime))
                awaitNative(fixture)
                val bodies =
                    fixture.instance.entities.filter { it.entityType == EntityType.SHULKER }
                assertEquals(12, bodies.size)
                assertEquals(setOf(0, 5, 10), bodies.map { it.position.x().roundToInt() }.toSet())
                assertEquals(
                    3,
                    fixture.instance.eventNode().children.count {
                        it.name.startsWith("native-solid-poc-")
                    },
                )
                val removedWhileAccessLive = mutableListOf<Boolean>()
                val removedStations = mutableListOf<Int>()
                fixture.instance.eventNode().addListener(
                    RemoveEntityFromInstanceEvent::class.java
                ) {
                    if (it.entity.entityType == EntityType.SHULKER) {
                        removedStations += it.entity.position.x().roundToInt()
                        removedWhileAccessLive +=
                            manager.getCommand("npctest") != null &&
                                player.gameMode == GameMode.CREATIVE
                    }
                }
                setup.close()
                assertEquals(bodies.size, removedWhileAccessLive.size)
                assertEquals(listOf(0, 5, 10), removedStations.distinct())
                assertTrue(removedWhileAccessLive.all { it })
                assertTrue(bodies.all { it.isRemoved })
                assertNull(manager.getCommand("npctest"))
                assertEquals(GameMode.ADVENTURE, player.gameMode)
                assertTrue(
                    fixture.instance.eventNode().children.none {
                        it.name.startsWith("native-solid-poc-")
                    }
                )
            }
            host.closeAsync().toCompletableFuture().join()
        }
    }

    @Test
    fun `late scene readiness after setup close never recreates native colliders`() {
        RendererFixture().use { fixture ->
            val creation = CompletableFuture<SceneRuntimeCreationResult>()
            val runtime = ControlledRuntime().apply { closed.complete(null) }
            val host = LobbySceneHost({ creation }) { fail("Unexpected fatal stop") }
            fixture.instance.loadChunk(0, 0).join()
            LobbyDevelopmentSetup(settings(native = true), fixture.instance, scene(), pack()).use {
                setup ->
                host.start()
                setup.start(host)
                setup.close()
                creation.complete(SceneRuntimeCreationResult.Success(runtime))
                repeat(10) { fixture.instance.tick(it * 50L) }
                assertTrue(fixture.instance.entities.isEmpty())
                assertTrue(
                    fixture.instance.eventNode().children.none {
                        it.name.startsWith("native-solid-poc-")
                    }
                )
            }
            host.closeAsync().toCompletableFuture().join()
        }
    }

    @Test
    fun `failed access cleanup retains its owner for the next stop attempt`() {
        RendererFixture().use { fixture ->
            val failRestore = AtomicBoolean(false)
            val players =
                List(2) {
                    object :
                            Player(
                                CapturingConnection(),
                                GameProfile(UUID.randomUUID(), "restore"),
                            ) {
                            override fun setGameMode(mode: GameMode): Boolean {
                                if (
                                    mode == GameMode.ADVENTURE &&
                                        failRestore.compareAndSet(true, false)
                                )
                                    throw IllegalStateException("controlled restore failure")
                                return super.setGameMode(mode)
                            }
                        }
                        .also {
                            it.setInstance(fixture.instance, Pos(-7.0, 173.0, 17.0)).join()
                            it.gameMode = GameMode.ADVENTURE
                        }
                }
            LobbyDevelopmentSetup(settings(), fixture.instance, scene(), pack()).use { setup ->
                setup.prepareAccess { true }
                setup.registerDemo(EventNode.all("retry-demo-access"))
                players.forEach { MinecraftServer.getCommandManager().execute(it, "npctest mode") }
                assertTrue(players.all { it.gameMode == GameMode.CREATIVE })
                failRestore.set(true)
                val failure = assertThrows(IllegalStateException::class.java) { setup.close() }
                assertEquals("controlled restore failure", failure.message)
                assertNull(MinecraftServer.getCommandManager().getCommand("npctest"))
                assertTrue(players.all { it.gameMode == GameMode.CREATIVE })
                setup.close()
                // Existing access semantics remove the failing player's entry before assignment.
                // The other player's pending entry must still be restored by the retained owner.
                assertEquals(1, players.count { it.gameMode == GameMode.ADVENTURE })
            }
        }
    }

    private fun settings(native: Boolean = false) = LobbyDevelopmentSettings(true, false, native)

    private fun pack() = NpcDemoPack("https://example.invalid/neutral.zip", "a".repeat(40))

    private fun scene(): SceneDocument {
        val base =
            lobbySceneFixture(
                GroundsAssetCatalog.catalog,
                Vec3(0.0, 173.0, 0.0),
                Vec3(0.0, 0.0, 0.0),
            )
        val stations =
            listOf("demo-solid", "demo-fixed", "demo-hands", "unselected").mapIndexed { index, id ->
                Npc(
                    id = LocalId(id),
                    group = null,
                    transform =
                        Transform(
                            Vec3(index * 5.0, 173.0, 0.0),
                            EulerRotation(0.0, 0.0, 0.0),
                            Vec3(1.0, 1.0, 1.0),
                        ),
                    body = AssetKey("test:neutral"),
                    label = null,
                    labelOffset = Vec3(0.0, 2.0, 0.0),
                    look = LookBehavior.Fixed,
                    initialAnimation = null,
                    interactionBounds = LocalBounds(Vec3(0.0, 1.0, 0.0), Vec3(0.5, 2.0, 0.5)),
                    proximity = null,
                    bindings = emptyList(),
                    collision = NpcCollision(NpcCollisionMode.SOLID),
                )
            }
        return base.with(elements = stations)
    }

    private fun configure(
        node: EventNode<Event>,
        player: TestPlayer,
        instance: net.minestom.server.instance.Instance?,
    ) {
        val event = AsyncPlayerConfigurationEvent(player, true)
        if (instance != null) event.spawningInstance = instance
        Thread.startVirtualThread { node.call(event) }.join()
    }

    private fun awaitNative(fixture: RendererFixture) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        var tick = 0L
        while (System.nanoTime() < deadline) {
            fixture.instance.tick(tick++ * 50L)
            val bodies = fixture.instance.entities.filter { it.entityType == EntityType.SHULKER }
            if (bodies.size == 12 && bodies.all { it.vehicle != null }) return
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(1))
        }
        fail<Unit>("Native setup did not attach its colliders")
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun bootMinestom() {
            MinecraftServer.init()
        }
    }
}
