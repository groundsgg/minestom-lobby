package gg.grounds.minestom.lobby.scene

import gg.grounds.minestom.lobby.feature.guide.guideSceneRenderers
import gg.grounds.npc.core.animation.NpcPoseSampler
import gg.grounds.resourcepacks.catalog.GroundsAssetCatalog
import gg.grounds.scene.format.*
import gg.grounds.scene.minestom.SceneAssetRenderContext
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class LicensedNpcBundleTest {
    @TempDir lateinit var directory: Path

    @Test
    fun `chosen models attach their real parts animate and clean up in Minestom`() {
        val assets = GroundsAssetCatalog.catalog
        val body = AssetKey("grounds:npc/townfolk/builder")
        assumeTrue(body in assets.assets, "Licensed model variant not selected")
        net.minestom.server.MinecraftServer.init()
        val scene =
            migrateGroundsQueueNpcScene(
                lobbySceneFixture(assets, Vec3(30.0, 140.0, 30.0), Vec3(32.0, 140.0, 30.0)),
                assets,
            )
        val renderers = guideSceneRenderers(assets)
        for (npc in
            scene.elements.filterIsInstance<Npc>().filter { it.id.value.startsWith("queue-") }) {
            RendererFixture().use { fixture ->
                fixture.player()
                val handle =
                    renderers
                        .rendererFor(npc.body, AssetKind.NPC_BODY)!!
                        .createForTest(
                            SceneAssetRenderContext(
                                fixture.instance,
                                npc.id,
                                null,
                                npc.body,
                                sceneTransform(),
                            )
                        )
                        .toCompletableFuture()
                        .join()
                val displays =
                    fixture.instance.entities.filter {
                        it.entityType == net.minestom.server.entity.EntityType.ITEM_DISPLAY
                    }
                assertTrue(displays.isNotEmpty())
                for (clip in assets.assets.getValue(npc.body).animations) {
                    handle.startAnimation(clip, 0)
                    fixture.instance.tick(0)
                    for (time in listOf(250L, 500L, 1000L, 20000L, 20500L)) {
                        handle.advanceAnimation(time)
                        fixture.instance.tick(0)
                        assertTrue(
                            displays.all {
                                val meta =
                                    it.entityMeta
                                        as
                                        net.minestom.server.entity.metadata.display.ItemDisplayMeta
                                meta.leftRotation.all(Float::isFinite) &&
                                    meta.rightRotation.all(Float::isFinite) &&
                                    meta.scale.length().isFinite()
                            }
                        )
                    }
                }
                handle.close()
                assertTrue(displays.all { it.isRemoved })
            }
        }
    }

    @Test
    fun `the real purchased model archive prepares an animated scene with catalogue exact resources`() {
        val assets = GroundsAssetCatalog.catalog
        val body = AssetKey("grounds:npc/townfolk/builder")
        assumeTrue(body in assets.assets, "Licensed model variant not selected")
        net.minestom.server.MinecraftServer.init()
        val scene =
            migrateGroundsQueueNpcScene(
                lobbySceneFixture(assets, Vec3(30.0, 140.0, 30.0), Vec3(32.0, 140.0, 30.0)),
                assets,
            )
        val expected =
            mapOf(
                "queue-duels" to "guildfolk/forge_master",
                "queue-bedwars-2x1" to "craftmasters/shipman",
                "queue-bedwars-squads" to "craftmasters/shipman",
                "queue-keystone-2x1" to "townfolk/builder",
                "queue-getdown" to "townfolk/ragpicker",
                "queue-survivalgames-solo" to "guildfolk/crystal_prospector",
            )
        for ((id, path) in expected) {
            val npc = scene.elements.filterIsInstance<Npc>().single { it.id.value == id }
            assertEquals(AssetKey("grounds:npc/$path"), npc.body)
            assertEquals(LocalId("idle"), npc.initialAnimation)
            val greeting = npc.bindings.single { it.trigger == SceneTrigger.PROXIMITY_ENTER }
            assertEquals(15000, greeting.cooldownMillis)
            assertEquals(
                LocalId(if (path.startsWith("guildfolk/")) "hello" else "wave"),
                (greeting.actions.single() as StartAnimationAction).animation,
            )
        }
        val encoded = SceneJson.encode(scene) as SceneEncodeResult.Success
        Files.write(directory.resolve("scene.json"), encoded.bytes)
        val prepared =
            LobbySceneLoader()
                .load(
                    gg.grounds.minestom.lobby.world.LoadedLobbyMap(
                        directory,
                        gg.grounds.minestom.lobby.world.LobbyMapSource.Local(directory),
                    )
                )
        assertNotNull(prepared)
        assertNotNull(prepared!!.renderers.rendererFor(body, AssetKind.NPC_BODY))
    }

    @Test
    fun `all fifteen original models and all forty five original clips produce finite poses`() {
        val assets = GroundsAssetCatalog.catalog
        assumeTrue(
            AssetKey("grounds:npc/townfolk/builder") in assets.assets,
            "Licensed model variant not selected",
        )
        val models = GroundsNpcModelSource.load(assets)
        assertEquals(15, models.size)
        var clips = 0
        for ((path, model) in models) {
            clips += model.animations.size
            for ((name, clip) in model.animations) {
                for (fraction in listOf(0.0, 0.25, 0.5, 0.75, 1.0)) {
                    assertTrue(
                        NpcPoseSampler.sample(model, name, clip.lengthSeconds * fraction)
                            .parts
                            .all { pose -> pose.values.all(Double::isFinite) },
                        "$path $name $fraction",
                    )
                }
            }
        }
        assertEquals(45, clips)
    }
}
