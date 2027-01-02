package gg.grounds.minestom.lobby.world

import java.nio.file.Path
import net.minestom.server.coordinate.Pos
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class WardrobeZoneTest {
    @Test
    fun `the camera starts at eye height and settles in half a second without spinning`() {
        val eye = Pos(-3.5, 143.62, 123.0, 359f, -2f)
        val end = Pos(-4.2, 143.6, 126.0)
        val path = (0..10).map { FittingCamera.pose(eye, end, it) }
        assertEquals(0.0, path.first().distanceSquared(eye), 0.00001)
        assertEquals(end, path.last())
        assertTrue(path.all { kotlin.math.abs(it.yaw()) <= 1f })
        assertTrue(path.zipWithNext().all { (a, b) -> a.z() < b.z() })
    }

    @Test
    fun `walking forward from spawn enters and leaves the fitting area`() {
        val world = Path.of("fixtures/neutral-lobby")
        val zone = requireNotNull(WardrobeZone.read(world))
        assertEquals(Pos(8.5, 65.0, 14.45, 180f, 0f), zone.stage)
        val spawn = LobbySpawn.resolve(world)
        assertFalse(spawn in zone)
        assertTrue(spawn.add(0.0, 0.0, 3.0) in zone)
        assertFalse(spawn.add(0.0, 0.0, 6.0) in zone)
        assertFalse(spawn.add(0.0, 3.0, 3.0) in zone)
    }

    @Test
    fun `corners can be marked in either order including negative blocks`(@TempDir root: Path) {
        assertNull(WardrobeZone.read(root))
        val zone = WardrobeZone(Pos(2.0, 60.0, 1.0), Pos(-2.0, 62.0, -4.0))
        assertNull(zone.stage)
        assertTrue(Pos(-2.0, 60.0, -4.0) in zone)
        assertFalse(Pos(-2.01, 60.0, -4.0) in zone)
    }
}
