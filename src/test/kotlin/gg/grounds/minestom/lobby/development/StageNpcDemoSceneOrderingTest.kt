package gg.grounds.minestom.lobby.development

import gg.grounds.lobby.scene.LobbySceneCatalogs
import gg.grounds.scene.format.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Runs with neutral and private catalogues; no licensed models or enabled demo are needed. */
class StageNpcDemoSceneOrderingTest {
    @Test
    fun `rejected queue migration never evaluates the configured model source`() {
        val assets =
            AssetCatalog(
                CatalogId("test:assets"),
                "1",
                CatalogVersionRange(CatalogId("test:pack"), "1", "1"),
                emptyMap(),
            )
        val input =
            SceneDocument(
                1,
                SceneId("test:foreign"),
                SceneMetadata("foreign", null, emptySet()),
                SceneCatalogReferences(
                    CatalogReference(CatalogId("foreign:assets"), "1"),
                    CatalogReference(
                        LobbySceneCatalogs.CURRENT.id,
                        LobbySceneCatalogs.CURRENT.version,
                    ),
                ),
                emptyList(),
                emptyList(),
            )
        var loads = 0
        val failure =
            assertThrows(IllegalArgumentException::class.java) {
                stageNpcDemoScene(input, assets) {
                    loads++
                    error("Configured content must not be read for a rejected scene")
                }
            }
        assertEquals("Cannot migrate a different asset namespace", failure.message)
        assertEquals(0, loads)
    }
}
