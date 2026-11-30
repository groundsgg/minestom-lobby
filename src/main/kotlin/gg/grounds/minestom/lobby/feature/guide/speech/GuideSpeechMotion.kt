package gg.grounds.minestom.lobby.feature.guide.speech

import gg.grounds.npc.minestom.presentation.*
import gg.grounds.npc.minestom.spi.NpcPublicationGuard
import kotlin.math.sin

/** Additive head presentation state, accessed only under GuideSpeechOutput's lease lock. */
internal class GuideSpeechMotion(
    private val output: GuideSpeechOutput,
    private val prepare: ((NpcPublicationGuard) -> NpcPresentationStart?)?,
    private val clock: () -> Long,
) {
    internal class Preparation(val epoch: Long) {
        var handle: NpcPresentationHandle? = null
    }

    private var preparing: NpcPresentationStart? = null
    private var handle: NpcPresentationHandle? = null
    private var published: NpcPresentationHandle? = null
    private var unavailable = false

    fun followSharedHeadLook() {
        optional { handle?.followSharedHeadLook() }
    }

    fun reduce() {
        preparing?.let { optional { it.cancel() } }
        preparing = null
        optional { handle?.followSharedHeadLook() }
        optional { handle?.closeAsync() }
        handle = null
        published = null
    }

    fun animate(epoch: Long) {
        if (prepare != null && handle == null && preparing == null && !unavailable) begin(epoch)
    }

    private fun begin(epoch: Long) {
        val preparation = Preparation(epoch)
        val guard = NpcPublicationGuard { operation ->
            output.publishSpeechMotion(preparation, operation)
        }
        optional {
            val start = prepare?.invoke(guard) ?: return@optional
            preparing = start
            start.ready().whenComplete { result, failure ->
                output.completeSpeechMotionPreparation(preparation, start, result, failure)
            }
        }
    }

    fun isPublished(preparation: Preparation): Boolean =
        preparation.handle != null && published === preparation.handle

    fun clearPreparation(start: NpcPresentationStart) {
        if (preparing === start) preparing = null
    }

    fun unavailable() {
        unavailable = true
    }

    fun closeReady(ready: NpcPresentationHandle) {
        optional { ready.closeAsync() }
    }

    fun publish(preparation: Preparation, ready: NpcPresentationHandle) {
        preparation.handle = ready
        handle = ready
        optional {
            ready.publish().whenComplete { _, error ->
                output.completeSpeechMotionPublication(preparation, ready, error)
            }
        }
    }

    fun owns(ready: NpcPresentationHandle): Boolean = handle === ready

    fun rejectPublication(ready: NpcPresentationHandle) {
        if (handle === ready) handle = null
        if (published === ready) published = null
        optional { ready.closeAsync() }
    }

    fun acceptPublication(ready: NpcPresentationHandle) {
        published = ready
    }

    fun move() {
        val seconds = clock() / 1_000_000_000.0
        optional { handle?.applyHeadLook(2.0 * sin(seconds * 5.0), 1.2 * sin(seconds * 7.0)) }
    }

    fun stop(terminal: Boolean) {
        preparing?.let { optional { it.cancel() } }
        preparing = null
        handle?.let { current ->
            optional { current.followSharedHeadLook() }
            if (terminal || published !== current) {
                optional { current.closeAsync() }
                handle = null
                if (published === current) published = null
            }
        }
        if (terminal) handle = null
    }

    fun fallback() {
        optional { handle?.closeAsync() }
        handle = null
        published = null
        unavailable = false
    }

    private inline fun optional(action: () -> Unit) {
        try {
            action()
        } catch (_: Exception) {
            /* Speech is optional; dialogue admission remains valid. */
        }
    }
}
