package gg.grounds.minestom.lobby.feature.dialogue

import gg.grounds.cinematic.core.Vec3
import gg.grounds.cinematic.dialogue.DialoguePanel
import gg.grounds.cinematic.dialogue.DialoguePrompt
import gg.grounds.dialogue.core.definition.DialogueBuilder
import gg.grounds.dialogue.core.definition.DialogueDefinition
import gg.grounds.dialogue.core.port.OutcomeSink
import gg.grounds.dialogue.core.runtime.*
import gg.grounds.dialogue.core.text.*
import gg.grounds.dialogue.core.validation.*
import gg.grounds.dialogue.minestom.*
import gg.grounds.dialogue.minestom.channel.LocalOutputChannels
import gg.grounds.dialogue.minestom.input.InputProfile
import gg.grounds.dialogue.minestom.input.SlotCursor
import gg.grounds.dialogue.presentation.UiLabelSource
import gg.grounds.minestom.lobby.integration.LobbyMessage
import gg.grounds.minestom.lobby.integration.LobbyMessages
import gg.grounds.minigame.minestom.SidebarLocale
import java.time.Duration
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CompletableFuture
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.Player
import net.minestom.server.network.packet.server.play.PlayerInfoUpdatePacket

/**
 * One native dialogue host per scene. The camera owns post effects and the timeline owns expiry.
 */
