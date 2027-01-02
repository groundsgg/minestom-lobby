package gg.grounds.minestom.lobby.development

import gg.grounds.minestom.lobby.world.LobbyMap
import gg.grounds.minestom.lobby.world.WardrobeZone
import gg.grounds.minestom.lobby.world.isMainLobbyV23
import net.minestom.server.coordinate.Pos
import net.minestom.server.instance.block.Block
import org.slf4j.LoggerFactory

/** Only the in-memory Stage instance changes. Later map revisions supply their own points. */
internal object StageWardrobe {
    private val logger = LoggerFactory.getLogger(StageWardrobe::class.java)
    private val palette =
        mapOf(
            'B' to Block.BROWN_TERRACOTTA,
            'C' to Block.CYAN_WOOL,
            'D' to Block.DARK_OAK_PLANKS,
            'S' to Block.DARK_OAK_SLAB,
            'P' to Block.DARK_PRISMARINE,
            'L' to Block.OCHRE_FROGLIGHT,
            'W' to Block.SPRUCE_PLANKS,
            'F' to Block.STRIPPED_BIRCH_WOOD,
            'R' to Block.STRIPPED_SPRUCE_WOOD,
            'T' to Block.TERRACOTTA,
            'G' to Block.WARPED_WART_BLOCK,
            'Y' to Block.YELLOW_TERRACOTTA,
        )

    // West to east, one row per Z from the entrance to the back wall. Dots retain the map.
    private val layers =
        listOf(
            // y = 141
            listOf(
                "WDFFFFDW",
                "WDFFFFDW",
                "WDFFFFDW",
                "WDFFFFDW",
                "WDFFFFDW",
                "........",
                "........",
                "........",
                "........",
            ),
            // y = 142
            listOf(
                "RC....CR",
                "D......D",
                "D......D",
                "D......D",
                "R......R",
                "........",
                "...SSS..",
                "........",
                "........",
            ),
            // y = 143
            listOf(
                "RY....YR",
                "T......T",
                "T......T",
                "T......T",
                "R......R",
                "Y......Y",
                "L......L",
                "RY....YR",
                "TRBBBBRT",
            ),
            // y = 144
            listOf(
                "RC....CR",
                "T......T",
                "T......T",
                "T......T",
                "R......R",
                "C......C",
                "L......L",
                "RG....GR",
                "TRBBBBRT",
            ),
            // y = 145
            listOf(
                "RCGPPGCR",
                "T......T",
                "T......T",
                "T......T",
                "R......R",
                "C......C",
                "L......L",
                "RGG..GGR",
                "TRBBBBRT",
            ),
            // y = 146
            listOf(
                "DDDDDDDD",
                "DWWWWWWD",
                "DWLWWLWD",
                "DWWWWWWD",
                "DWWWWWWD",
                "DWLWWLWD",
                "DWWWLWWD",
                "DWWWWWWD",
                "DDDDDDDD",
            ),
        )

    fun prepare(map: LobbyMap, preview: Boolean): WardrobeZone? {
        WardrobeZone.read(map.loaded.root)?.let {
            return it
        }
        if (!preview || map.loaded.environment != "stage" || !map.loaded.source.isMainLobbyV23())
            return null
        val world = map.instance
        world.loadChunk(-1, 7).join()
        world.loadChunk(-1, 8).join()
        layers.forEachIndexed { dy, rows ->
            rows.forEachIndexed { dz, row ->
                row.forEachIndexed { dx, symbol ->
                    if (symbol != '.')
                        world.setBlock(dx - 8, dy + 141, dz + 123, palette.getValue(symbol), false)
                }
            }
        }
        logger.info("Prepared wardrobe preview successfully (map=lobby/mainlobby, version=23)")
        return WardrobeZone(
            Pos(-6.0, 142.0, 124.0),
            Pos(-3.0, 144.0, 125.0),
            Pos(-3.5, 142.5, 129.5, 180f, 0f),
            Pos(-4.25, 143.62, 126.25, 0f, 0f),
        )
    }
}
