package gg.grounds.minestom.lobby.world

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import net.minestom.server.instance.anvil.AnvilLoader
import net.minestom.server.instance.block.Block

/** Original neutral terrain recipe; no input map or asset bundle is read. */
internal object NeutralLobbyWorldFixture {
    val spawn = Pos(8.5, 65.0, 8.5)

    fun generate(output: Path): Path {
        // Every caller reserves before initializing Minestom or opening an Anvil loader.
        val target = reserveOutput(output)
        MinecraftServer.init()
        try {
            write(target)
        } finally {
            MinecraftServer.stopCleanly()
        }
        return target
    }

    private fun reserveOutput(output: Path): Path {
        val target = output.toAbsolutePath().normalize()
        Files.createDirectories(target.parent)
        // Atomic create also rejects files and dangling/live symlinks; never replace output.
        return Files.createDirectory(target)
    }

    private fun write(target: Path) {
        val manager = MinecraftServer.getInstanceManager()
        val instance = manager.createInstanceContainer(AnvilLoader(target))
        try {
            instance.loadChunk(0, 0).join()
            for (x in 0..15) for (z in 0..15) instance.setBlock(x, 64, z, Block.STONE)
            instance.saveChunksToStorage().join()
        } finally {
            instance.chunks.toList().forEach(instance::unloadChunk)
            manager.unregisterInstance(instance)
        }
        Files.writeString(
            target.resolve("map.json"),
            """{"spawns":[{"x":8.5,"y":65.0,"z":8.5,"yaw":0.0,"pitch":0.0}]}""" + "\n",
            CREATE_NEW,
        )
        val reopened = LobbyWorld.open(LoadedLobbyMap(target, LobbyMapSource.Local(target)))
        try {
            reopened.instance.loadChunk(0, 0).join()
            verify(reopened)
        } finally {
            reopened.instance.chunks.toList().forEach(reopened.instance::unloadChunk)
            manager.unregisterInstance(reopened.instance)
        }
    }

    fun verify(map: LobbyMap) {
        check(map.spawn == spawn) { "Neutral fixture spawn metadata changed: ${map.spawn}" }
        for (x in 0..15) for (z in 0..15) {
            check(map.instance.getBlock(x, 64, z) == Block.STONE) {
                "Neutral fixture platform missing at x=$x, z=$z"
            }
            check(map.instance.getBlock(x, 65, z) == Block.AIR)
            check(map.instance.getBlock(x, 66, z) == Block.AIR)
            check(map.instance.getBlock(x, 63, z) == Block.AIR)
        }
        check(map.instance.entities.isEmpty()) { "Neutral fixture unexpectedly contains entities" }
    }
}

fun main(arguments: Array<String>) {
    require(arguments.size == 1) { "Provide one new output directory" }
    val output = NeutralLobbyWorldFixture.generate(Path.of(arguments.single()))
    println("Neutral fixture generated and reopened successfully (output=$output)")
}
