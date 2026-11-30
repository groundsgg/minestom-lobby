package gg.grounds.minestom.lobby.feature.guide.speech

import java.time.Duration
import java.util.UUID

internal data class GuideRecordedVisit(val session: UUID, val nodeVisitId: Long, val nodeId: String)

/** One viewer's fixed recording; timer callbacks cannot affect a different message visit. */
internal class GuideRecordedSpeechOutput(
    private val valid: () -> Boolean,
    private val play: (GuideUtterance) -> Unit,
    private val silence: (String) -> Unit,
    private val schedule: (Duration, Runnable) -> AutoCloseable,
) : AutoCloseable {
    private val lock = Any()
    private var closed = false
    private var generation = 0L
    private var seen: GuideRecordedVisit? = null
    private var active: Pair<GuideRecordedVisit, GuideUtterance>? = null
    private var pending: AutoCloseable? = null

    val isSpeaking: Boolean
        get() = synchronized(lock) { active != null }

    fun start(visit: GuideRecordedVisit, utterance: GuideUtterance) =
        synchronized(lock) {
            if (closed || !valid() || seen == visit) return@synchronized
            if (
                seen?.session == visit.session && visit.nodeVisitId < checkNotNull(seen).nodeVisitId
            )
                return@synchronized
            halt()
            seen = visit
            active = visit to utterance
            val expected = generation
            try {
                play(utterance)
                val timer =
                    schedule(
                        Duration.ofNanos(utterance.durationNanos),
                        Runnable {
                            synchronized(lock) {
                                if (generation == expected && active?.first == visit) {
                                    // The non-looping client sound ends naturally; do not truncate
                                    // its tail.
                                    active = null
                                    pending = null
                                }
                            }
                        },
                    )
                if (active == null || generation != expected) timer.close() else pending = timer
            } catch (_: RuntimeException) {
                halt()
            }
        }

    fun stop(visit: GuideRecordedVisit) = synchronized(lock) { if (active?.first == visit) halt() }

    fun stopCurrent() = synchronized(lock) { halt() }

    private fun halt() {
        generation++
        val timer = pending
        pending = null
        try {
            timer?.close()
        } catch (_: RuntimeException) {}
        val sound = active
        active = null
        if (sound != null) {
            try {
                silence(sound.second.soundKey)
            } catch (_: RuntimeException) {}
        }
    }

    override fun close() =
        synchronized(lock) {
            if (!closed) {
                closed = true
                halt()
            }
        }
}
