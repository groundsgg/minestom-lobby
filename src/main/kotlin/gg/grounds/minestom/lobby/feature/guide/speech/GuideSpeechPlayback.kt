package gg.grounds.minestom.lobby.feature.guide.speech

/**
 * Live speech bookkeeping owned by one output lease. Every operation, including transport
 * callbacks, runs under GuideSpeechOutput's lease lock; this state has no independent publication
 * authority.
 */
internal class GuideSpeechPlayback(
    private val play: (GuideVoice) -> Unit,
    private val silence: (String) -> Unit,
    private val clock: () -> Long,
    private val voiceRandomInt: (IntRange) -> Int,
    private val bank: GuideVoiceBank,
) {
    private var nextSound: Long? = null
    private var activeKey: String? = null
    private var activeEnd: Long? = null
    private val recentTalk = java.util.ArrayDeque<Int>()
    private var greeted = false
    private var farewelled = false
    var speaking = false
        private set

    private var deadline: Long? = null
    private var phaseMood: GuideSpeechMood? = null
    private var frameNanos = 35_000_000L
    private var lastCallback: Long? = null
    private var completedPlan = false
    private var variationSeed = 0
    private val planner = GuideSpeechPlanner(bank)
    private var context: GuideSpeechContext? = null
    private var windows: List<GuideSpeechWindow> = emptyList()
    private var windowIndex = -1
    private var holdUntil: Long? = null
    private var lastRevealed = 0
    private var phaseStalled = false
    private var thoughtPlayed = false
    private var requireFollowingPhrase = false
    private var observedHesitation = false
    private val reservedThought = setOf("end01")

    fun beginContext(value: GuideSpeechContext, mood: GuideSpeechMood?) {
        context = value
        val count = gg.grounds.dialogue.core.text.Graphemes.split(value.text).size
        windows =
            if (
                count == value.total &&
                    value.revealed in 1 until count &&
                    value.timing.graphemeDelayNanos() > 0
            ) {
                GuideSpeechProsody.windows(
                    value.text,
                    value.locale,
                    value.timing.graphemeDelayNanos(),
                    bank.clips.filter { it.kind == "speech" }.minOf { it.playbackNanos(1.035f) },
                    mood == GuideSpeechMood.GREETING,
                    if (mood == GuideSpeechMood.GREETING)
                        bank.clips
                            .filter { it.kind == "greeting" }
                            .minOf { it.playbackNanos(1.035f) } + value.timing.graphemeDelayNanos()
                    else 0L,
                )
            } else emptyList()
    }

    /** Returns true only after processing a fresh successful presentation count. */
    fun reveal(revealed: Int): Boolean {
        val value = context ?: return false
        if (revealed <= lastRevealed || revealed > value.total) return false
        val now = clock()
        val end = deadline ?: return false
        if (end - now <= 0) return false
        lastCallback?.let { previous ->
            val elapsed = now - previous
            if (elapsed > 250_000_000L) phaseStalled = true
            if (elapsed in 1_000_000L..100_000_000L) frameNanos = elapsed
        }
        lastCallback = now
        lastRevealed = revealed
        val delay = value.timing.graphemeDelayNanos()
        val selected =
            windows.indexOfFirst { window ->
                revealed > window.startCount &&
                    revealed <= window.endCount &&
                    value.timing.enteredNanos() + window.endCount * delay - now > 0
            }
        if (selected >= 0 && selected >= windowIndex) {
            val window = windows[selected]
            val nominalStart = value.timing.enteredNanos() + window.startCount * delay
            val windowEnd = value.timing.enteredNanos() + window.endCount * delay
            val availableEnd = if (end - now < windowEnd - now) end else windowEnd
            if (windowIndex != selected) {
                observedHesitation = windowIndex >= 0 && selected == windowIndex + 1
                windowIndex = selected
                completedPlan = false
                requireFollowingPhrase = false
                // Hold only the live boundary. Batched/skipped windows never queue older
                // pauses.
                val observedStart = if (nominalStart - now > 0) nominalStart else now
                val pause =
                    if (
                        !phaseStalled &&
                            selected == windows.lastIndex &&
                            window.pauseNanos == 240_000_000L
                    )
                        shortTailPause(now, observedStart, availableEnd, window.pauseNanos)
                    else window.pauseNanos
                holdUntil = if (window.startCount == 0) nominalStart else observedStart + pause
            }
            val ready = holdUntil?.let { now - it >= 0 } ?: true
            if (
                !phaseStalled &&
                    !completedPlan &&
                    ready &&
                    (nextSound == null || now - nextSound!! >= 0)
            ) {
                val initial =
                    selected == 0 &&
                        activeEnd == null &&
                        now - value.timing.enteredNanos() - delay in 0..200_000_000L
                val cue =
                    when {
                        initial && phaseMood == GuideSpeechMood.GREETING && !greeted -> phaseMood
                        initial && phaseMood == GuideSpeechMood.FAREWELL && !farewelled -> phaseMood
                        else -> null
                    }
                val prefixOnTime = now - nominalStart - window.pauseNanos <= 200_000_000L
                val allowThought =
                    !thoughtPlayed &&
                        phaseMood == null &&
                        prefixOnTime &&
                        ((initial && value.node == "games") ||
                            (selected > 0 && window.hesitation && observedHesitation))
                val thought = bank.clips.firstOrNull { it.name == "end01" && it.kind == "ending" }
                var voice: GuideVoice? = null
                var isThought = false
                var plan = emptyList<PlannedGuideVoice>()
                if (allowThought && thought != null) {
                    val duration = thought.playbackNanos(1f)
                    val following =
                        planner.plan(
                            now + duration + 100_000_000L,
                            availableEnd,
                            frameNanos,
                            recentTalk.toList(),
                            null,
                            variationSeed,
                            { candidate -> candidate.key.contains("/speech/") },
                            reservedThought,
                        )
                    if (following.firstOrNull()?.voice?.key?.contains("/speech/") == true) {
                        voice = GuideVoice(thought.key, 1f, 1f, duration)
                        isThought = true
                    }
                }
                if (voice == null) {
                    plan =
                        planner.plan(
                            now,
                            availableEnd,
                            frameNanos,
                            recentTalk.toList(),
                            cue,
                            variationSeed,
                            if (requireFollowingPhrase)
                                ({ candidate -> candidate.key.contains("/speech/") })
                            else null,
                            reservedThought,
                        )
                    voice = plan.firstOrNull()?.voice
                }
                if (voice == null) completedPlan = true
                else if (
                    voice.durationNanos <= availableEnd - now - GuideSpeechPlanner.END_GUARD_NANOS
                ) {
                    stopVoice()
                    val played =
                        try {
                            play(voice.copy(volumeScale = voiceDraw(900..1000) / 1000f))
                            true
                        } catch (_: Exception) {
                            false
                        }
                    if (played) {
                        activeKey = voice.key
                        activeEnd = now + voice.durationNanos
                        nextSound = activeEnd!! + 40_000_000L
                        if (isThought) thoughtPlayed = true
                        requireFollowingPhrase = isThought
                        if (cue == GuideSpeechMood.GREETING) greeted = true
                        if (cue == GuideSpeechMood.FAREWELL) farewelled = true
                        val index = bank.clips.indexOfFirst { it.key == voice.key }
                        if (bank.clips[index].kind == "speech") {
                            recentTalk.addLast(index)
                            if (recentTalk.size > 2) recentTalk.removeFirst()
                        }
                        completedPlan = !isThought && plan.size == 1
                    } else completedPlan = true
                }
            }
        }
        // Deliberate silence releases additive movement without stopping a complete live clip.
        speaking = activeEnd?.let { it - now > 0 } == true
        return true
    }

    /** Keep the sentence pause unless only a shorter pause admits a complete final clip. */
    private fun shortTailPause(now: Long, observedStart: Long, end: Long, original: Long): Long {
        val frame = frameNanos.coerceIn(1_000_000L, 100_000_000L)
        for (pause in original downTo 120_000_000L step 20_000_000L) {
            val offset = maxOf(observedStart - now + pause, nextSound?.let { it - now } ?: 0L, 0L)
            val onset = now + ((offset + frame - 1) / frame) * frame
            if (
                planner
                    .plan(
                        onset,
                        end,
                        frame,
                        recentTalk.toList(),
                        null,
                        variationSeed,
                        excludedNames = reservedThought,
                    )
                    .isNotEmpty()
            )
                return pause
        }
        return original
    }

    fun beginPhase(endNanos: Long, graphemeDelayNanos: Long, mood: GuideSpeechMood?) {
        deadline = endNanos
        frameNanos = maxOf(graphemeDelayNanos, 50_000_000L)
        phaseMood = mood
        variationSeed = voiceDraw(0..Int.MAX_VALUE)
        completedPlan = false
    }

    fun stop() {
        speaking = false
        context = null
        windows = emptyList()
        windowIndex = -1
        holdUntil = null
        lastRevealed = 0
        phaseStalled = false
        requireFollowingPhrase = false
        observedHesitation = false
        nextSound = null
        activeEnd = null
        deadline = null
        phaseMood = null
        lastCallback = null
        completedPlan = false
        stopVoice()
    }

    private fun voiceDraw(range: IntRange): Int =
        voiceRandomInt(range).also {
            require(it in range) { "Guide voice draw must stay within its requested bounds" }
        }

    private fun stopVoice() {
        activeKey?.let { key -> optional { silence(key) } }
        activeKey = null
    }

    private inline fun optional(action: () -> Unit) {
        try {
            action()
        } catch (_: Exception) {
            /* Speech is optional; dialogue admission remains valid. */
        }
    }
}
