package gg.grounds.minestom.lobby.feature.dialogue

import gg.grounds.dialogue.core.definition.DialogueBuilder
import gg.grounds.dialogue.core.definition.DialogueDefinition.*
import gg.grounds.dialogue.json.DialogueJsonCodec
import gg.grounds.minestom.lobby.scene.PreparedLobbyScene
import gg.grounds.minestom.lobby.scene.lobbySceneFixture
import gg.grounds.minestom.lobby.scene.with
import java.nio.file.Files
import java.nio.file.Path

// Shared synthetic catalogue fixtures. Their pinned executable is deliberately unqualified;
// capturing the operator anchor never grants runtime admission or bypasses executable identity.
internal fun authoredSceneFixture(
    dialogue: String = "story:welcome",
    npcId: String = "navigator",
    body: String = "grounds:editor/guide",
    catalogVersion: String = "1",
    speaker: String = "guide",
): PreparedLobbyScene {
    val assets =
        gg.grounds.scene.format.AssetCatalog(
            gg.grounds.scene.format.CatalogId("test:assets"),
            catalogVersion,
            gg.grounds.scene.format.CatalogVersionRange(
                gg.grounds.scene.format.CatalogId("test:pack"),
                "1",
                "1",
            ),
            listOf("grounds:editor/guide", "test:other").associate { key ->
                gg.grounds.scene.format.AssetKey(key).let {
                    it to
                        gg.grounds.scene.format.AssetDefinition(
                            it,
                            gg.grounds.scene.format.AssetKind.NPC_BODY,
                            emptySet(),
                            null,
                            emptyMap(),
                        )
                }
            },
        )
    val original =
        lobbySceneFixture(
            assets,
            gg.grounds.scene.format.Vec3(0.0, 0.0, 0.0),
            gg.grounds.scene.format.Vec3(0.0, 0.0, 0.0),
        )
    val npc = original.elements.filterIsInstance<gg.grounds.scene.format.Npc>().single()
    val start =
        gg.grounds.scene.format.TriggerBinding(
            gg.grounds.scene.format.SceneTrigger.RIGHT_CLICK,
            listOf(gg.grounds.scene.format.HandCondition(gg.grounds.scene.format.SceneHand.MAIN)),
            0,
            0,
            listOf(
                gg.grounds.scene.format.ApplicationAction(
                    gg.grounds.lobby.scene.LobbySceneCatalogs.START_DIALOGUE,
                    mapOf(
                        gg.grounds.lobby.scene.LobbySceneCatalogs.DIALOGUE_ID to
                            gg.grounds.scene.format.StringArgument(dialogue),
                        gg.grounds.lobby.scene.LobbySceneCatalogs.SPEAKER to
                            gg.grounds.scene.format.StringArgument(speaker),
                    ),
                )
            ),
        )
    val mapped =
        gg.grounds.scene.format.Npc(
            gg.grounds.scene.format.LocalId(npcId),
            npc.group,
            npc.transform,
            body = gg.grounds.scene.format.AssetKey(body),
            label = null,
            labelOffset = npc.labelOffset,
            look = npc.look,
            initialAnimation = null,
            interactionBounds = npc.interactionBounds,
            proximity = null,
            bindings = listOf(start),
        )
    val actions = gg.grounds.lobby.scene.LobbySceneCatalogs.DIALOGUE
    val document =
        original.with(
            catalogs =
                gg.grounds.scene.format.SceneCatalogReferences(
                    gg.grounds.scene.format.CatalogReference(assets.id, assets.version),
                    gg.grounds.scene.format.CatalogReference(actions.id, actions.version),
                ),
            elements = listOf(mapped),
        )
    return PreparedLobbyScene(
        document,
        assets,
        actions,
        gg.grounds.scene.minestom.SceneRuntimeIdentity(document.id, "test:scene", 1),
        gg.grounds.scene.minestom.SceneAssetRendererRegistry { _, _ -> null },
    )
}

internal fun writeAuthoredStoryFixture(
    root: Path,
    prepared: LobbyDialogueRuntimeVerification.Prepared,
    id: String = "story:welcome",
) {
    fun write(path: String, bytes: ByteArray) {
        Files.createDirectories(root.resolve(path).parent)
        Files.write(root.resolve(path), bytes)
    }
    write(
        "dialogues/a.json",
        DialogueJsonCodec()
            .encode(
                DialogueBuilder.dialogue(id)
                    .node("start", Message("guide", "hello", null, emptyList(), "end"))
                    .node("end", End("completed"))
                    .build()
            ),
    )
    write("texts/en.json", """{"hello":"Hello"}""".toByteArray())
    write("context/host-catalog.json", prepared.profile.hostCatalogBytes)
    write(
        "grounds/dialogue.json",
        LobbyDialogueDistributionBinding.json(
            mapOf(
                "schemaVersion" to 1,
                "profile" to
                    mapOf(
                        "id" to prepared.profile.id,
                        "version" to prepared.profile.version,
                        "sha256" to prepared.profile.sha256,
                    ),
                "speakers" to mapOf("guide" to "navigator"),
            )
        ),
    )
}

internal fun authoredOperatorSelectionFixture(root: Path): LobbyDialogueDistributionSelection {
    val distribution = Files.createTempDirectory(root, "distribution")
    val manifest = com.google.gson.JsonObject()
    val generation = LobbyDialogueDistributionBinding.generation(manifest)
    val (profile, host) = dialogueProfileFixture(generation)
    val pins =
        LobbyDialogueDistributionBinding.files.mapValues { (role, file) ->
            val path = distribution.resolve(file)
            Files.createDirectories(path.parent)
            Files.write(
                path,
                when (role) {
                    "profile" -> profile
                    "hostCatalog" -> host
                    "scene" -> "{}".toByteArray()
                    else -> role.toByteArray()
                },
            )
            LobbyDialogueDistributionBinding.pin(path, role == "addon")
        }
    val receipt =
        LobbyDialogueDistributionBinding.json(
            mapOf(
                "schemaVersion" to 1,
                "id" to "grounds:lobby-guide",
                "version" to generation,
                "generation" to generation,
                "manifest" to manifest,
                "files" to
                    pins.mapValues { (role, pin) ->
                        pin + ("file" to LobbyDialogueDistributionBinding.files.getValue(role))
                    },
            )
        )
    Files.write(distribution.resolve("dialogue/binding.json"), receipt)
    return LobbyDialogueDistributionSelection(
        distribution.toString(),
        LobbyDialogueDistributionBinding.hash(receipt),
    )
}
