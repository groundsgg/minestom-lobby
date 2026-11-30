package gg.grounds.minestom.lobby.feature.dialogue

import gg.grounds.lobby.scene.LobbySceneCatalogs
import gg.grounds.minestom.lobby.development.StageLobbyDialogue
import gg.grounds.minestom.lobby.feature.guide.LobbyGuideContent
import gg.grounds.minestom.lobby.scene.PreparedLobbyScene
import gg.grounds.minestom.lobby.scene.StageDialogueLabel
import gg.grounds.minestom.lobby.scene.dialogueLabel
import gg.grounds.scene.format.*
import net.kyori.adventure.text.Component
import net.minestom.server.coordinate.Pos

/** Validate every declared dialogue binding before accepting this scene. */
internal fun PreparedLobbyScene.dialogueBindings(
    contract: LobbyDialogueHostContract? = null,
    presentation: LobbyDialoguePresentationSettings = LobbyDialoguePresentationSettings(),
): List<LobbyDialogueBinding> =
    scene.elements
        .filterIsInstance<Npc>()
        .flatMap { npc ->
            npc.bindings.flatMap { binding ->
                binding.actions
                    .filterIsInstance<ApplicationAction>()
                    .filter { it.key == LobbySceneCatalogs.START_DIALOGUE }
                    .map { action ->
                        val dialogue =
                            (action.arguments[LobbySceneCatalogs.DIALOGUE_ID] as? StringArgument)
                                ?.value
                        val speaker =
                            (action.arguments[LobbySceneCatalogs.SPEAKER] as? StringArgument)?.value
                        require(
                            action.arguments.keys ==
                                setOf(LobbySceneCatalogs.DIALOGUE_ID, LobbySceneCatalogs.SPEAKER) &&
                                dialogue != null &&
                                (dialogue in
                                    setOf(
                                        LobbyGuideContent.DIALOGUE_ID,
                                        StageLobbyDialogue.DIALOGUE_ID,
                                    ) ||
                                    (contract == LobbyDialogueHostContract.GUIDE &&
                                        dialogue.isNotBlank())) &&
                                speaker == LobbyGuideContent.SPEAKER_ROLE &&
                                binding.trigger == SceneTrigger.RIGHT_CLICK &&
                                binding.conditions
                                    .filterIsInstance<HandCondition>()
                                    .singleOrNull()
                                    ?.hand == SceneHand.MAIN
                        ) {
                            "Unsupported lobby dialogue binding on ${npc.id.value}"
                        }
                        require(
                            dialogue != LobbyGuideContent.DIALOGUE_ID ||
                                npc.id.value == "spawn-guide"
                        ) {
                            "Lobby guide must use the spawn-guide element"
                        }
                        val origin = npc.transform.position
                        val position =
                            Pos(
                                origin.x,
                                origin.y,
                                origin.z,
                                // Scene +yaw faces east; Minestom anchors use the opposite sign.
                                -npc.transform.rotation.yaw.toFloat(),
                                0f,
                            )
                        val fallback =
                            if (
                                (dialogue == LobbyGuideContent.DIALOGUE_ID ||
                                    contract == LobbyDialogueHostContract.GUIDE) &&
                                    npc.label == null
                            ) {
                                val top =
                                    npc.interactionBounds.center.y +
                                        npc.interactionBounds.size.y / 2
                                StageDialogueLabel(
                                    npc.id,
                                    Component.text("Guide"),
                                    position.add(0.0, top * npc.transform.scale.y + 0.4, 0.0),
                                )
                            } else null
                        LobbyDialogueBinding(
                            npc.id,
                            position,
                            dialogue,
                            speaker,
                            if (presentation.replaceNpcLabels)
                                npc.dialogueLabel(position) ?: fallback
                            else null,
                            fallback.takeUnless { presentation.replaceNpcLabels },
                        )
                    }
            }
        }
        .also { bindings ->
            if (contract != null) {
                if (contract == LobbyDialogueHostContract.GUIDE) {
                    require(bindings.size == 1) { "Guide host requires one primary NPC start" }
                } else {
                    require(
                        bindings.isNotEmpty() &&
                            bindings.all { it.dialogue == contract.builtInDialogueId }
                    ) {
                        "Stage metadata requires built-in Stage starts"
                    }
                }
                bindings
                    .map { it.dialogue }
                    .distinct()
                    .forEach { LobbyDialogueHostRegistration.create(contract, it) }
            }
            require(bindings.map { it.elementId }.distinct().size == bindings.size) {
                "Duplicate lobby dialogue binding"
            }
        }
