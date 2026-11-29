package gg.grounds.minestom.lobby.development

internal data class LobbyDevelopmentSettings(
    val npcDemoEnabled: Boolean,
    val dialoguePreviewEnabled: Boolean,
    val nativeSolidEnabled: Boolean,
)

internal class LobbyNpcAddonSelection(val url: String?, val sha1: String?) {
    override fun toString(): String = "LobbyNpcAddonSelection(redacted)"
}
