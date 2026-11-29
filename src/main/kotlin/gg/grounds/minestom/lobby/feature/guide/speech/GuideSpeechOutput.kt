package gg.grounds.minestom.lobby.feature.guide.speech

import gg.grounds.npc.minestom.presentation.*
import gg.grounds.npc.minestom.spi.NpcPublicationGuard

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
    prepare: (NpcPublicationGuard) -> NpcPresentationStart?,
    play: (GuideVoice) -> Unit,
    silence: (String) -> Unit,
    clock: () -> Long = System::nanoTime,
    private val randomInt: (IntRange) -> Int = { it.random() },
    voiceRandomInt: (IntRange) -> Int = { it.random() },
    bank: GuideVoiceBank,
) : AutoCloseable {
    private val lock = Any()
    private var closed = false
    private var epoch = 0L
    private val playback = GuideSpeechPlayback(play, silence, clock, voiceRandomInt, bank)
    private val motion = GuideSpeechMotion(this, prepare, clock)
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
            motion.followSharedHeadLook()
            return
        }
        if (reducedMotion()) {
            epoch++
            motion.reduce()
            return
        }
        motion.animate(epoch)
        moveSpeechMotion()
    }

    internal fun publishSpeechMotion(
        preparation: GuideSpeechMotion.Preparation,
        operation: Runnable,
    ): Boolean =
        synchronized(lock) {
            val activeLease = motion.isPublished(preparation)
            if (
                closed ||
                    !valid() ||
                    reducedMotion() ||
                    (!activeLease && (!speaking || preparation.epoch != epoch))
            )
                false
            else {
                operation.run()
                true
            }
        }

    internal fun completeSpeechMotionPreparation(
        preparation: GuideSpeechMotion.Preparation,
        start: NpcPresentationStart,
        result: NpcPresentationResult?,
        failure: Throwable?,
    ) =
        synchronized(lock) {
            motion.clearPreparation(start)
            val ready = (result as? NpcPresentationResult.Ready)?.handle
            if (ready == null) {
                if (
                    preparation.epoch == epoch &&
                        !closed &&
                        (failure != null || result is NpcPresentationResult.Rejected)
                )
                    motion.unavailable()
            } else if (
                closed || preparation.epoch != epoch || !speaking || !valid() || reducedMotion()
            ) {
                motion.closeReady(ready)
            } else {
                motion.publish(preparation, ready)
            }
        }

    internal fun completeSpeechMotionPublication(
        preparation: GuideSpeechMotion.Preparation,
        ready: NpcPresentationHandle,
        error: Throwable?,
    ) =
        synchronized(lock) {
            if (
                error != null ||
                    closed ||
                    !motion.owns(ready) ||
                    !speaking ||
                    preparation.epoch != epoch ||
                    !valid() ||
                    reducedMotion()
            ) {
                motion.rejectPublication(ready)
            } else {
                motion.acceptPublication(ready)
                moveSpeechMotion()
            }
        }

    private fun moveSpeechMotion() {
        if (!speaking || closed || !valid() || reducedMotion()) return
        motion.move()
    }

    fun stop(terminal: Boolean) =
        synchronized(lock) {
            if (closed) return@synchronized
            epoch++
            playback.stop()
            motion.stop(terminal)
            if (terminal) closed = true
        }

    fun fallback() =
        synchronized(lock) {
            stop(false)
            motion.fallback()
        }

    override fun close() = stop(true)
}
