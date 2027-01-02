package gg.grounds.minestom.lobby.world

import java.nio.file.Path

internal sealed interface LobbyMapSource {
    data class Published(val address: String, val version: Long, val sha256: String) :
        LobbyMapSource

    data class Local(val root: Path) : LobbyMapSource
}

internal data class LoadedLobbyMap
@JvmOverloads
constructor(
    val root: Path,
    val source: LobbyMapSource,
    val transportSha256: String? = null,
    val prelit: Boolean = false,
    val environment: String? = null,
)

internal fun LobbyMapSource?.isMainLobbyV23(): Boolean =
    this is LobbyMapSource.Published &&
        address == "lobby/mainlobby" &&
        version == 23L &&
        sha256 == "043246eacdf7b2c0f4cb1fae7429f6156e6107ed552c2330e4f14d257a1dfff7"
