package gg.grounds.minestom.lobby.feature.dialogue

import gg.grounds.lobby.scene.LobbySceneCatalogs
import gg.grounds.minestom.lobby.development.withStageDialoguePreview
import gg.grounds.minestom.lobby.scene.PreparedLobbyScene
import gg.grounds.minestom.lobby.scene.RendererFixture
import gg.grounds.minestom.lobby.scene.lobbySceneFixture
import gg.grounds.minestom.lobby.scene.with
import gg.grounds.minestom.lobby.world.LoadedLobbyMap
import gg.grounds.minestom.lobby.world.LobbyMapSource
import gg.grounds.modules.core.DefaultServiceRegistry
import gg.grounds.resourcepacks.catalog.GroundsAssetCatalog
import gg.grounds.scene.format.*
import gg.grounds.scene.minestom.SceneActionContext
import gg.grounds.scene.minestom.SceneActionResult
import gg.grounds.scene.minestom.SceneRuntimeIdentity
import gg.grounds.scene.minestom.SceneViewerVisualState
import java.nio.file.Files
import java.nio.file.Path
import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class LobbyDialoguePreparationTest {
    @TempDir lateinit var root: Path

    @Test
    fun `absent scene completes the supplied admission without creating an owner`() {
        RendererFixture().use { fixture ->
            val admission = LobbyDialogueAdmission(false)
            var captured: LobbySceneComposition? = null
            val prepared =
                LobbyDialoguePreparation.prepare(
                    loaded(),
                    fixture.instance,
                    { error("A scene-free world must not request scene services") },
                    LobbyDialogueDistributionSelection(null, null),
                    admission,
                    loadScene = { null },
                    onComposition = { captured = it },
                )

            assertNull(prepared.request)
            assertNull(prepared.dialogues)
            assertNull(captured)
            assertSame(LobbyDialogueRuntimeVerification.Unconfigured, prepared.decision)
            assertTrue(admission.allowed)
            assertThrows(IllegalStateException::class.java) {
                admission.complete(LobbyDialogueRuntimeVerification.Unconfigured)
            }
        }
    }

    @Test
    fun `partial authored inputs fail before evaluating the configured scene loader`() {
        Files.createDirectories(root.resolve("texts"))
        Files.writeString(root.resolve("texts/en.json"), "{}")
        RendererFixture().use { fixture ->
            var loads = 0
            assertThrows(IllegalArgumentException::class.java) {
                LobbyDialoguePreparation.prepare(
                    loaded(),
                    fixture.instance,
                    { error("Partial authored inputs must not request scene services") },
                    LobbyDialogueDistributionSelection(null, null),
                    LobbyDialogueAdmission(false),
                    loadScene = {
                        loads++
                        error("Configured content must not load for a partial Story")
                    },
                )
            }
            assertEquals(0, loads)
        }
    }

    @Test
    fun `selected preview produces the exact handed off owner request and instance`() {
        RendererFixture().use { fixture ->
            val selected = previewScene(fixture)
            val admission = LobbyDialogueAdmission(false)
            var captured: LobbySceneComposition? = null
            try {
                val prepared =
                    LobbyDialoguePreparation.prepare(
                        loaded(),
                        fixture.instance,
                        { DefaultServiceRegistry() },
                        LobbyDialogueDistributionSelection(null, null),
                        admission,
                        loadScene = { selected },
                        sceneSelection =
                            LobbyDialogueSceneSelection(transformed = true) {
                                it?.withStageDialoguePreview()?.prepared
                            },
                        onComposition = { captured = it },
                    )

                val composition = requireNotNull(captured)
                assertSame(composition.request, prepared.request)
                assertSame(composition.dialogues, prepared.dialogues)
                assertSame(fixture.instance, prepared.request!!.instance)
                assertEquals(setOf("stage:mechanic"), composition.registrations.keys)
                assertNotNull(
                    prepared.request!!.actionRegistry.handlerFor(LobbySceneCatalogs.START_DIALOGUE)
                )
                assertTrue(admission.allowed)
                assertThrows(IllegalStateException::class.java) {
                    admission.complete(LobbyDialogueRuntimeVerification.Unconfigured)
                }
            } finally {
                captured?.dialogues?.closeAsync()?.toCompletableFuture()?.join()
            }
        }
    }

    @Test
    fun `configured denial closes the exact handed off owner admission without removing handlers`() {
        RendererFixture().use { fixture ->
            val admission = LobbyDialogueAdmission(true)
            var captured: LobbySceneComposition? = null
            try {
                val prepared =
                    LobbyDialoguePreparation.prepare(
                        loaded(),
                        fixture.instance,
                        { DefaultServiceRegistry() },
                        LobbyDialogueDistributionSelection("", null),
                        admission,
                        loadScene = { previewScene(fixture).withStageDialoguePreview().prepared },
                        onComposition = { captured = it },
                    )

                assertEquals(
                    LobbyDialogueRuntimeVerification.Denied("configuration_invalid"),
                    prepared.decision,
                )
                val owner = requireNotNull(prepared.dialogues)
                assertSame(captured!!.dialogues, owner)
                assertFalse(admission.allowed)
                val player = fixture.player(Pos.ZERO)
                val context =
                    SceneActionContext(
                        prepared.request!!.identity,
                        player,
                        LocalId("demo-bounce"),
                        SceneTrigger.RIGHT_CLICK,
                        SceneHand.MAIN,
                        0,
                        emptyMap(),
                        SceneViewerVisualState(),
                    )
                val result =
                    owner.start(context, "stage:mechanic", "guide").toCompletableFuture().join()
                assertInstanceOf(SceneActionResult.Rejected::class.java, result)
                assertTrue(result.toString().contains("admission"), result.toString())
                assertNull(owner.presentation(player))
                assertNotNull(
                    prepared.request!!.actionRegistry.handlerFor(LobbySceneCatalogs.START_DIALOGUE)
                )
            } finally {
                captured?.dialogues?.closeAsync()?.toCompletableFuture()?.join()
            }
        }
    }

    @Test
    fun `composition is available to caller cleanup when later admission completion fails`() {
        RendererFixture().use { fixture ->
            val admission = LobbyDialogueAdmission(false)
            admission.complete(LobbyDialogueRuntimeVerification.Denied("fixture_closed"))
            var captured: LobbySceneComposition? = null
            val global = MinecraftServer.getGlobalEventHandler()
            val before = global.children.toSet()
            try {
                assertThrows(IllegalStateException::class.java) {
                    LobbyDialoguePreparation.prepare(
                        loaded(),
                        fixture.instance,
                        { DefaultServiceRegistry() },
                        LobbyDialogueDistributionSelection(null, null),
                        admission,
                        loadScene = { previewScene(fixture).withStageDialoguePreview().prepared },
                        onComposition = { captured = it },
                    )
                }
                val owner = requireNotNull(captured?.dialogues)
                assertTrue((global.children.toSet() - before).isNotEmpty())
                owner.closeAsync().toCompletableFuture().join()
                assertEquals(before, global.children.toSet())
            } finally {
                captured?.dialogues?.closeAsync()?.toCompletableFuture()?.join()
            }
        }
    }

    @Test
    fun `scene selection failure publishes no composition or listener`() {
        RendererFixture().use { fixture ->
            var captured: LobbySceneComposition? = null
            val global = MinecraftServer.getGlobalEventHandler()
            val before = global.children.toSet()
            val rejected = IllegalArgumentException("Selected map is not the demo map")
            val actual =
                assertThrows(IllegalArgumentException::class.java) {
                    LobbyDialoguePreparation.prepare(
                        loaded(),
                        fixture.instance,
                        { DefaultServiceRegistry() },
                        LobbyDialogueDistributionSelection(null, null),
                        LobbyDialogueAdmission(false),
                        loadScene = { previewScene(fixture) },
                        sceneSelection = LobbyDialogueSceneSelection(false) { throw rejected },
                        onComposition = { captured = it },
                    )
                }
            assertSame(rejected, actual)
            assertNull(captured)
            assertEquals(before, global.children.toSet())
        }
    }

    private fun loaded() = LoadedLobbyMap(root, LobbyMapSource.Local(root))

    private fun previewScene(fixture: RendererFixture): PreparedLobbyScene {
        val assets = GroundsAssetCatalog.catalog
        val base = lobbySceneFixture(assets, Vec3(0.0, 0.0, 0.0), Vec3(1.0, 0.0, 0.0))
        val original = base.elements.filterIsInstance<Npc>().single()
        val station =
            Npc(
                LocalId("demo-bounce"),
                original.group,
                original.transform,
                original.visible,
                original.activation,
                original.body,
                original.label,
                original.labelOffset,
                original.look,
                original.initialAnimation,
                original.interactionBounds,
                original.proximity,
                emptyList(),
            )
        val scene = base.with(elements = listOf(station))
        return PreparedLobbyScene(
            scene,
            assets,
            LobbySceneCatalogs.CURRENT,
            SceneRuntimeIdentity(scene.id, "test:preparation", 1),
            fixture.registry,
        )
    }

    companion object {
        @JvmStatic
        @BeforeAll
        fun initialize() {
            System.setProperty("minestom.shutdown-on-signal", "false")
            MinecraftServer.init()
        }
    }
}
