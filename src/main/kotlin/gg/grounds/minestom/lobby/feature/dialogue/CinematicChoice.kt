package gg.grounds.minestom.lobby.feature.dialogue

import gg.grounds.cinematic.dialogue.DialoguePrompt
import gg.grounds.dialogue.core.definition.DialogueBuilder
import gg.grounds.dialogue.core.definition.DialogueDefinition
import gg.grounds.dialogue.core.port.*
import gg.grounds.dialogue.core.runtime.*
import gg.grounds.dialogue.core.text.*
import gg.grounds.dialogue.core.validation.*
import gg.grounds.minigame.minestom.SidebarLocale
import java.time.Duration
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.minestom.server.MinecraftServer
import net.minestom.server.entity.Player
import net.minestom.server.timer.TaskSchedule

/**
 * Playback owns the deadline and branching. Dialogue Core owns the published selection and
 * confirmation.
 */
internal class CinematicChoice(
    private val player: Player,
    private val prompt: DialoguePrompt,
    private val hotbar: Boolean,
) : AutoCloseable {
    private val runtime = DialogueRuntime.create(RuntimeOptions.defaults(Clock))
    private val panel = Panel()
    private var impulse = 0L
    private val handle: DialogueHandle
    private var confirmation: CompletableFuture<String?>? = null

    init {
        val tag = SidebarLocale.localeOf(player).toLanguageTag()
        val choices =
            prompt.choices.keys.mapIndexed { i, id ->
                DialogueDefinition.Choice(id, "choice.$id", "end", i == 0, null)
            }
        val definition =
            DialogueBuilder.dialogue("cinematic")
                .locales(tag, tag)
                .node(
                    "start",
                    DialogueDefinition.Message("speaker", "question", null, choices, null),
                )
                .node("end", DialogueDefinition.End("completed"))
                .build()
        val labels = prompt.choices.mapKeys { "choice.${it.key}" } + ("question" to prompt.text)
        val capabilities = setOf("dialogue.choices")
        val host =
            HostCatalog(
                "cinematic",
                setOf("speaker"),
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
                    host,
                    ValidationLimits.defaults(),
                )
        val content = requireNotNull(report.validated) { report.problems.toString() }
        val bindings =
            HostBindings(
                "cinematic",
                emptyMap(),
                emptyMap(),
                null,
                TextResolver.catalogue(content.texts, tag),
                DialogueRenderer { CompletableFuture.completedFuture(panel) },
                null,
                capabilities,
            )
        val request =
            DialogueStart(
                UUID.randomUUID().toString(),
                player.uuid.toString(),
                0,
                content,
                bindings,
                emptyMap(),
                LocaleContext(tag, 0, tag),
                PresentationPreferences("hud", Duration.ZERO, true, emptyMap()),
                CancellationToken(),
                0,
            )
        // The inline scheduler and immediate renderer never block the server tick.
        val started = runtime.start(request).toCompletableFuture().getNow(null)
        if (started !is DialogueStartResult.Started) {
            runtime.closeAsync()
            error("Cinematic dialogue start failed (result=$started)")
        }
        handle = started.handle
    }

    private fun stamp(view: DialogueView) =
        DialogueInput.InputStamp(view.sessionId, view.renderRevision, ++impulse)

    fun move(delta: Int) {
        if (confirmation != null) return
        val view = handle.snapshot()
        val index = view.choices.indexOfFirst { it.id == view.selectedChoiceId }
        if (index < 0) return
        val next = view.choices[Math.floorMod(index + delta, view.choices.size)]
        handle.submit(DialogueInput.Select(stamp(view), next.id))
    }

    fun answer(id: String? = handle.snapshot().selectedChoiceId) {
        if (confirmation != null || id == null || id !in prompt.choices) return
        val view = handle.snapshot()
        val selected =
            if (view.selectedChoiceId == id) CompletableFuture.completedFuture(InputResult.ACCEPTED)
            else handle.submit(DialogueInput.Select(stamp(view), id))
        val nextImpulse = ++impulse
        confirmation =
            selected
                .thenCompose { result ->
                    if (result != InputResult.ACCEPTED) CompletableFuture.completedFuture(result)
                    else {
                        val current = handle.snapshot()
                        val stamp =
                            DialogueInput.InputStamp(
                                current.sessionId,
                                current.renderRevision,
                                nextImpulse,
                            )
                        handle.submit(DialogueInput.Confirm(stamp, id))
                    }
                }
                .thenApply { if (it == InputResult.ACCEPTED) id else null }
                .toCompletableFuture()
        pollConfirmation()
    }

    // Only the playback owner may mutate a prompt, even if a future completes elsewhere.
    private fun pollConfirmation() {
        val pending = confirmation ?: return
        if (!pending.isDone) return
        confirmation = null
        pending.getNow(null)?.let(prompt::answer)
    }

    fun tick() {
        pollConfirmation()
        panel.tick()
    }

    override fun close() {
        runtime.closeAsync()
    }

    private inner class Panel : DialogueRenderer.PresentationHandle {
        private var bar: Component? = null
        private var ticks = 0
        private var closed = false

        override fun replace(view: DialogueView): CompletionStage<Void> {
            if (!closed && view.choices.isNotEmpty()) {
                if (bar == null)
                    player.sendMessage(
                        Component.text(view.text)
                            .append(Component.text("  "))
                            .append(Component.keybind("key.left"))
                            .append(Component.text(" / "))
                            .append(Component.keybind("key.right"))
                            .append(Component.text("   ✓ "))
                            .append(Component.keybind("key.jump"))
                    )
                var row: Component = Component.empty()
                for (choice in view.choices) {
                    val active = choice.id == view.selectedChoiceId
                    row =
                        row.append(
                            if (active)
                                Component.text("  [ ${choice.label} ]  ", NamedTextColor.YELLOW)
                            else Component.text("    ${choice.label}    ", NamedTextColor.GRAY)
                        )
                }
                if (hotbar && view.choices.all { c -> c.label.all { it in ' '..'~' } })
                    row = row.font(Key.key("grounds:cinematic/hotbar"))
                bar = row
                ticks = 0
                player.sendActionBar(row)
            }
            return CompletableFuture.completedFuture(null)
        }

        fun tick() {
            if (++ticks >= 20) {
                ticks = 0
                bar?.let { player.sendActionBar(it) }
            }
        }

        override fun reconfigure(preferences: PresentationPreferences): CompletionStage<Void> =
            CompletableFuture.completedFuture(null)

        override fun closeAsync(): CompletionStage<Void> {
            closed = true
            if (bar != null && player.isOnline) player.sendActionBar(Component.empty())
            bar = null
            return CompletableFuture.completedFuture(null)
        }
    }

    private object Clock : DialogueScheduler {
        override fun execute(command: Runnable) = command.run()

        override fun nanoTime() = System.nanoTime()

        override fun schedule(delay: Duration, command: Runnable): DialogueScheduler.ScheduledTask {
            val task =
                MinecraftServer.getSchedulerManager()
                    .buildTask(command)
                    .delay(TaskSchedule.duration(delay))
                    .schedule()
            return DialogueScheduler.ScheduledTask(task::cancel)
        }
    }
}
