package gg.grounds.minestom.lobby.world

import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.HexFormat
import java.util.concurrent.TimeUnit
import net.minestom.server.MinecraftServer
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class NeutralLobbyWorldFixtureTest {
    @Test
    fun `safe generator entry refuses an original world and file without modifying bytes or initializing engine`(
        @TempDir root: Path
    ) {
        runGuardProbe("existing", root)
    }

    @Test
    fun `safe generator entry refuses live and dangling symlinks without modifying bytes or initializing engine`(
        @TempDir root: Path
    ) {
        runGuardProbe("symlinks", root)
    }

    private fun runGuardProbe(mode: String, root: Path) {
        val log = root.resolve("guard-probe.log")
        val builder =
            ProcessBuilder(
                    Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "-ea",
                    "-cp",
                    checkNotNull(System.getProperty("lobby.test.runtimeClasspath")),
                    NeutralLobbyWorldFixtureSafetyProbe::class.java.name,
                    mode,
                    root.toString(),
                )
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
        for (key in listOf("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS")) {
            builder.environment().remove(key)
        }
        val process = builder.start()
        try {
            assertTrue(process.waitFor(15, TimeUnit.SECONDS)) {
                "Fixture guard subprocess exceeded 15 seconds:\n${Files.readString(log)}"
            }
            val output = Files.readString(log)
            println(output)
            assertEquals(0, process.exitValue(), output)
            assertTrue(
                output.contains(
                    "GENERATOR_GUARD_PASSED mode=$mode engineInitialized=false bytesUnchanged=true"
                ),
                output,
            )
        } finally {
            if (process.isAlive) {
                process.destroyForcibly()
                assertTrue(
                    process.waitFor(5, TimeUnit.SECONDS),
                    "Fixture guard subprocess survived force kill",
                )
            }
        }
    }
}

/** A fresh JVM distinguishes rejection before initialization from a shared test runtime. */
internal object NeutralLobbyWorldFixtureSafetyProbe {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val mode = arguments[0]
        val root = Path.of(arguments[1])
        check(MinecraftServer.process() == null)
        val original = Files.createDirectory(root.resolve("original"))
        for (name in listOf("map.json", "region/r.0.0.mca")) {
            val target = original.resolve(name)
            Files.createDirectories(target.parent)
            Files.copy(Path.of("fixtures/neutral-lobby").resolve(name), target)
        }
        val before = snapshot(original)
        try {
            when (mode) {
                "existing" -> {
                    refuse(original)
                    refuse(original.resolve("map.json"))
                }
                "symlinks" -> {
                    val live = Files.createSymbolicLink(root.resolve("live"), original)
                    val missing = root.resolve("absent")
                    val dangling = Files.createSymbolicLink(root.resolve("dangling"), missing)
                    refuse(live)
                    refuse(dangling)
                    check(Files.isSymbolicLink(live) && Files.readSymbolicLink(live) == original)
                    check(
                        Files.isSymbolicLink(dangling) &&
                            Files.readSymbolicLink(dangling) == missing
                    )
                    check(!Files.exists(missing))
                }
                else -> error("Unknown guard probe mode: $mode")
            }
            check(before == snapshot(original)) { "Original fixture bytes changed during refusal" }
            check(MinecraftServer.process() == null)
            println("GENERATOR_GUARD_PASSED mode=$mode engineInitialized=false bytesUnchanged=true")
        } finally {
            // A broken guard that initializes the engine must not leak test-owned threads.
            if (MinecraftServer.process() != null) MinecraftServer.stopCleanly()
        }
    }

    private fun refuse(output: Path) {
        val failure = runCatching { NeutralLobbyWorldFixture.generate(output) }.exceptionOrNull()
        check(failure is FileAlreadyExistsException) {
            "Existing output was not refused before engine access: $failure"
        }
        check(MinecraftServer.process() == null) { "Refused output initialized the engine" }
    }

    private fun snapshot(root: Path): Map<String, String> =
        Files.walk(root).use { paths ->
            paths
                .filter { Files.isRegularFile(it) }
                .toList()
                .associate { path ->
                    root.relativize(path).toString() to
                        HexFormat.of()
                            .formatHex(
                                MessageDigest.getInstance("SHA-256")
                                    .digest(Files.readAllBytes(path))
                            )
                }
        }
}