internal class CinematicDialogues(
    private val hotbarFont: Boolean,
    private val owner: LobbyDialogues? = null,
) : AutoCloseable {
    private val host =
        MinestomDialogueHost(
            MinestomDialogueOptions(
                RuntimeOptions.Budgets(
                    Duration.ofSeconds(2),
                    Duration.ofSeconds(5),
                    Duration.ofSeconds(10),
                    Duration.ofSeconds(30),
                ),
                assets.profile,
                assets,
                LocalOutputChannels(
                    { player, bar ->
                        if (player.isOnline)
                            player.sendActionBar(if (hotbarFont) lower(bar) else bar)
                        CompletableFuture.completedFuture(null)
                    },
                    false,
                    { _, _ -> CompletableFuture.completedFuture(null) },
                ),
                UiLabelSource { request ->
                    val key =
                        when (request.phase) {
                            DialogueView.HintPhase.REVEAL -> LobbyMessage.CINEMATIC_REVEAL
                            DialogueView.HintPhase.CHOOSE -> LobbyMessage.CINEMATIC_CHOOSE
                            DialogueView.HintPhase.CONTINUE -> LobbyMessage.CINEMATIC_CONTINUE
                            else -> LobbyMessage.CINEMATIC_SKIP
                        }
                    UiLabelSource.UiLabels(
                        label(key, Locale.forLanguageTag(request.localeTag)),
                        "",
                        emptyMap(),
                    )
                },
                Duration.ofMillis(600),
            ),
            LobbyDialogues.defaultTheme(),
        )

    fun confirmPack(player: Player, state: DialoguePackReadiness.State) {
        host.confirmProxyPack(player, 0, state.pin, state.revision, state.ready)
    }

    override fun close() {
        host.closeAsync()
    }

    /**
     * The SDK owns layout, widgets and sounds. Use the same glyphs with a lower baseline only here.
     */
    private fun lower(component: Component): Component {
        val font = component.font()
        val part =
            if (font != null && font.namespace() == "dialogue" && font.value().startsWith("hud_"))
                component.font(Key.key("grounds", "cinematic/" + font.value()))
            else component
        return if (part.children().isEmpty()) part else part.children(part.children().map(::lower))
    }

    inner class Line(
        private val player: Player,
        private val prompt: DialoguePrompt,
        speaker: LobbyMessage,
    ) : DialoguePanel {
        private val answer = CompletableFuture<String>()
        private val ticket: MinestomDialogueStart?
        private val started: CompletableFuture<DialogueStartResult>
        private var terminal: CompletableFuture<DialogueEnd>? = null
        private var impulse = 0L
        private var closed = false
        private var delivered = false
        private var wheelEnabled = false
        private val cursor = SlotCursor(player.heldSlot.toInt(), 0)

        fun scroll(slot: Int) {
            if (!wheelEnabled || closed || slot !in 0..8) return
            val direction = cursor.scroll(slot)
            if (direction != 0) move(direction)
        }

        // Java 26.4.1 routes the wheel via the local player-info entry. Keep the spectator
        // HUD, camera, abilities and authoritative game mode untouched during selection.
        private fun wheelMode(mode: GameMode) {
            if (!player.isOnline) return
            player.sendPacket(
                PlayerInfoUpdatePacket(
                    PlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE,
                    PlayerInfoUpdatePacket.Entry(
                        player.uuid,
                        player.username,
                        emptyList(),
                        false,
                        0,
                        mode,
                        null,
                        null,
                        0,
                        false,
                    ),
                )
            )
        }

        private var speech: CinematicSpeech? = null
        private var head = prompt.head
        private val interactive = prompt.line.outcomes.isNotEmpty()

        init {
            val presentation =
                LobbyDialogues.CinematicPresentation(
                    host,
                    PresentationPreferences(
                        "hud",
                        Duration.ofMillis(35),
                        false,
                        mapOf(
                            "typingSound" to "true",
                            "choiceSounds" to "true",
                            "hideHud" to interactive.toString(),
                        ),
                    ),
                    InputProfile.defaults().let {
                        InputProfile(it.open, it.confirm, it.primaryConfirm, false, it.quietPeriod)
                    },
                    { speech = it },
                )
            val ref = prompt.line.reference
            ticket =
                if (ref == null) inline(speaker, presentation)
                else owner?.beginCinematic(player, ref.id, presentation)
            started =
                ticket?.result()?.toCompletableFuture()
                    ?: CompletableFuture.failedFuture(
                        IllegalStateException("Dialogue admission denied")
                    )
        }

        private fun inline(
            speaker: LobbyMessage,
            presentation: LobbyDialogues.CinematicPresentation,
        ): MinestomDialogueStart {
            val locale = SidebarLocale.localeOf(player)
            val tag = locale.toLanguageTag()
            val role = prompt.line.speaker ?: "narrator"
            val builder = DialogueBuilder.dialogue("cinematic").locales(tag, tag)
            val choices =
                prompt.choices.keys.mapIndexed { i, id ->
                    builder.node(
                        "reply.$id",
                        DialogueDefinition.Outcome(
                            id,
                            DialogueDefinition.Delivery.LOCAL,
                            "end",
                            "end",
                            "end",
                        ),
                    )
                    DialogueDefinition.Choice(id, "choice.$id", "reply.$id", i == 0, null)
                }
            val definition =
                builder
                    .node(
                        "start",
                        DialogueDefinition.Message(
                            role,
                            "line",
                            null,
                            choices,
                            if (choices.isEmpty()) "end" else null,
                        ),
                    )
                    .node("end", DialogueDefinition.End("completed"))
                    .build()
            val labels =
                prompt.choices.mapKeys { "choice.${it.key}" } +
                    mapOf(
                        "line" to requireNotNull(prompt.text),
                        "speaker.$role" to label(speaker, locale),
                    )
            val capabilities = setOf("dialogue.choices")
            val catalog =
                HostCatalog(
                    "cinematic",
                    setOf(role),
                    emptyMap(),
                    emptyMap(),
                    emptySet(),
                    capabilities,
                    false,
                )
            val report =
                DialogueValidator()
                    .validate(
                        definition,
                        TextCatalog(mapOf(tag to labels)),
                        catalog,
                        ValidationLimits.defaults(),
                    )
            val content = requireNotNull(report.validated) { report.problems.toString() }
            val services =
                DialogueServices(
                    "cinematic",
                    emptyMap(),
                    emptyMap(),
                    { event ->
                        answer.complete(requireNotNull(event.milestone))
                        CompletableFuture.completedFuture(OutcomeSink.OutcomeResult.ACKNOWLEDGED)
                    },
                    TextResolver.catalogue(content.texts, tag),
                    capabilities,
                )
            // A HUD speaker has no world anchor. The SDK therefore never samples the locked camera.
            return host.begin(
                MinestomDialogueRequest(
                    UUID.randomUUID().toString(),
                    player,
                    0,
                    content,
                    services,
                    emptyMap(),
                    LocaleContext(tag, 0, tag),
                    presentation.preferences,
                    emptyMap(),
                    null,
                    presentation.input,
                    0,
                )
            )
        }

        private fun handle() =
            if (closed || started.isCompletedExceptionally) null
            else (started.getNow(null) as? DialogueStartResult.Started)?.handle

        private fun stamp(view: DialogueView) =
            DialogueInput.InputStamp(view.sessionId, view.renderRevision, ++impulse)

        fun move(delta: Int) {
            val handle = handle() ?: return
            val view = handle.snapshot()
            val index = view.choices.indexOfFirst { it.id == view.selectedChoiceId }
            if (view.choices.isEmpty()) return
            val next =
                view.choices[
                        Math.floorMod(
                            (if (index < 0 && delta < 0) 0 else index) + delta,
                            view.choices.size,
                        )]
            handle.submit(DialogueInput.Select(stamp(view), next.id))
        }

        fun confirm() {
            val handle = handle() ?: return
            val view = handle.snapshot()
            if (
                (interactive && prompt.line.reference != null) ||
                    view.state == DialogueView.State.REVEALING ||
                    view.choices.isNotEmpty()
            )
                handle
                    .submit(DialogueInput.Confirm(stamp(view), view.selectedChoiceId))
                    .thenAccept { if (it == InputResult.REVEAL_ONLY) speech?.stop() }
        }

        fun answer(id: String) {
            val handle = handle() ?: return
            val view = handle.snapshot()
            if (view.choices.none { it.id == id }) return
            val select = stamp(view)
            val confirm = ++impulse
            val afterReveal = ++impulse
            handle.submit(DialogueInput.Select(select, id)).thenAccept { result ->
                if (result == InputResult.ACCEPTED) {
                    val current = handle.snapshot()
                    fun submit(view: DialogueView, sequence: Long) =
                        handle.submit(
                            DialogueInput.Confirm(
                                DialogueInput.InputStamp(
                                    view.sessionId,
                                    view.renderRevision,
                                    sequence,
                                ),
                                id,
                            )
                        )
                    // An explicit command already names the answer. Keyboard confirmation stays
                    // two-step.
                    submit(current, confirm).thenAccept { receipt ->
                        if (receipt == InputResult.REVEAL_ONLY)
                            submit(handle.snapshot(), afterReveal)
                    }
                }
            }
        }

        // Outcomes from keyboard, command and native chat all cross the same playback-thread fence.
        fun tick() {
            if (closed) return
            if (delivered) return
            if (ticket == null || started.isCompletedExceptionally) {
                delivered = true
                if (interactive) prompt.cancel()
                return
            }
            val result = started.getNow(null)
            if (result is DialogueStartResult.Rejected) {
                delivered = true
                logger.warn(
                    "Cinematic dialogue rejected (lineId={}, reason={})",
                    prompt.line.reference?.id ?: prompt.line.text?.id,
                    result.code,
                )
                if (interactive) prompt.cancel()
                return
            }
            if (result is DialogueStartResult.Started)
                speech?.update(
                    result.handle.snapshot(),
                    ticket.status().effectiveSurface == "hud",
                    head,
                )
            if (
                !wheelEnabled &&
                    result is DialogueStartResult.Started &&
                    ticket.status().effectiveSurface == "hud" &&
                    interactive &&
                    !answer.isDone
            ) {
                wheelMode(GameMode.ADVENTURE)
                wheelEnabled = true
            }
            if (
                interactive &&
                    prompt.line.reference != null &&
                    result is DialogueStartResult.Started
            ) {
                val completion =
                    terminal
                        ?: result.handle.completion().toCompletableFuture().also { terminal = it }
                if (!completion.isDone) return
                delivered = true
                val exit = result.handle.snapshot().nodeId
                if (
                    !completion.isCompletedExceptionally &&
                        completion.getNow(null)?.reason == DialogueEndReason.COMPLETED &&
                        exit in prompt.line.outcomes
                )
                    prompt.answer(exit)
                else prompt.cancel()
                return
            }
            answer.getNow(null)?.let {
                delivered = true
                prompt.answer(it)
            }
        }

        override fun move(head: Vec3?) {
            this.head = head
        }

        override fun close() {
            if (closed) return
            closed = true
            try {
                speech?.stop()
                ticket?.cancel(DialogueEndReason.CANCELLED)
            } finally {
                // Playback restores the real mode after closing its last dialogue panel.
                if (wheelEnabled) wheelMode(GameMode.SPECTATOR)
            }
        }
    }

    companion object {
        private val logger = org.slf4j.LoggerFactory.getLogger(CinematicDialogues::class.java)
        val assets by lazy { StageDialogueAssets.load() }

        private fun label(key: LobbyMessage, locale: Locale) =
            PlainTextComponentSerializer.plainText()
                .serialize(LobbyMessages.text.render(key, locale))
    }
}
