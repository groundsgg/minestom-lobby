package gg.grounds.minestom.lobby.bootstrap

import gg.grounds.minestom.lobby.development.LobbyDevelopmentSettings
import gg.grounds.minestom.lobby.development.nativeSolidDemoScene
import gg.grounds.minestom.lobby.development.requireStageNpcDemoMap
import gg.grounds.minestom.lobby.development.withStageDialoguePreview
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogueSceneSelection
import gg.grounds.minestom.lobby.world.LobbyMapSource

/** Applies the already selected development operations in the installation validation order. */
internal fun lobbyDialogueSceneSelection(
    development: LobbyDevelopmentSettings,
    source: LobbyMapSource,
): LobbyDialogueSceneSelection =
    LobbyDialogueSceneSelection(
        development.dialoguePreviewEnabled || development.nativeSolidEnabled
    ) { selected ->
        val native =
            if (development.nativeSolidEnabled)
                selected?.let { it.copy(scene = nativeSolidDemoScene(it.scene)) }
            else selected
        if (development.npcDemoEnabled) requireStageNpcDemoMap(source, native?.scene)
        if (development.dialoguePreviewEnabled) native?.withStageDialoguePreview()?.prepared
        else native
    }
