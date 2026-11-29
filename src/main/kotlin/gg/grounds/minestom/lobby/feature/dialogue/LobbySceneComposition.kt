package gg.grounds.minestom.lobby.feature.dialogue

import gg.grounds.lobby.LobbyNavigatorService
import gg.grounds.lobby.LobbyQueueService
import gg.grounds.minestom.lobby.scene.PreparedLobbyScene
import gg.grounds.minestom.lobby.scene.runtimeRequest
import gg.grounds.minestom.lobby.scene.withDialogueLabels
import gg.grounds.modules.ServiceRegistry
import gg.grounds.modules.get
import gg.grounds.scene.minestom.SceneRuntimeRequest
import net.minestom.server.instance.Instance

/** The same finite registries and owner registrations feed runtime and metadata export. */
internal class LobbySceneComposition
private constructor(val request: SceneRuntimeRequest, val dialogues: LobbyDialogues?) {
    val registrations = dialogues?.registrations ?: emptyMap()
    val actionRegistry
        get() = request.actionRegistry

    companion object {
        fun create(
            prepared: PreparedLobbyScene,
            instance: Instance,
            services: ServiceRegistry,
            admission: LobbyDialogueAdmission = LobbyDialogueAdmission(false),
        ): LobbySceneComposition = prepare(prepared, instance, services, admission, null)

        /** Creates the actual owner once, with proofs from these exact installed providers. */
        fun createAuthored(
            prepared: PreparedLobbyScene,
            instance: Instance,
            services: ServiceRegistry,
            candidate: LobbyAuthoredDialogueCatalogue.Candidate,
            admission: LobbyDialogueAdmission,
        ): LobbySceneComposition {
            val primary = candidate.requireScene(prepared)
            val registrations =
                mapOf(
                    primary to
                        LobbyDialogueHostRegistration.create(
                            candidate.contract,
                            primary,
                            services.get<LobbyNavigatorService>(),
                            services.get<LobbyQueueService>(),
                        )
                )
            val generation = "lobby-dialogue-" + java.util.UUID.randomUUID()
            val entries = candidate.revalidate(prepared, registrations, generation)
            val bindings = prepared.dialogueBindings(candidate.contract)
            val owner =
                LobbyDialogues(
                    instance,
                    prepared.identity,
                    bindings,
                    admission = admission,
                    authoredContract = candidate.contract,
                    generation = generation,
                    actualRegistrations = registrations,
                    authoredEntries = entries,
                )
            try {
                val labeled =
                    prepared.withDialogueLabels(
                        bindings.associate { it.elementId to it.position },
                        { elementId -> owner.npcDialogueViewers(elementId) },
                        owner::captureGuideRenderers,
                    )
                return LobbySceneComposition(
                    labeled.runtimeRequest(instance, services, owner),
                    owner,
                )
            } catch (failure: Throwable) {
                try {
                    owner.closeAsync().toCompletableFuture().join()
                } catch (cleanup: Throwable) {
                    failure.addSuppressed(cleanup)
                }
                throw failure
            }
        }

        /** Describes installed handlers with a permanently closed session path and no graph. */
        fun prepareMetadata(
            prepared: PreparedLobbyScene,
            instance: Instance,
            services: ServiceRegistry,
            contract: LobbyDialogueHostContract,
        ): LobbySceneComposition =
            prepare(prepared, instance, services, LobbyDialogueAdmission(true), contract)

        private fun prepare(
            prepared: PreparedLobbyScene,
            instance: Instance,
            services: ServiceRegistry,
            admission: LobbyDialogueAdmission,
            metadataContract: LobbyDialogueHostContract?,
        ): LobbySceneComposition {
            val bindings = prepared.dialogueBindings(metadataContract)
            val owner =
                if (bindings.isEmpty()) null
                else
                    LobbyDialogues(
                        instance,
                        prepared.identity,
                        bindings,
                        services.get<LobbyNavigatorService>(),
                        services.get<LobbyQueueService>(),
                        admission = admission,
                        metadataContract = metadataContract,
                    )
            try {
                val labeled =
                    if (owner == null) prepared
                    else
                        prepared.withDialogueLabels(
                            bindings.associate { it.elementId to it.position },
                            { elementId -> owner.npcDialogueViewers(elementId) },
                            owner::captureGuideRenderers,
                        )
                return LobbySceneComposition(
                    labeled.runtimeRequest(instance, services, owner),
                    owner,
                )
            } catch (failure: Throwable) {
                try {
                    owner?.closeAsync()?.toCompletableFuture()?.join()
                } catch (cleanup: Throwable) {
                    failure.addSuppressed(cleanup)
                }
                throw failure
            }
        }
    }
}
