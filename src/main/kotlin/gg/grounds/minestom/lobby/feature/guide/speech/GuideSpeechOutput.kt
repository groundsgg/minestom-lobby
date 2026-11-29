package gg.grounds.minestom.lobby.feature.guide.speech

import gg.grounds.npc.minestom.presentation.*
import gg.grounds.npc.minestom.spi.NpcPublicationGuard
import kotlin.math.sin

internal enum class GuideSpeechMood {
    GREETING,
    FAREWELL,
}

internal data class GuideVoice(
    val key: String,
    val pitch: Float,
    val volumeScale: Float,
    val durationNanos: Long,
)

/** One speech lease owns only a concrete viewer's optional sound and additive head channel. */
internal class GuideSpeechOutput(
    private val valid: () -> Boolean,
    private val reducedMotion: () -> Boolean,
    private val prepare: (NpcPublicationGuard) -> NpcPresentationStart?,
    play: (GuideVoice) -> Unit,
    silence: (String) -> Unit,
    private val clock: () -> Long = System::nanoTime,
    private val randomInt: (IntRange) -> Int = { it.random() },
    voiceRandomInt: (IntRange) -> Int = { it.random() },
    bank: GuideVoiceBank,
) : AutoCloseable {
    private val lock = Any()
    private var closed = false
    private var epoch = 0L
    private var preparing: NpcPresentationStart? = null
    private var handle: NpcPresentationHandle? = null
    private var published: NpcPresentationHandle? = null
    private var unavailable = false
    private val playback = GuideSpeechPlayback(play, silence, clock, voiceRandomInt, bank)
    private val speaking: Boolean
        get() = playback.speaking

    fun beginSpeech(value: GuideSpeechContext, mood: GuideSpeechMood? = null) =
        synchronized(lock) {
            beginSpeech(value.timing.endNanos(), value.timing.graphemeDelayNanos(), mood)
            if (closed || !valid()) return@synchronized
            playback.beginContext(value, mood)
        }

    /** Common reset/init retained privately after retiring the primitive caller surface. */
    private fun beginSpeech(endNanos: Long, graphemeDelayNanos: Long, mood: GuideSpeechMood?) =
        withCurrentLease {
            stop(false)
            playback.beginPhase(endNanos, graphemeDelayNanos, mood)
        }

    /** Fresh successful presentation counts are authoritative. */
    fun reveal(@Suppress("UNUSED_PARAMETER") text: String, revealed: Int) = withCurrentLease {
        if (playback.reveal(revealed)) animate()
    }

    private inline fun withCurrentLease(operation: () -> Unit) =
        synchronized(lock) { if (!closed && valid()) operation() }

    private fun animate() {
        if (!speaking) {
            optional { handle?.followSharedHeadLook() }
            return
        }
        if (reducedMotion()) {
            epoch++
            preparing?.let { optional { it.cancel() } }
            preparing = null
            optional { handle?.followSharedHeadLook() }
            optional { handle?.closeAsync() }
            handle = null
            published = null
            return
        }
        if (handle == null && preparing == null && !unavailable) begin()
        move()
    }

    private fun begin() {
        val expected = epoch
        var preparedHandle: NpcPresentationHandle? = null
        val guard = NpcPublicationGuard { operation ->
            synchronized(lock) {
                val activeLease = preparedHandle != null && published === preparedHandle
                if (
                    closed ||
                        !valid() ||
                        reducedMotion() ||
                        (!activeLease && (!speaking || expected != epoch))
                )
                    false
                else {
                    operation.run()
                    true
                }
            }
        }
        optional {
            val start = prepare(guard) ?: return@optional
            preparing = start
            start.ready().whenComplete { result, failure ->
                synchronized(lock) {
                    if (preparing === start) preparing = null
                    val ready = (result as? NpcPresentationResult.Ready)?.handle
                    if (ready == null) {
                        if (
                            expected == epoch &&
                                !closed &&
                                (failure != null || result is NpcPresentationResult.Rejected)
                        )
                            unavailable = true
                    } else if (
                        closed || expected != epoch || !speaking || !valid() || reducedMotion()
                    ) {
                        optional { ready.closeAsync() }
                    } else {
                        preparedHandle = ready
                        handle = ready
                        optional {
                            ready.publish().whenComplete { _, error ->
                                synchronized(lock) {
                                    if (
                                        error != null ||
                                            closed ||
                                            handle !== ready ||
                                            !speaking ||
                                            expected != epoch ||
                                            !valid() ||
                                            reducedMotion()
                                    ) {
                                        if (handle === ready) handle = null
                                        if (published === ready) published = null
                                        optional { ready.closeAsync() }
                                    } else {
                                        published = ready
                                        move()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun move() {
        if (!speaking || closed || !valid() || reducedMotion()) return
        val seconds = clock() / 1_000_000_000.0
        optional { handle?.applyHeadLook(2.0 * sin(seconds * 5.0), 1.2 * sin(seconds * 7.0)) }
    }

    fun stop(terminal: Boolean) =
        synchronized(lock) {
            if (closed) return@synchronized
            epoch++
            playback.stop()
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
            if (terminal) {
                handle = null
                closed = true
            }
        }

    fun fallback() =
        synchronized(lock) {
            stop(false)
            optional { handle?.closeAsync() }
            handle = null
            published = null
            unavailable = false
        }

    override fun close() = stop(true)

    private inline fun optional(action: () -> Unit) {
        try {
            action()
        } catch (_: Exception) {
            /* Speech is optional; dialogue admission remains valid. */
        }
    }
}
