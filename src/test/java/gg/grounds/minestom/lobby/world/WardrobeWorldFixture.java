package gg.grounds.minestom.lobby.world;

import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;

public final class WardrobeWorldFixture {
    private WardrobeWorldFixture() {}

    public static void main(String[] args) throws Exception {
        var root = java.nio.file.Files.createDirectory(java.nio.file.Path.of(args[0]));
        var neutral = java.nio.file.Path.of("fixtures/neutral-lobby");
        java.nio.file.Files.copy(neutral.resolve("map.json"), root.resolve("map.json"));
        java.nio.file.Files.createDirectory(root.resolve("grounds"));
        java.nio.file.Files.copy(
                neutral.resolve("grounds/pois.json"), root.resolve("grounds/pois.json"));
        net.minestom.server.MinecraftServer.init();
        try {
            var manager = net.minestom.server.MinecraftServer.getInstanceManager();
            var world =
                    manager.createInstanceContainer(
                            new net.minestom.server.instance.anvil.AnvilLoader(root));
            world.loadChunk(0, 0).join();
            build(world);
            world.saveChunksToStorage().join();
            manager.unregisterInstance(world);
            var reopened =
                    manager.createInstanceContainer(
                            new net.minestom.server.instance.anvil.AnvilLoader(root));
            reopened.loadChunk(0, 0).join();
            if (!reopened.getBlock(8, 64, 12).equals(Block.CYAN_WOOL)
                    || !reopened.getBlock(8, 65, 10).equals(Block.AIR))
                throw new IllegalStateException("Wardrobe floor or entrance missing");
            manager.unregisterInstance(reopened);
        } finally {
            net.minestom.server.MinecraftServer.stopCleanly();
        }
    }

    static void build(Instance world) {
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++) {
                var floor =
                        (x == 0 || x == 15 || z == 0 || z == 15)
                                ? Block.DARK_OAK_LOG
                                : Block.SPRUCE_PLANKS;
                if (x >= 7 && x <= 9 && z >= 11 && z <= 13) floor = Block.CYAN_WOOL;
                if ((x == 6 || x == 10) && z >= 10 && z <= 14
                        || x >= 6 && x <= 10 && (z == 10 || z == 14))
                    floor = Block.STRIPPED_BIRCH_LOG;
                world.setBlock(x, 64, z, floor);
            }
        for (int y = 65; y <= 69; y++)
            for (int x = 4; x <= 12; x++) {
                var edge = x == 4 || x == 12 || x == 6 || x == 10;
                world.setBlock(
                        x,
                        y,
                        15,
                        edge
                                ? Block.DARK_OAK_LOG
                                : y == 65 || y == 69 ? Block.SPRUCE_PLANKS : Block.CYAN_TERRACOTTA);
                if ((x == 4 || x == 12))
                    for (int z = 10; z < 15; z++)
                        world.setBlock(
                                x,
                                y,
                                z,
                                z == 10 || y == 69
                                        ? Block.DARK_OAK_LOG
                                        : y == 65 ? Block.SPRUCE_PLANKS : Block.CYAN_TERRACOTTA);
                if (y == 69 || y == 68 && (x <= 5 || x >= 11))
                    world.setBlock(x, y, 10, Block.DARK_OAK_PLANKS);
                if (y == 69)
                    for (int z = 11; z <= 14; z++) world.setBlock(x, y, z, Block.SPRUCE_PLANKS);
            }
        for (int x : new int[] {5, 11}) {
            for (int z = 11; z <= 14; z++) world.setBlock(x, 65, z, Block.BOOKSHELF);
            world.setBlock(x, 66, 11, Block.LANTERN);
            world.setBlock(x, 66, 14, Block.FLOWER_POT);
            world.setBlock(x, 69, 12, Block.SEA_LANTERN);
        }
        for (int x = 7; x < 10; x++) world.setBlock(x, 66, 15, Block.GOLD_BLOCK);
        for (int x : new int[] {7, 9}) world.setBlock(x, 67, 15, Block.GOLD_BLOCK);
        world.setBlock(8, 67, 15, Block.EMERALD_BLOCK);
        world.setBlock(8, 68, 15, Block.GOLD_BLOCK);
    }
}
