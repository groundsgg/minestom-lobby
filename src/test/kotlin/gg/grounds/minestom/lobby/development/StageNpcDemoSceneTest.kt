package gg.grounds.minestom.lobby.development

import gg.grounds.minestom.lobby.scene.LobbySceneLoader
import gg.grounds.minestom.lobby.scene.lobbySceneFixture
import gg.grounds.minestom.lobby.world.LoadedLobbyMap
import gg.grounds.minestom.lobby.world.LobbyMapSource
import gg.grounds.resourcepacks.catalog.GroundsAssetCatalog
import gg.grounds.scene.format.*
import java.nio.file.Files
import java.nio.file.Path
import net.minestom.server.MinecraftServer
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class StageNpcDemoSceneTest {
    @TempDir lateinit var directory: Path

    @BeforeEach
    fun requireLicensedCatalog() {
        assumeTrue(
            AssetKey("grounds:npc/townfolk/builder") in GroundsAssetCatalog.catalog.assets,
            "Licensed model variant not selected",
        )
        MinecraftServer.init()
    }

    @Test
    fun `native Stage policy upgrades old authored stations and preserves all other elements`() {
        val assets = GroundsAssetCatalog.catalog
        val authored =
            stageNpcDemoScene(
                lobbySceneFixture(assets, Vec3(100.0, 140.0, 100.0), Vec3(102.0, 140.0, 100.0)),
                assets,
            )
        val targets = setOf("demo-fixed", "demo-hands")
        val legacy =
            SceneDocument(
                authored.schemaVersion,
                authored.id,
                authored.metadata,
                authored.catalogs,
                authored.groups,
                authored.elements.map { element ->
                    if (element is Npc && element.id.value in targets)
                        Npc(
                            element.id,
                            element.group,
                            element.transform,
                            element.visible,
                            element.activation,
                            element.body,
                            element.label,
                            element.labelOffset,
                            element.look,
                            element.initialAnimation,
                            element.interactionBounds,
                            element.proximity,
                            element.bindings,
                            NpcCollision(),
                        )
                    else element
                },
            )
        val effective = nativeSolidDemoScene(legacy)
        for (id in targets) assertEquals(
            NpcCollisionMode.SOLID,
            effective.elements.filterIsInstance<Npc>().single { it.id.value == id }.collision.mode,
        )
        assertEquals(
            legacy.elements.filterNot { it.id.value in targets },
            effective.elements.filterNot { it.id.value in targets },
        )
        assertEquals(effective, nativeSolidDemoScene(effective))
    }

    @Test
    fun `complete demo preserves foreign elements covers every NPC feature and resolves in the real host`() {
        val assets = GroundsAssetCatalog.catalog
        val before = lobbySceneFixture(assets, Vec3(100.0, 140.0, 100.0), Vec3(102.0, 140.0, 100.0))
        val scene = stageNpcDemoScene(before, assets)
        assertEquals(scene, stageNpcDemoScene(scene, assets))
        assertTrue(scene.elements.containsAll(before.elements))
        val demos =
            scene.elements.filterIsInstance<Npc>().filter { it.id.value.startsWith("demo-") }
        assertEquals(15, demos.size)
        for (id in listOf("demo-fixed", "demo-hands")) {
            assertEquals(NpcCollisionMode.SOLID, demos.single { it.id.value == id }.collision.mode)
        }
        assertEquals(
            NpcCollisionMode.NONE,
            demos.single { it.id.value == "demo-none" }.collision.mode,
        )
        assertEquals(15, demos.map { it.body }.toSet().size)
        assertTrue(demos.all { it.transform.position.y == 173.0 })
        assertEquals(
            6,
            scene.elements.filterIsInstance<Npc>().count { it.id.value.startsWith("queue-") },
        )
        assertEquals(
            SceneTrigger.entries.toSet(),
            demos.flatMap { it.bindings }.map { it.trigger }.toSet(),
        )
        val conditions = demos.flatMap { it.bindings }.flatMap { it.conditions }
        assertTrue(conditions.any { it is SneakingCondition })
        assertTrue(
            conditions.any { it is PermissionCondition && it.permission == "grounds.scene.edit" }
        )
        assertEquals(
            setOf(SceneHand.MAIN, SceneHand.OFF),
            conditions.filterIsInstance<HandCondition>().map { it.hand }.toSet(),
        )
        assertEquals(
            setOf(SceneGameMode.ADVENTURE, SceneGameMode.CREATIVE),
            conditions.filterIsInstance<GameModeCondition>().map { it.gameMode }.toSet(),
        )
        assertTrue(demos.any { it.look == LookBehavior.Fixed })
        assertTrue(demos.any { (it.look as? LookBehavior.TrackNearest)?.yawOnly == true })
        assertTrue(demos.any { (it.look as? LookBehavior.TrackNearest)?.yawOnly == false })
        assertEquals(NpcCollisionMode.entries.toSet(), demos.map { it.collision.mode }.toSet())
        val actions = demos.flatMap { it.bindings }.flatMap { it.actions }
        assertTrue(actions.any { it is StartAnimationAction })
        assertTrue(actions.any { it is StopAnimationAction })
        assertTrue(actions.any { it is SetViewerScaleAction && it.transitionMillis > 0 })
        assertTrue(actions.any { it is SetViewerHighlightAction })
        assertTrue(actions.any { it is PlaySoundAction })
        assertTrue(actions.any { it is EmitParticleAction })
        assertTrue(actions.any { it is SendMessageAction })
        assertTrue(actions.any { it is SendActionBarAction })
        assertTrue(actions.any { it is ShowTitleAction })
        assertTrue(demos.flatMap { it.bindings }.any { it.cooldownMillis > 0 })
        assertTrue(demos.flatMap { it.bindings }.any { it.debounceMillis > 0 })
        assertTrue(
            demos.flatMap { it.bindings }.any { it.debounceMillis > 0 && it.cooldownMillis == 0L },
            "Debounce must be independently demonstrable",
        )
        val encoded = SceneJson.encode(scene) as SceneEncodeResult.Success
        Files.write(directory.resolve("scene.json"), encoded.bytes)
        assertNotNull(
            LobbySceneLoader().load(LoadedLobbyMap(directory, LobbyMapSource.Local(directory)))
        )
    }
}
