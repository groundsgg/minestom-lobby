package gg.grounds.minestom.lobby.feature.dialogue

import gg.grounds.minestom.lobby.scene.PreparedLobbyScene
import gg.grounds.minestom.lobby.world.LoadedLobbyMap
import gg.grounds.modules.ServiceRegistry
import gg.grounds.scene.minestom.SceneRuntimeRequest
import net.minestom.server.instance.Instance

/** Bootstrap-selected transforms and guards; ordinary preparation leaves the scene unchanged. */
internal class LobbyDialogueSceneSelection(
    val transformed: Boolean = false,
    val select: (PreparedLobbyScene?) -> PreparedLobbyScene? = { it },
)

/** References the one composition actually installed, not a separately verified replacement. */
internal class PreparedLobbyDialogue(
    val composition: LobbySceneComposition?,
    val decision: LobbyDialogueRuntimeVerification.Decision,
) {
    val request: SceneRuntimeRequest?
        get() = composition?.request

    val dialogues: LobbyDialogues?
        get() = composition?.dialogues
}

/** Synchronous preparation only; the module retains world, terrain and cleanup ownership. */
internal object LobbyDialoguePreparation {
    /**
     * [services] is read only for an actual composition. [loadScene] remains deferred until
     * authored inputs and operator selection are captured. [onComposition] hands the exact owner to
     * the caller before fallible verification; production callers only assign the reference and
     * close it in their existing preparation/terrain catch. This handoff is required even when
     * preparation is expected to reject before composition.
     */
    fun prepare(
        loaded: LoadedLobbyMap,
        instance: Instance,
        services: () -> ServiceRegistry,
        distributionSelection: LobbyDialogueDistributionSelection,
        admission: LobbyDialogueAdmission,
        loadScene: () -> PreparedLobbyScene?,
        sceneSelection: LobbyDialogueSceneSelection = LobbyDialogueSceneSelection(),
        onComposition: (LobbySceneComposition) -> Unit,
        presentation: LobbyDialoguePresentationSettings = LobbyDialoguePresentationSettings(),
    ): PreparedLobbyDialogue {
        val authoredInputs =
            LobbyAuthoredDialogueInputs.read(loaded.root.toAbsolutePath().normalize())
        val operatorPreparation = LobbyDialogueRuntimeVerification.prepare(distributionSelection)
        val catalogue =
            LobbyAuthoredDialogueCatalogue.load(
                authoredInputs,
                operatorPreparation as? LobbyDialogueRuntimeVerification.Prepared,
            )
        val candidate = (catalogue as? LobbyAuthoredDialogueCatalogue.Present)?.candidate
        require(candidate == null || !sceneSelection.transformed) {
            "Authored Story cannot use a transformed scene"
        }
        val loadedScene = loadScene()
        require(candidate == null || loadedScene != null) { "Authored Story requires a scene" }
        val composition =
            sceneSelection.select(loadedScene)?.let { selected ->
                val installedServices = services()
                val composed =
                    if (candidate != null)
                        LobbySceneComposition.createAuthored(
                            selected,
                            instance,
                            installedServices,
                            candidate,
                            admission,
                            presentation,
                        )
                    else
                        LobbySceneComposition.create(
                            selected,
                            instance,
                            installedServices,
                            admission,
                            presentation,
                        )
                onComposition(composed)
                composed
            }
        candidate?.requireUnchanged()
        val decision =
            if (operatorPreparation is LobbyDialogueRuntimeVerification.Prepared)
                LobbyDialogueRuntimeVerification.verify(
                    operatorPreparation,
                    loaded.root.resolve("scene.json"),
                    composition,
                    sceneSelection.transformed,
                )
            else
                when (operatorPreparation) {
                    is LobbyDialogueRuntimeVerification.Denied ->
                        LobbyDialogueRuntimeVerification.Denied(operatorPreparation.code)
                    else -> LobbyDialogueRuntimeVerification.Unconfigured
                }
        require(candidate == null || decision is LobbyDialogueRuntimeVerification.Admitted) {
            "Authored Story runtime admission denied: $decision"
        }
        candidate?.requireUnchanged()
        admission.complete(decision)
        return PreparedLobbyDialogue(composition, decision)
    }
}
