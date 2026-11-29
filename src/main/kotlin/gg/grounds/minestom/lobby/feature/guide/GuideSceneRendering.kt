package gg.grounds.minestom.lobby.feature.guide

import gg.grounds.minestom.lobby.scene.GroundsNpcModelSource
import gg.grounds.minestom.lobby.scene.LobbyDetailedNpcRendering
import gg.grounds.minestom.lobby.scene.LobbySceneRenderers
import gg.grounds.npc.core.model.NpcModel
import gg.grounds.scene.format.AssetCatalog
import gg.grounds.scene.format.AssetKey
import gg.grounds.scene.format.LocalId

// A personal FOLLOW_SHARED channel can inherit samples from a distant shared viewer.
internal val guideDetailedNpcRendering =
    LobbyDetailedNpcRendering(
        select = { it.elementId == LocalId("spawn-guide") && it.partId == null },
        intervalMillis = 50,
    )

internal fun guideSceneRenderers(
    assets: AssetCatalog,
    models: Map<AssetKey, NpcModel> = GroundsNpcModelSource.load(assets),
) = LobbySceneRenderers(assets, models, guideDetailedNpcRendering)
