package gg.grounds.minestom.lobby.world

import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class NeutralLobbyWorldFixtureTest {
    @Test
    fun `generator reserves only a new directory and never overwrites a selected world`(
        @TempDir root: Path
    ) {
        val selected = root.resolve("selected")
        assertEquals(selected, NeutralLobbyWorldFixture.reserveOutput(selected))
        val sentinel = Files.writeString(selected.resolve("keep.txt"), "original")
        assertThrows(FileAlreadyExistsException::class.java) {
            NeutralLobbyWorldFixture.reserveOutput(selected)
        }
        assertEquals("original", Files.readString(sentinel))
        assertThrows(FileAlreadyExistsException::class.java) {
            NeutralLobbyWorldFixture.reserveOutput(sentinel)
        }
    }

    @Test
    fun `generator refuses both live and dangling output symlinks`(@TempDir root: Path) {
        for (name in listOf("existing", "absent")) {
            val target = root.resolve(name)
            if (name == "existing") Files.createDirectory(target)
            val link = Files.createSymbolicLink(root.resolve("link-$name"), target)
            assertThrows(FileAlreadyExistsException::class.java) {
                NeutralLobbyWorldFixture.reserveOutput(link)
            }
            assertTrue(Files.isSymbolicLink(link))
        }
    }
}
