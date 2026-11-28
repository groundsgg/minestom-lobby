package gg.grounds.minestom.lobby.world

internal class LobbyWorldSettings(val publishedAddress: String?, val localPath: String) {
    override fun toString(): String = "LobbyWorldSettings(redacted)"
}

internal class MapDistributionSettings(
    val cdnBase: String,
    val environment: String,
    val cacheDirectory: String,
) {
    override fun toString(): String = "MapDistributionSettings(redacted)"
}

internal class LobbyPinWatcherSettings(val natsUrl: String?) {
    override fun toString(): String = "LobbyPinWatcherSettings(redacted)"
}
