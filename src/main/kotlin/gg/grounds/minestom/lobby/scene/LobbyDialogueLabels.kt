package gg.grounds.minestom.lobby.scene

import gg.grounds.scene.format.*
import gg.grounds.scene.minestom.SceneAssetRendererRegistry
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player

/** Replace only dialogue NPC labels with per-player visibility. */
internal fun PreparedLobbyScene.withDialogueLabels(
    positions: Map<LocalId, Pos>,
    npcDialogueViewers: (LocalId) -> Set<Player>,
    captureRenderers: (SceneAssetRendererRegistry) -> SceneAssetRendererRegistry,
): PreparedLobbyScene {
    var registry = renderers
    var document = scene
    for ((elementId, position) in positions) {
        val npc = scene.elements.filterIsInstance<Npc>().single { it.id == elementId }
        val text = npc.label ?: continue
        val offset = npc.labelOffset
        val transform = npc.transform
        val scaled =
            net.minestom.server.coordinate
                .Vec(
                    offset.x * transform.scale.x,
                    offset.y * transform.scale.y,
                    offset.z * transform.scale.z,
                )
                .rotateAroundZ(Math.toRadians(transform.rotation.roll))
                .rotateAroundX(Math.toRadians(transform.rotation.pitch))
                .rotateAroundY(Math.toRadians(transform.rotation.yaw))
        registry =
            StageDialogueLabel(npc.id, text, position.add(scaled)).renderers(registry, npc.body) {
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
