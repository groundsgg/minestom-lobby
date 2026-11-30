package gg.grounds.minestom.lobby.scene

import gg.grounds.scene.format.*
import gg.grounds.scene.minestom.SceneAssetRendererRegistry
import net.kyori.adventure.text.Component
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player

/** Replace only dialogue NPC labels with per-player visibility. */
internal fun PreparedLobbyScene.withDialogueLabels(
    labels: Map<LocalId, StageDialogueLabel>,
    npcDialogueViewers: (LocalId) -> Set<Player>,
    captureRenderers: (SceneAssetRendererRegistry) -> SceneAssetRendererRegistry,
    customNameplates: Map<LocalId, Component> = emptyMap(),
    packedViewers: () -> Set<Player> = ::emptySet,
): PreparedLobbyScene {
    var registry = renderers
    var document = scene
    for ((elementId, label) in labels) {
        val npc = scene.elements.filterIsInstance<Npc>().single { it.id == elementId }
        registry =
            label.renderers(registry, npc.body, customNameplates[elementId], packedViewers) {
                npcDialogueViewers(npc.id)
            }
        document =
            SceneDocument(
                document.schemaVersion,
                document.id,
                document.metadata,
                document.catalogs,
                document.groups,
                document.elements.map { element ->
                    if (element !== npc) element
                    else
                        Npc(
                            npc.id,
                            npc.group,
                            npc.transform,
                            npc.visible,
                            npc.activation,
                            npc.body,
                            null,
                            npc.labelOffset,
                            npc.look,
                            npc.initialAnimation,
                            npc.interactionBounds,
                            npc.proximity,
                            npc.bindings,
                            npc.collision,
                        )
                },
            )
    }
    var captured = captureRenderers(registry)
    GroundsNpcModelSource.rendererSnapshot(renderers)
        ?.takeIf { it.effectiveScene === scene }
        ?.let { provenance ->
            captured =
                GroundsNpcModelSource.remember(
                    captured,
                    GroundsNpcModelSource.RendererSnapshot(
                        provenance.content,
                        provenance.sourcePin,
                        document,
                    ),
                )
        }
    return copy(scene = document, renderers = captured)
}

/** Preserve the declared label's scaled and rotated scene offset. */
internal fun Npc.dialogueLabel(position: Pos): StageDialogueLabel? {
    val text = label ?: return null
    val scaled =
        net.minestom.server.coordinate
            .Vec(
                labelOffset.x * transform.scale.x,
                labelOffset.y * transform.scale.y,
                labelOffset.z * transform.scale.z,
            )
            .rotateAroundZ(Math.toRadians(transform.rotation.roll))
            .rotateAroundX(Math.toRadians(transform.rotation.pitch))
            .rotateAroundY(Math.toRadians(transform.rotation.yaw))
    return StageDialogueLabel(id, text, position.add(scaled))
}
