package gg.grounds.minestom.lobby.feature.dialogue

/** Presentation switches captured once from the host, shared by both composition paths. */
internal data class LobbyDialoguePresentationSettings(
    val replaceNpcLabels: Boolean = true,
    val faceViewer: Boolean = false,
)
