package gg.grounds.minestom.lobby.bootstrap

import gg.grounds.lobby.scene.LobbySceneCatalogs
import gg.grounds.minestom.lobby.development.LobbyDevelopmentSettings
import gg.grounds.minestom.lobby.scene.PreparedLobbyScene
import gg.grounds.minestom.lobby.scene.unitBounds
import gg.grounds.minestom.lobby.world.LobbyMapSource
import gg.grounds.scene.format.*
import gg.grounds.scene.minestom.SceneAssetRendererRegistry
import gg.grounds.scene.minestom.SceneRuntimeIdentity
import java.nio.file.Path
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class LobbyDialogueSceneSelectionTest {
    @Test
    fun `native station validation precedes published map validation`() {
        val selection =
            lobbyDialogueSceneSelection(
                LobbyDevelopmentSettings(true, true, true),
                LobbyMapSource.Local(Path.of("fallback")),
            )
        val failure =
            assertThrows(IllegalArgumentException::class.java) {
                selection.select(scene(withNativeStations = false))
            }
        assertEquals("Native solid prop stations missing", failure.message)
    }

    @Test
    fun `published map guard rejects before preview can look up its missing station`() {
        val selection =
            lobbyDialogueSceneSelection(
                LobbyDevelopmentSettings(true, true, false),
                LobbyMapSource.Local(Path.of("fallback")),
            )
        val failure =
            assertThrows(IllegalArgumentException::class.java) {
                selection.select(scene(withPreviewStation = false))
            }
        assertEquals(
            "NPC demo requires its verified published map; fallback is not safe",
            failure.message,
        )
    }

    @Test
    fun `selected published scene contains native collisions and the real Stage preview binding`() {
        val selection =
            lobbyDialogueSceneSelection(LobbyDevelopmentSettings(true, true, true), published())
        val original = scene()
        val selected = requireNotNull(selection.select(original))
        assertTrue(selection.transformed)
        val npcs = selected.scene.elements.filterIsInstance<Npc>().associateBy { it.id.value }
        assertEquals(NpcCollisionMode.SOLID, npcs.getValue("demo-fixed").collision.mode)
        assertEquals(NpcCollisionMode.SOLID, npcs.getValue("demo-hands").collision.mode)
        assertEquals(
            NpcCollisionMode.NONE,
            original.scene.elements
                .filterIsInstance<Npc>()
                .single { it.id.value == "demo-fixed" }
                .collision
                .mode,
        )
        val start =
            npcs
                .getValue("demo-bounce")
                .bindings
                .flatMap { it.actions }
                .filterIsInstance<ApplicationAction>()
                .single()
        assertEquals(LobbySceneCatalogs.START_DIALOGUE, start.key)
        assertEquals(
            StringArgument("stage:mechanic"),
            start.arguments[LobbySceneCatalogs.DIALOGUE_ID],
        )
        assertEquals(LobbySceneCatalogs.DIALOGUE.id, selected.actions.id)
    }

    @Test
    fun `demo map guard alone preserves the exact scene without marking it transformed`() {
        val selection =
            lobbyDialogueSceneSelection(LobbyDevelopmentSettings(true, false, false), published())
        val original = scene()
        assertFalse(selection.transformed)
        assertSame(original, selection.select(original))
    }

    private fun published() = LobbyMapSource.Published("lobby/mainlobby", 16, "a".repeat(64))

    private fun scene(
        withNativeStations: Boolean = true,
        withPreviewStation: Boolean = true,
    ): PreparedLobbyScene {
        val bodies =
            mapOf(
                "demo-fixed" to "grounds:npc/guildfolk/forge_master",
                "demo-hands" to "grounds:npc/craftmasters/dismantler",
            )
        val assets =
            AssetCatalog(
                CatalogId("test:development"),
                "1",
                CatalogVersionRange(CatalogId("test:pack"), "1", "1"),
                (bodies.values + "grounds:editor/guide").associate {
                    val key = AssetKey(it)
                    key to
                        AssetDefinition(key, AssetKind.NPC_BODY, emptySet(), unitBounds, emptyMap())
                },
            )
        val ids =
            listOf("demo-fixed", "demo-hands", "demo-solid", "demo-bounce") +
                (0..10).map { "demo-extra-$it" } +
                "sensor-demo-entry"
        val elements =
            ids.filter { withNativeStations || it !in bodies }
                .filter { withPreviewStation || it != "demo-bounce" }
                .map { id ->
                    Npc(
                        LocalId(id),
                        null,
                        Transform(Vec3(0.0, 0.0, 0.0), ZERO_ROTATION, Vec3(1.0, 1.0, 1.0)),
                        body = AssetKey(bodies[id] ?: "grounds:editor/guide"),
                        label = Component.text(id),
                        labelOffset = Vec3(0.0, 2.0, 0.0),
                        look = LookBehavior.Fixed,
                        initialAnimation = null,
                        interactionBounds = unitBounds,
                        proximity = null,
                        bindings = emptyList(),
                    )
                }
        val actions = LobbySceneCatalogs.CURRENT
        val scene =
            SceneDocument(
                1,
                SceneId("test:development"),
                SceneMetadata("Neutral development selection", null, emptySet()),
                SceneCatalogReferences(
                    CatalogReference(assets.id, assets.version),
                    CatalogReference(actions.id, actions.version),
                ),
                emptyList(),
                elements,
            )
        return PreparedLobbyScene(
            scene,
            assets,
            actions,
            SceneRuntimeIdentity(scene.id, "test:development", 16),
            SceneAssetRendererRegistry { _, _ -> null },
        )
    }
}
