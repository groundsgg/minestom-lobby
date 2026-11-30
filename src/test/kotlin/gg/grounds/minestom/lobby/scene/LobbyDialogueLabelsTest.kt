package gg.grounds.minestom.lobby.scene

import gg.grounds.lobby.scene.LobbySceneCatalogs
import gg.grounds.scene.format.*
import gg.grounds.scene.minestom.*
import java.util.concurrent.TimeUnit
import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.Player
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class LobbyDialogueLabelsTest {
    @Test
    fun `selected labels use live element queries and preserve transformed anchor through capture`() {
        MinecraftServer.init()
        RendererFixture().use { fixture ->
            val assets = gg.grounds.resourcepacks.catalog.GroundsAssetCatalog.catalog
            val original = lobbySceneFixture(assets, Vec3(0.0, 0.0, 0.0), Vec3(1.0, 0.0, 0.0))
            val source = original.elements.filterIsInstance<Npc>().single()
            val npc =
                Npc(
                    id = source.id,
                    group = source.group,
                    transform =
                        Transform(
                            Vec3(2.0, 3.0, 4.0),
                            EulerRotation(90.0, 90.0, 90.0),
                            Vec3(2.0, 3.0, 4.0),
                        ),
                    body = source.body,
                    label = source.label,
                    labelOffset = Vec3(1.0, 2.0, 3.0),
                    look = source.look,
                    initialAnimation = source.initialAnimation,
                    interactionBounds = source.interactionBounds,
                    proximity = source.proximity,
                    bindings = source.bindings,
                )
            val other =
                Npc(
                    id = LocalId("other"),
                    group = source.group,
                    transform = source.transform,
                    body = source.body,
                    label = source.label,
                    labelOffset = source.labelOffset,
                    look = source.look,
                    initialAnimation = source.initialAnimation,
                    interactionBounds = source.interactionBounds,
                    proximity = source.proximity,
                    bindings = emptyList(),
                )
            val scene = original.with(elements = listOf(npc, other))
            val selected =
                PreparedLobbyScene(
                    scene,
                    assets,
                    LobbySceneCatalogs.CURRENT,
                    SceneRuntimeIdentity(scene.id, "test:labels", 1),
                    fixture.registry,
                )
            val first = fixture.player(Pos(2.0, 3.0, 4.0))
            val second = fixture.player(Pos(3.0, 3.0, 4.0))
            var hidden: Set<Player> = setOf(first)
            val queried = mutableListOf<LocalId>()
            var captured = 0
            var delivered = 0
            val labeled =
                selected.withDialogueLabels(
                    mapOf(npc.id to checkNotNull(npc.dialogueLabel(Pos(2.0, 3.0, 4.0, -90f, 0f)))),
                    { element ->
                        queried += element
                        hidden
                    },
                    { delegate ->
                        captured++
                        SceneAssetRendererRegistry { asset, kind ->
                            delegate.rendererFor(asset, kind)?.also { delivered++ }
                        }
                    },
                )
            assertEquals(1, captured)
            assertNull(labeled.scene.elements.filterIsInstance<Npc>().first().label)
            assertSame(other, labeled.scene.elements.last())
            val context =
                SceneAssetRenderContext(
                    fixture.instance,
                    npc.id,
                    null,
                    npc.body,
                    SceneRenderTransform(npc.transform, null),
                )
            val handle =
                labeled.renderers
                    .rendererFor(npc.body, AssetKind.NPC_BODY)!!
                    .createForTest(context)
                    .toCompletableFuture()
                    .join()
            assertEquals(1, delivered)
            val label =
                fixture.instance.entities.single { it.entityType == EntityType.TEXT_DISPLAY }
            // Scale (2,6,12), roll -> (-6,2,12), pitch -> (-6,-12,2), yaw -> (2,-12,6).
            assertEquals(4.0, label.position.x(), 1e-6)
            assertEquals(-9.0, label.position.y(), 1e-6)
            assertEquals(10.0, label.position.z(), 1e-6)
            assertEquals(-90f, label.position.yaw())
            fun tickUntil(check: () -> Boolean) {
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
                while (!check() && System.nanoTime() < deadline) fixture.instance.tick(0)
                assertTrue(check())
            }
            tickUntil { first !in label.viewers && second in label.viewers }
            hidden = setOf(second)
            label.update(0)
            tickUntil { first in label.viewers && second !in label.viewers }
            assertTrue(queried.isNotEmpty())
            assertTrue(queried.all { it == npc.id })
            handle.close()
        }
    }
}
