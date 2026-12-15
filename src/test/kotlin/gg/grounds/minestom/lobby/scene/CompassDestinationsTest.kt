package gg.grounds.minestom.lobby.scene

import gg.grounds.resourcepacks.catalog.GroundsAssetCatalog
import gg.grounds.scene.format.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class CompassDestinationsTest {
    @Test
    fun destinationsComeFromSceneActions() {
        val assets = GroundsAssetCatalog.catalog
        val scene = lobbySceneFixture(assets, Vec3(20.0, 140.0, 20.0), Vec3(22.0, 140.0, 20.0))
        val migrated = migrateQueueNpcScene(scene, assets, guideKey)
        val targets = compassDestinations(migrated.elements.filterIsInstance<Npc>())
        assertEquals(setOf("duel", "bedwars", "getdown", "keystone", "survivalgames"), targets.keys)
        assertEquals(2, targets.getValue("bedwars").size)
        assertTrue(compassDestinations(emptyList()).isEmpty())
    }
}
