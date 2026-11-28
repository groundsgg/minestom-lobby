package gg.grounds.minestom.lobby.feature.dialogue

internal class LobbyDialogueDistributionSelection(
    val directory: String?,
    val bindingSha256: String?,
) {
    val required: Boolean
        get() = directory != null || bindingSha256 != null

    override fun toString(): String = "LobbyDialogueDistributionSelection(redacted)"
}
