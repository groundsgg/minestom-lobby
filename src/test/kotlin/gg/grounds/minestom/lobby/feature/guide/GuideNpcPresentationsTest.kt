package gg.grounds.minestom.lobby.feature.guide

import gg.grounds.minestom.lobby.scene.RendererFixture
import gg.grounds.minestom.lobby.scene.guideKey
import gg.grounds.minestom.lobby.scene.sceneTransform
import gg.grounds.npc.minestom.presentation.*
import gg.grounds.scene.format.*
import gg.grounds.scene.minestom.*
import gg.grounds.scene.npc.minestom.PersonalNpcRenderedAssetHandle
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import net.minestom.server.MinecraftServer
import net.minestom.server.entity.Player
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class GuideNpcPresentationsTest {
    @Test
    fun `only exact guide root captures capability and lifetime owns private cleanup`() {
        RendererFixture().use { fixture ->
            val base = fixture.create().get()
            val players = mutableListOf<Player>()
            var cancelled = 0
            val pending = CompletableFuture<NpcPresentationResult>()
            val personal =
                object : PersonalNpcRenderedAssetHandle, RenderedAssetHandle by base {
                    override fun preparePresentation(
                        options: NpcPresentationOptions
                    ): NpcPresentationStart {
                        players += options.player
                        return object : NpcPresentationStart {
                            override fun ready() = pending

                            override fun cancel() =
                                CompletableFuture.completedFuture<Void>(null).also { cancelled++ }
                        }
                    }
                }
            val delivery = CompletableFuture<RenderedAssetHandle>()
            val registry = GuideNpcPresentations()
            val factory =
                registry
                    .renderers(
                        SceneAssetRendererRegistry { _, _ ->
                            object : ScopedSceneAssetRendererFactory {
                                override fun create(context: SceneAssetRenderContext) =
                                    error("Scoped factory required")

                                override fun createScoped(
                                    context: SceneAssetRenderContext,
                                    lifetime: SceneRendererLifetime,
                                ) = delivery
                            }
                        }
                    )
                    .rendererFor(guideKey, AssetKind.NPC_BODY) as ScopedSceneAssetRendererFactory
            val a = fixture.player()
            val b = fixture.player()
            val options = NpcPresentationOptions.builder(a).build()
            for ((id, part) in listOf("other" to null, "spawn-guide" to LocalId("part"))) {
                factory.createScoped(
                    SceneAssetRenderContext(
                        fixture.instance,
                        LocalId(id),
                        part,
                        guideKey,
                        sceneTransform(),
                    ),
                    Lifetime(),
                )
            }
            delivery.complete(personal)
            assertNull(registry.prepare(LocalId("spawn-guide"), options))
            val lifetime = Lifetime()
            factory
                .createScoped(
                    SceneAssetRenderContext(
                        fixture.instance,
                        LocalId("spawn-guide"),
                        null,
                        guideKey,
                        sceneTransform(),
                    ),
                    lifetime,
                )
                .toCompletableFuture()
                .get()
            assertNotNull(registry.prepare(LocalId("spawn-guide"), options))
            assertNotNull(
                registry.prepare(LocalId("spawn-guide"), NpcPresentationOptions.builder(b).build())
            )
            assertSame(a, players[0])
            assertSame(b, players[1])
            lifetime.invalidate()
            lifetime.cleanup!!.toCompletableFuture().get()
            assertEquals(2, cancelled)
            assertNull(registry.prepare(LocalId("spawn-guide"), options))
        }
    }

    @Test
    fun `late renderer delivery after invalidation cannot register a guide`() {
        RendererFixture().use { fixture ->
            val registry = GuideNpcPresentations()
            val delivery = CompletableFuture<RenderedAssetHandle>()
            val lifetime = Lifetime()
            val base = fixture.create().get()
            val personal =
                object : PersonalNpcRenderedAssetHandle, RenderedAssetHandle by base {
                    override fun preparePresentation(
                        options: NpcPresentationOptions
                    ): NpcPresentationStart = error("Stale renderer used")
                }
            val factory =
                registry
                    .renderers(
                        SceneAssetRendererRegistry { _, _ ->
                            object : ScopedSceneAssetRendererFactory {
                                override fun create(context: SceneAssetRenderContext) = delivery

                                override fun createScoped(
                                    context: SceneAssetRenderContext,
                                    lifetime: SceneRendererLifetime,
                                ) = delivery
                            }
                        }
                    )
                    .rendererFor(guideKey, AssetKind.NPC_BODY) as ScopedSceneAssetRendererFactory
            factory.createScoped(
                SceneAssetRenderContext(
                    fixture.instance,
                    LocalId("spawn-guide"),
                    null,
                    guideKey,
                    sceneTransform(),
                ),
                lifetime,
            )
            lifetime.invalidate()
            delivery.complete(personal)
            assertNull(
                registry.prepare(
                    LocalId("spawn-guide"),
                    NpcPresentationOptions.builder(fixture.player()).build(),
                )
            )
            assertTrue(lifetime.cleanup!!.toCompletableFuture().isDone)
        }
    }

    @Test
    fun `two guide bindings select exact parents and old invalidation preserves current generations`() {
        RendererFixture().use { fixture ->
            val first = LocalId("first-guide")
            val second = LocalId("second-guide")
            val registry = GuideNpcPresentations(setOf(first, second))
            val base = fixture.create().get()
            val requested = mutableListOf<String>()
            var generation = "old"
            val factory =
                registry
                    .renderers(
                        SceneAssetRendererRegistry { _, _ ->
                            object : ScopedSceneAssetRendererFactory {
                                override fun create(context: SceneAssetRenderContext) =
                                    error("Scope required")

                                override fun createScoped(
                                    context: SceneAssetRenderContext,
                                    lifetime: SceneRendererLifetime,
                                ): CompletionStage<RenderedAssetHandle> {
                                    val name = context.elementId.value + ":" + generation
                                    return CompletableFuture.completedFuture(
                                        object :
                                            PersonalNpcRenderedAssetHandle,
                                            RenderedAssetHandle by base {
                                            override fun preparePresentation(
                                                options: NpcPresentationOptions
                                            ): NpcPresentationStart {
                                                requested += name
                                                return object : NpcPresentationStart {
                                                    override fun ready() =
                                                        CompletableFuture<NpcPresentationResult>()

                                                    override fun cancel() =
                                                        CompletableFuture.completedFuture<Void>(
                                                            null
                                                        )
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    )
                    .rendererFor(guideKey, AssetKind.NPC_BODY) as ScopedSceneAssetRendererFactory
            fun capture(id: LocalId, lifetime: Lifetime) =
                factory
                    .createScoped(
                        SceneAssetRenderContext(
                            fixture.instance,
                            id,
                            null,
                            guideKey,
                            sceneTransform(),
                        ),
                        lifetime,
                    )
                    .toCompletableFuture()
                    .get()
            val old = Lifetime()
            val current = Lifetime()
            val other = Lifetime()
            capture(first, old)
            generation = "current"
            capture(first, current)
            capture(second, other)
            old.invalidate()
            val options = NpcPresentationOptions.builder(fixture.player()).build()
            assertNotNull(registry.prepare(first, options))
            assertNotNull(registry.prepare(second, options))
            assertEquals(listOf("first-guide:current", "second-guide:current"), requested)
            current.invalidate()
            assertNull(registry.prepare(first, options))
            assertNotNull(registry.prepare(second, options))
            assertEquals("second-guide:current", requested.last())
            other.invalidate()
        }
    }

    private class Lifetime : SceneRendererLifetime {
        var current = true
        val callbacks = mutableListOf<Runnable>()
        var cleanup: CompletionStage<Void>? = null

        override fun isCurrent() = current

        override fun runIfCurrent(operation: Runnable): Boolean {
            if (!current) return false
            operation.run()
            return true
        }

        override fun onInvalidated(callback: Runnable): AutoCloseable {
            if (current) callbacks.add(callback) else callback.run()
            return AutoCloseable {}
        }

        override fun reportFailure(failure: Throwable) = throw AssertionError(failure)

        override fun trackCleanup(cleanup: CompletionStage<Void>) {
            this.cleanup = cleanup
        }

        fun invalidate() {
            current = false
            callbacks.toList().forEach(Runnable::run)
        }
    }

    companion object {
        @BeforeAll
        @JvmStatic
        fun init() {
            MinecraftServer.init()
        }
    }
}
