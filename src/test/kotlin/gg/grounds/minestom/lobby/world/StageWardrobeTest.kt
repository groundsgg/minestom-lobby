package gg.grounds.minestom.lobby.world

import gg.grounds.minestom.lobby.development.StageWardrobe
import java.nio.file.Path
import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import net.minestom.server.instance.block.Block
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class StageWardrobeTest {
    @Test
    fun `only the opted in Stage map gets the temporary booth and authored points always win`(
        @TempDir root: Path
    ) {
        MinecraftServer.init()
        val manager = MinecraftServer.getInstanceManager()
        val world = manager.createInstanceContainer()
        try {
            val source =
                LobbyMapSource.Published(
                    "lobby/mainlobby",
                    23,
                    "043246eacdf7b2c0f4cb1fae7429f6156e6107ed552c2330e4f14d257a1dfff7",
                )
            val loaded = LoadedLobbyMap(root, source, environment = "stage")
            val map = LobbyMap(world, Pos.ZERO, loaded)
            assertNull(StageWardrobe.prepare(map, false))
            assertNull(
                StageWardrobe.prepare(map.copy(loaded = loaded.copy(environment = "prod")), true)
            )
            assertNull(
                StageWardrobe.prepare(
                    map.copy(loaded = loaded.copy(source = source.copy(version = 24))),
                    true,
                )
            )
            assertNull(
                StageWardrobe.prepare(
                    map.copy(loaded = loaded.copy(source = source.copy(sha256 = "0".repeat(64)))),
                    true,
                )
            )
            val fixture = loaded.copy(root = Path.of("fixtures/neutral-lobby"))
            assertEquals(8.5, StageWardrobe.prepare(map.copy(loaded = fixture), true)?.stage?.x())
            assertTrue(world.chunks.isEmpty())
            val zone = requireNotNull(StageWardrobe.prepare(map, true))
            assertTrue(Pos(-3.5, 142.0, 124.5) in zone)
            assertEquals(Pos(-4.25, 143.62, 126.25), zone.camera)
            assertEquals(Block.DARK_OAK_SLAB, world.getBlock(-4, 142, 129))
            assertEquals(Block.OCHRE_FROGLIGHT, world.getBlock(-4, 146, 129))
            assertEquals(Block.AIR, world.getBlock(-4, 143, 124))
            assertEquals(Block.CYAN_WOOL, world.getBlock(-7, 144, 123))
        } finally {
            manager.unregisterInstance(world)
        }
    }
}
