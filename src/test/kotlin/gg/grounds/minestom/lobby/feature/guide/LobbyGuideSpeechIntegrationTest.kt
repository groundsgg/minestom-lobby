package gg.grounds.minestom.lobby.feature.guide

import gg.grounds.minestom.lobby.feature.dialogue.DialoguePackReadiness
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogueBinding
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogues
import gg.grounds.minestom.lobby.feature.dialogue.StageDialogueAssets
import gg.grounds.minestom.lobby.scene.RendererFixture
import gg.grounds.minestom.lobby.scene.TestPlayer
import gg.grounds.minestom.lobby.scene.createForTest
import gg.grounds.minestom.lobby.scene.decodeNpcModel
import gg.grounds.minestom.lobby.scene.sceneTransform
import gg.grounds.scene.format.*
import gg.grounds.scene.minestom.*
import java.util.concurrent.CompletionStage
import java.util.concurrent.TimeUnit
import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.play.EntitySoundEffectPacket
import net.minestom.server.network.packet.server.play.SoundEffectPacket
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class LobbyGuideSpeechIntegrationTest {
    @Test
    fun `real Guide admits NPC presentation and closes without generic typing`() {
        RendererFixture().use { fixture ->
            val player = fixture.player(Pos(0.0, 0.0, 2.0))
            val neighbor = fixture.player(Pos(1.0, 0.0, 2.0))
            val identity = SceneRuntimeIdentity(SceneId("test:guide-speech"), "lobby/mainlobby", 19)
            val assets = StageDialogueAssets.load()
            val owner =
                LobbyDialogues(
                    fixture.instance,
                    identity,
                    listOf(
                        LobbyDialogueBinding(
                            LocalId("spawn-guide"),
                            Pos.ZERO,
                            LobbyGuideContent.DIALOGUE_ID,
                            LobbyGuideContent.SPEAKER_ROLE,
                        )
                    ),
                    assets = assets,
                    proxyPackEnabled = true,
                    reducedMotion = { true },
                    locale = { "en" },
                    observeLocale = { _, _ -> AutoCloseable {} },
                )
            fun sounds(target: TestPlayer) =
                target.connection.packets.mapNotNull {
                    when (it) {
                        is EntitySoundEffectPacket -> it.soundEvent().key().asString()
                        is SoundEffectPacket -> it.soundEvent().key().asString()
                        else -> null
                    }
                }
            val context =
                SceneActionContext(
                    identity,
                    player,
                    LocalId("spawn-guide"),
                    SceneTrigger.RIGHT_CLICK,
                    SceneHand.MAIN,
                    System.nanoTime(),
                    emptyMap(),
                    SceneViewerVisualState(),
                )
            try {
                owner.confirmPack(player, DialoguePackReadiness.State(1, true, assets.pin))
                val starting =
                    owner.start(
                        context,
                        LobbyGuideContent.DIALOGUE_ID,
                        LobbyGuideContent.SPEAKER_ROLE,
                    )
                await(starting, fixture.instance)
                tickUntil(fixture.instance) {
                    owner.presentation(player)?.effectiveSurface == "npc"
                }
                assertFalse(sounds(player).any { it.contains("typing") }, sounds(player).toString())
                assertFalse(sounds(neighbor).any { it.startsWith("dialogue:guide/") })
                await(owner.closeAsync(), fixture.instance)
                val spoken = sounds(player).count { it.startsWith("dialogue:guide/") }
                repeat(20) { fixture.instance.tick(0) }
                assertEquals(spoken, sounds(player).count { it.startsWith("dialogue:guide/") })
            } finally {
                await(owner.closeAsync(), fixture.instance)
            }
        }
    }

    @Test
    fun `voiced Guide keeps the shared scene model and entity ids for both viewers`() {
        val key = AssetKey("test:guide-continuity")
        val model =
            decodeNpcModel(
                """{"schemaVersion":1,"asset":"test:guide-continuity","bounds":{"center":[0,1,0],"size":[1,2,1]},"bones":[{"id":"head","parent":null,"origin":[0,1.5,0],"rotation":[0,0,0]}],"parts":[{"bone":"head","model":"grounds:npc_parts/test/cube","center":[0,1.8,0],"pivot":[0,1.8,0],"rotation":[0,0,0]}],"animations":{"idle":{"loop":"loop","length":1,"tracks":{}}},"sounds":{}}"""
            )
        val catalogue =
            AssetCatalog(
                CatalogId("test:assets"),
                "1",
                CatalogVersionRange(CatalogId("test:pack"), "1", "1"),
                mapOf(
                    key to
                        AssetDefinition(
                            key,
                            AssetKind.NPC_BODY,
                            setOf(LocalId("idle")),
                            LocalBounds(Vec3(0.0, 1.0, 0.0), Vec3(1.0, 2.0, 1.0)),
                            emptyMap(),
                        )
                ),
            )
        RendererFixture().use { fixture ->
            val player = fixture.player(Pos(0.0, 0.0, 2.0))
            val neighbor = fixture.player(Pos(1.0, 0.0, 2.0))
            val station = LocalId("spawn-guide")
            val identity =
                SceneRuntimeIdentity(SceneId("test:guide-continuity"), "lobby/mainlobby", 19)
            val assets = StageDialogueAssets.load()
            val owner =
                LobbyDialogues(
                    fixture.instance,
                    identity,
                    listOf(
                        LobbyDialogueBinding(
                            station,
                            Pos.ZERO,
                            LobbyGuideContent.DIALOGUE_ID,
                            "guide",
                        )
                    ),
                    assets = assets,
                    proxyPackEnabled = true,
                    locale = { "en" },
                    observeLocale = { _, _ -> AutoCloseable {} },
                )
            val factory =
                owner
                    .captureGuideRenderers(guideSceneRenderers(catalogue, mapOf(key to model)))
                    .rendererFor(key, AssetKind.NPC_BODY)!!
            val sceneHandle =
                factory
                    .createForTest(
                        SceneAssetRenderContext(
                            fixture.instance,
                            station,
                            null,
                            key,
                            sceneTransform(),
                        )
                    )
                    .toCompletableFuture()
                    .join()
            val shared =
                fixture.instance.entities.single {
                    it.entityType == net.minestom.server.entity.EntityType.ITEM_DISPLAY
                }
            fun voices(target: TestPlayer) =
                target.connection.packets.filterIsInstance<SoundEffectPacket>().count {
                    it.soundEvent().key().asString().startsWith("dialogue:guide/")
                }
            fun assertShared() {
                assertEquals(
                    setOf(shared.entityId),
                    fixture.instance.entities
                        .filter {
                            it.entityType == net.minestom.server.entity.EntityType.ITEM_DISPLAY
                        }
                        .map { it.entityId }
                        .toSet(),
                    "Speaking must preserve the scene model entity instead of creating a private replacement",
                )
                assertTrue(player in shared.viewers)
                assertTrue(neighbor in shared.viewers)
                for (viewer in listOf(player, neighbor)) {
                    assertTrue(viewer.connection.spawns(shared.entityId).isEmpty())
                    assertFalse(
                        viewer.connection.packets
                            .filterIsInstance<
                                net.minestom.server.network.packet.server.play.DestroyEntitiesPacket
                            >()
                            .any { shared.entityId in it.entityIds() }
                    )
                }
            }
            try {
                tickUntil(fixture.instance) {
                    player in shared.viewers && neighbor in shared.viewers
                }
                player.connection.packets.clear()
                neighbor.connection.packets.clear()
                owner.confirmPack(player, DialoguePackReadiness.State(1, true, assets.pin))
                assertEquals(
                    SceneActionResult.Success,
                    await(
                        owner.start(
                            SceneActionContext(
                                identity,
                                player,
                                station,
                                SceneTrigger.RIGHT_CLICK,
                                SceneHand.MAIN,
                                System.nanoTime(),
                                emptyMap(),
                                SceneViewerVisualState(),
                            ),
                            LobbyGuideContent.DIALOGUE_ID,
                            "guide",
                        ),
                        fixture.instance,
                    ),
                )
                tickUntil(fixture.instance) { voices(player) > 0 }
                repeat(10) {
                    fixture.instance.tick(0)
                    MinecraftServer.getSchedulerManager().processTick()
                }
                assertShared()
                assertEquals(0, voices(neighbor))
                assertFalse(
                    player.connection.packets.filterIsInstance<SoundEffectPacket>().any {
                        it.soundEvent().key().asString().contains("typing")
                    }
                )
                await(owner.closeAsync(), fixture.instance)
                assertShared()
            } finally {
                await(owner.closeAsync(), fixture.instance)
                await((sceneHandle as AsyncRenderedAssetHandle).closeAsync(), fixture.instance)
            }
        }
    }

    private fun tickUntil(instance: Instance, predicate: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!predicate() && System.nanoTime() < deadline) {
            instance.tick(0)
            MinecraftServer.getSchedulerManager().processTick()
            Thread.yield()
        }
        assertTrue(predicate())
    }

    private fun <T> await(stage: CompletionStage<T>, instance: Instance): T {
        val result = stage.toCompletableFuture()
        tickUntil(instance) { result.isDone }
        return result.get(1, TimeUnit.SECONDS)
    }

    companion object {
        @BeforeAll
        @JvmStatic
        fun init() {
            MinecraftServer.init()
        }
    }
}
