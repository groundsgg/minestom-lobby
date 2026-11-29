package gg.grounds.minestom.lobby.world

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import gg.grounds.runtime.core.world.MapLight
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.createDirectories
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.tar.TarConstants
import org.apache.commons.compress.compressors.zstandard.ZstdCompressorInputStream
import org.apache.commons.compress.compressors.zstandard.ZstdCompressorOutputStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class MapDistributionTest {

    @Test
    fun `typed world selection ignores unused paths and preserves published identity`(
        @TempDir cache: Path
    ) {
        val archive = archive("map.json" to "{}")
        val digest = sha256(archive)
        server(pin = { base -> pin("lobby/main", 42, digest, "$base/bundle") }, bundle = archive)
            .use { fixture ->
                val selected =
                    resolveMap(
                        LobbyWorldSettings("lobby/main", "invalid\u0000local"),
                        MapDistributionSettings(fixture.baseUrl, "test", cache.toString()),
                    )
                assertEquals(LobbyMapSource.Published("lobby/main", 42, digest), selected.source)
                assertEquals(cache.resolve("verified-v1").resolve(digest), selected.root)
            }
        val local =
            resolveMap(
                LobbyWorldSettings(null, "local-root"),
                MapDistributionSettings("invalid URI", "test", "invalid\u0000cache"),
            )
        assertEquals(LobbyMapSource.Local(Path.of("local-root")), local.source)
    }

    @Test
    fun `typed world selection catches transport failure but keeps cache path failure fatal`(
        @TempDir cache: Path
    ) {
        val local = LobbyWorldSettings("lobby/main", "local-root")
        assertEquals(
            LobbyMapSource.Local(Path.of("local-root")),
            resolveMap(local, MapDistributionSettings("invalid URI", "test", cache.toString()))
                .source,
        )
        server(pin = { "{}" }, bundle = byteArrayOf()).use { fixture ->
            assertEquals(
                LobbyMapSource.Local(Path.of("local-root")),
                resolveMap(
                        local,
                        MapDistributionSettings(fixture.baseUrl, "absent-pin", cache.toString()),
                    )
                    .source,
            )
        }
        assertThrows(java.nio.file.InvalidPathException::class.java) {
            resolveMap(local, MapDistributionSettings("invalid URI", "test", "invalid\u0000cache"))
        }
    }

    @Test
    fun `successful map selection logs the complete selected bundle digest`(@TempDir cache: Path) {
        val archive = archive("map.json" to "{}")
        val digest = sha256(archive)
        server(pin = { base -> pin("lobby/main", 42, digest, "$base/bundle") }, bundle = archive)
            .use { fixture ->
                val logs = ByteArrayOutputStream()
                val originalError = System.err
                try {
                    System.setErr(PrintStream(logs, true, StandardCharsets.UTF_8))
                    val distribution = MapDistribution(fixture.baseUrl, "test", cache)

                    distribution.mapFor("lobby/main")
                    distribution.mapFor("lobby/main")
                } finally {
                    System.setErr(originalError)
                }

                val output = logs.toString(StandardCharsets.UTF_8)
                assertEquals(2, Regex(Regex.escape(digest)).findAll(output).count())
                assertFalse(output.contains("${fixture.baseUrl}/bundle"))
            }
    }

    @Test
    fun `same cached digest preserves a newly selected address and version`(@TempDir cache: Path) {
        val archive = archive("map.json" to "{}")
        val digest = sha256(archive)
        val selected = java.util.concurrent.atomic.AtomicReference("lobby/main" to 42)
        server(
                pin = { base ->
                    selected.get().let { (address, version) ->
                        pin(address, version, digest, "$base/bundle")
                    }
                },
                bundle = archive,
            )
            .use { fixture ->
                val distribution = MapDistribution(fixture.baseUrl, "test", cache)
                val first = distribution.mapFor("lobby/main")!!
                selected.set("lobby/other" to 99)
                val second = distribution.mapFor("lobby/other")!!
                assertEquals(first.root, second.root)
                assertEquals(LobbyMapSource.Published("lobby/other", 99, digest), second.source)
                assertEquals(1, fixture.bundleRequests.get())
            }
    }

    @Test
    fun `returns the pinned identity and verified root without redownloading`(
        @TempDir cache: Path
    ) {
        val archive = archive("map.json" to "{}", "scene.json" to "{\\\"format\\\":1}")
        val digest = sha256(archive)
        server(pin = { base -> pin("lobby/main", 42, digest, "$base/bundle") }, bundle = archive)
            .use { fixture ->
                val distribution = MapDistribution(fixture.baseUrl, "test", cache)

                val first = distribution.mapFor("lobby/main")
                val second = distribution.mapFor("lobby/main")

                val root = cache.resolve("verified-v1").resolve(digest)
                assertEquals(
                    LoadedLobbyMap(
                        root,
                        LobbyMapSource.Published("lobby/main", 42, digest),
                        transportSha256 = digest,
                        environment = "test",
                    ),
                    first,
                )
                assertEquals(first, second)
                assertTrue(Files.isRegularFile(root.resolve("map.json")))
                assertTrue(Files.isRegularFile(root.resolve("scene.json")))
                assertEquals(1, fixture.bundleRequests.get())
            }
    }

    @Test
    fun `does not promote a bundle whose compressed bytes differ from its pin`(
        @TempDir cache: Path
    ) {
        val archive = archive("map.json" to "{}", "scene.json" to "{}")
        server(
                pin = { base -> pin("lobby/main", 1, "0".repeat(64), "$base/bundle") },
                bundle = archive,
            )
            .use { fixture ->
                assertNull(MapDistribution(fixture.baseUrl, "test", cache).mapFor("lobby/main"))
            }

        assertFalse(Files.exists(cache.resolve("verified-v1").resolve("0".repeat(64))))
    }

    @Test
    fun `does not promote a non-successful bundle response`(@TempDir cache: Path) {
        val archive = archive("map.json" to "{}", "scene.json" to "{}")
        val digest = sha256(archive)
        server(
                pin = { base -> pin("lobby/main", 1, digest, "$base/bundle") },
                bundle = archive,
                bundleStatus = 503,
            )
            .use { fixture ->
                assertNull(MapDistribution(fixture.baseUrl, "test", cache).mapFor("lobby/main"))
            }

        assertFalse(Files.exists(cache.resolve("verified-v1").resolve(digest)))
    }

    @Test
    fun `rejects unsafe paths and duplicate archive entries without promoting them`(
        @TempDir cache: Path
    ) {
        for (entries in
            listOf(
                arrayOf("../escape" to "no"),
                arrayOf("same" to "one", "same" to "two"),
                arrayOf("link" to "target"),
            )) {
            val archive = archive(*entries, link = entries.singleOrNull()?.first == "link")
            val digest = sha256(archive)
            server(pin = { base -> pin("lobby/main", 1, digest, "$base/bundle") }, bundle = archive)
                .use { fixture ->
                    assertNull(MapDistribution(fixture.baseUrl, "test", cache).mapFor("lobby/main"))
                }
            assertFalse(Files.exists(cache.resolve("verified-v1").resolve(digest)))
        }
    }

    @Test
    fun `rejects every unsupported tar type with ordinary and trailing slash names`(
        @TempDir cache: Path
    ) {
        val unsafeTypes =
            listOf(
                TarConstants.LF_FIFO,
                TarConstants.LF_CHR,
                TarConstants.LF_BLK,
                '?'.code.toByte(),
                TarConstants.LF_LINK,
                TarConstants.LF_SYMLINK,
            )
        for (type in unsafeTypes) {
            for (name in listOf("unsafe-${type.toInt()}", "unsafe-${type.toInt()}/")) {
                val archive = archiveEntry(name, type)
                val digest = sha256(archive)
                server(
                        pin = { base -> pin("lobby/main", 1, digest, "$base/bundle") },
                        bundle = archive,
                    )
                    .use { fixture ->
                        assertNull(
                            MapDistribution(fixture.baseUrl, "test", cache).mapFor("lobby/main"),
                            "$type $name",
                        )
                    }
                assertFalse(
                    Files.exists(cache.resolve("verified-v1").resolve(digest)),
                    "$type $name",
                )
            }
        }
    }

    @Test
    fun `rejects a PAX sparse entry without promoting it`(@TempDir cache: Path) {
        val archive = paxSparseArchive()
        assertTrue(isSparse(archive))
        val digest = sha256(archive)
        server(pin = { base -> pin("lobby/main", 1, digest, "$base/bundle") }, bundle = archive)
            .use { fixture ->
                assertNull(MapDistribution(fixture.baseUrl, "test", cache).mapFor("lobby/main"))
            }

        assertFalse(Files.exists(cache.resolve("verified-v1").resolve(digest)))
    }

    @Test
    fun `does not trust an old unverified cache directory`(@TempDir cache: Path) {
        val archive = archive("map.json" to "{}", "scene.json" to "{}")
        val digest = sha256(archive)
        cache.resolve(digest).createDirectories()
        cache.resolve(digest).resolve("old.txt").toFile().writeText("unverified")
        server(pin = { base -> pin("lobby/main", 7, digest, "$base/bundle") }, bundle = archive)
            .use { fixture ->
                val result = MapDistribution(fixture.baseUrl, "test", cache).mapFor("lobby/main")

                assertEquals(cache.resolve("verified-v1").resolve(digest), result?.root)
                assertEquals(1, fixture.bundleRequests.get())
            }
        assertTrue(Files.isRegularFile(cache.resolve(digest).resolve("old.txt")))
    }

    @Test
    fun `compatible lit copy is verified and cached while map identity stays source based`(
        @TempDir cache: Path
    ) {
        val source = "a".repeat(64)
        val lit = archive(MapLight.MARKER to "", "scene.json" to "unchanged-scene")
        val litDigest = sha256(lit)
        server(
                pin = { base ->
                    litPin(
                        source,
                        "$base/raw-must-not-load",
                        MapLight.FORMAT,
                        litDigest,
                        "$base/bundle",
                    )
                },
                bundle = lit,
            )
            .use { fixture ->
                val distribution = MapDistribution(fixture.baseUrl, "test", cache)
                val loaded = distribution.mapFor("lobby/main")!!
                assertEquals(LobbyMapSource.Published("lobby/main", 42, source), loaded.source)
                assertEquals(cache.resolve("verified-v1").resolve(litDigest), loaded.root)
                assertTrue(Files.isRegularFile(loaded.root.resolve(MapLight.MARKER)))
                assertEquals(litDigest, loaded.transportSha256)
                assertTrue(loaded.prelit)
                assertEquals("unchanged-scene", Files.readString(loaded.root.resolve("scene.json")))
                assertEquals(
                    source,
                    distribution.pinnedDigest("lobby/main"),
                    "Lighting publication must not trigger a false map repin",
                )
                assertEquals(loaded, distribution.mapFor("lobby/main"))
                assertEquals(1, fixture.bundleRequests.get())
            }
    }

    @Test
    fun `unsupported light format falls back to verified source bundle`(@TempDir cache: Path) {
        val raw = archive("map.json" to "{}")
        val digest = sha256(raw)
        server(
                pin = { base ->
                    litPin(
                        digest,
                        "$base/bundle",
                        999,
                        "b".repeat(64),
                        "$base/future-must-not-load",
                    )
                },
                bundle = raw,
            )
            .use { fixture ->
                val loaded = MapDistribution(fixture.baseUrl, "test", cache).mapFor("lobby/main")!!
                assertEquals(cache.resolve("verified-v1").resolve(digest), loaded.root)
                assertEquals(1, fixture.bundleRequests.get())
            }
    }

    @Test
    fun `selected lit copy without the matching marker cannot enter verified cache`(
        @TempDir cache: Path
    ) {
        val bytes = archive("scene.json" to "{}")
        val digest = sha256(bytes)
        server(
                pin = { base ->
                    litPin(
                        "a".repeat(64),
                        "$base/raw-must-not-load",
                        MapLight.FORMAT,
                        digest,
                        "$base/bundle",
                    )
                },
                bundle = bytes,
            )
            .use { fixture ->
                assertNull(MapDistribution(fixture.baseUrl, "test", cache).mapFor("lobby/main"))
            }
        assertFalse(Files.exists(cache.resolve("verified-v1").resolve(digest)))
    }

    @Test
    fun `tampered lit bytes are rejected against the lit digest`(@TempDir cache: Path) {
        val bytes = archive(MapLight.MARKER to "", "scene.json" to "{}")
        server(
                pin = { base ->
                    litPin(
                        "a".repeat(64),
                        "$base/raw-must-not-load",
                        MapLight.FORMAT,
                        "b".repeat(64),
                        "$base/bundle",
                    )
                },
                bundle = bytes,
            )
            .use { fixture ->
                assertNull(MapDistribution(fixture.baseUrl, "test", cache).mapFor("lobby/main"))
            }
        assertFalse(Files.exists(cache.resolve("verified-v1").resolve("b".repeat(64))))
    }

    private fun litPin(
        source: String,
        sourceUrl: String,
        format: Int,
        lit: String,
        litUrl: String,
    ) =
        """{"maps":{"lobby/main":{"version":42,"bundleSha256":"$source","bundleUrl":"$sourceUrl","lit":{"format":$format,"bundleSha256":"$lit","bundleUrl":"$litUrl"}}}}"""

    private fun pin(address: String, version: Int, digest: String, bundleUrl: String): String =
        """{"maps":{"$address":{"version":$version,"bundleSha256":"$digest","bundleUrl":"$bundleUrl"}}}"""

    private fun archive(vararg files: Pair<String, String>, link: Boolean = false): ByteArray =
        ByteArrayOutputStream().use { bytes ->
            ZstdCompressorOutputStream(bytes).use { zstd ->
                TarArchiveOutputStream(zstd).use { tar ->
                    files.forEach { (name, content) ->
                        val contentBytes = content.toByteArray(StandardCharsets.UTF_8)
                        val entry =
                            if (link) TarArchiveEntry(name, TarArchiveEntry.LF_SYMLINK)
                            else TarArchiveEntry(name)
                        if (link) {
                            entry.setLinkName(content)
                            entry.size = 0
                        } else {
                            entry.size = contentBytes.size.toLong()
                        }
                        tar.putArchiveEntry(entry)
                        if (!link) tar.write(contentBytes)
                        tar.closeArchiveEntry()
                    }
                }
            }
            bytes.toByteArray()
        }

    private fun archiveEntry(name: String, type: Byte): ByteArray =
        ByteArrayOutputStream().use { bytes ->
            ZstdCompressorOutputStream(bytes).use { zstd ->
                TarArchiveOutputStream(zstd).use { tar ->
                    val entry = TarArchiveEntry(name, type)
                    if (type == TarConstants.LF_LINK || type == TarConstants.LF_SYMLINK) {
                        entry.setLinkName("target")
                    }
                    entry.size = 0
                    tar.putArchiveEntry(entry)
                    tar.closeArchiveEntry()
                }
            }
            bytes.toByteArray()
        }

    private fun paxSparseArchive(): ByteArray =
        ByteArrayOutputStream().use { bytes ->
            ZstdCompressorOutputStream(bytes).use { zstd ->
                TarArchiveOutputStream(zstd).use { tar ->
                    val headers =
                        paxRecords("GNU.sparse.size" to "0", "GNU.sparse.numblocks" to "0")
                    val pax =
                        TarArchiveEntry("PaxHeaders/sparse", TarConstants.LF_PAX_EXTENDED_HEADER_LC)
                    pax.size = headers.size.toLong()
                    tar.putArchiveEntry(pax)
                    tar.write(headers)
                    tar.closeArchiveEntry()

                    val entry = TarArchiveEntry("sparse", TarConstants.LF_NORMAL)
                    entry.size = 0
                    tar.putArchiveEntry(entry)
                    tar.closeArchiveEntry()
                }
            }
            bytes.toByteArray()
        }

    private fun paxRecords(vararg headers: Pair<String, String>): ByteArray =
        headers
            .joinToString(separator = "") { (key, value) ->
                generateSequence(0) { length -> "$length $key=$value\n".length }
                    .drop(1)
                    .first { length -> "$length $key=$value\n".length == length }
                    .let { length -> "$length $key=$value\n" }
            }
            .toByteArray(StandardCharsets.UTF_8)

    private fun isSparse(archive: ByteArray): Boolean =
        TarArchiveInputStream(ZstdCompressorInputStream(BufferedInputStream(archive.inputStream())))
            .use { tar -> tar.nextEntry.isSparse }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun server(
        pin: (String) -> String,
        bundle: ByteArray,
        bundleStatus: Int = 200,
    ): ServerFixture {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val requests = AtomicInteger()
        server.createContext("/pins/test.json") { exchange ->
            exchange.respond(200, pin(baseUrl(server)))
        }
        server.createContext("/bundle") { exchange ->
            requests.incrementAndGet()
            exchange.respond(bundleStatus, bundle)
        }
        server.start()
        return ServerFixture(server, baseUrl(server), requests)
    }

    private fun baseUrl(server: HttpServer): String = "http://127.0.0.1:${server.address.port}"

    private fun HttpExchange.respond(status: Int, body: String) =
        respond(status, body.toByteArray())

    private fun HttpExchange.respond(status: Int, body: ByteArray) {
        sendResponseHeaders(status, body.size.toLong())
        responseBody.use { it.write(body) }
    }

    private class ServerFixture(
        private val server: HttpServer,
        val baseUrl: String,
        val bundleRequests: AtomicInteger,
    ) : AutoCloseable {
        override fun close() = server.stop(0)
    }
}
