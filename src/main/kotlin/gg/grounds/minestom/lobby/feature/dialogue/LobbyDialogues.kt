package gg.grounds.minestom.lobby.feature.dialogue

import gg.grounds.dialogue.core.definition.DialogueDefinition
import gg.grounds.dialogue.core.runtime.PresentationPreferences
import gg.grounds.dialogue.core.runtime.RuntimeOptions
import gg.grounds.dialogue.core.text.LocaleContext
import gg.grounds.dialogue.core.text.TextResolver
import gg.grounds.dialogue.core.validation.ValidatedDialogue
import gg.grounds.dialogue.minestom.*
import gg.grounds.dialogue.minestom.asset.AssetBundle
import gg.grounds.dialogue.minestom.asset.MinecraftPackProfile
import gg.grounds.dialogue.minestom.channel.LocalOutputChannels
import gg.grounds.dialogue.minestom.input.InputProfile
import gg.grounds.dialogue.presentation.DialogueTheme
import gg.grounds.dialogue.presentation.UiLabelSource
import gg.grounds.minestom.lobby.feature.guide.GuideNpcPresentations
import gg.grounds.minestom.lobby.feature.guide.LobbyGuideContent
import gg.grounds.minestom.lobby.feature.guide.speech.GuideUtteranceCatalogue
import gg.grounds.minestom.lobby.scene.LobbySceneDialogueStarter
import gg.grounds.minestom.lobby.scene.StageDialogueLabel
import gg.grounds.scene.format.LocalId
import gg.grounds.scene.format.SceneHand
import gg.grounds.scene.format.SceneTrigger
import gg.grounds.scene.minestom.SceneActionContext
import gg.grounds.scene.minestom.SceneActionResult
import gg.grounds.scene.minestom.SceneRuntimeIdentity
import java.time.Duration
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance
import net.minestom.server.network.packet.server.common.PostEffectsPacket

/** Owns one host and admission gate for every dialogue NPC in this world. */
internal class LobbyDialogues(
    private val instance: Instance,
    private val identity: SceneRuntimeIdentity,
    private val bindings: List<LobbyDialogueBinding>,
    navigator: gg.grounds.lobby.LobbyNavigatorService? = null,
    queues: gg.grounds.lobby.LobbyQueueService? = null,
    private val assets: AssetBundle = StageDialogueAssets.load(),
    private val proxyPackEnabled: Boolean = StageDialogueAssets.isPackaged(),
    private val theme: DialogueTheme = defaultTheme(),
    private val locale: (Player) -> String = {
        gg.grounds.minigame.minestom.SidebarLocale.localeOf(it).toLanguageTag()
    },
    private val reducedMotion: (Player) -> Boolean = { false },
    private val observeLocale: (Player, Runnable) -> AutoCloseable =
        gg.grounds.minigame.minestom.SidebarLocale::observe,
    content: ((String, String) -> ValidatedDialogue)? = null,
    private val admission: LobbyDialogueAdmission = LobbyDialogueAdmission(false),
    internal val metadataContract: LobbyDialogueHostContract? = null,
    internal val authoredContract: LobbyDialogueHostContract? = null,
    private val generation: String = "lobby-dialogue-" + UUID.randomUUID(),
    actualRegistrations: Map<String, LobbyDialogueHostRegistration>? = null,
    private val authoredEntries: Map<String, LobbyAuthoredDialogueCatalogue.Entry> = emptyMap(),
    private val presentation: LobbyDialoguePresentationSettings =
        LobbyDialoguePresentationSettings(),
) : LobbySceneDialogueStarter {
    private val sessions = LobbyDialogueSessions(instance)
    private val utterances = GuideUtteranceCatalogue.load(assets.entries())
    private val guideNpcs =
        GuideNpcPresentations(bindings.filter { isGuide(it) }.map { it.elementId }.toSet())

    internal fun captureGuideRenderers(
        delegate: gg.grounds.scene.minestom.SceneAssetRendererRegistry
    ) = guideNpcs.renderers(delegate)

    internal fun nameplatePackViewers() = sessions.nameplatePackViewers()

    internal fun customNameplate(
        text: net.kyori.adventure.text.Component
    ): net.kyori.adventure.text.Component? {
        if (!proxyPackEnabled) return null
        val name =
            net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(text)
        return try {
            gg.grounds.dialogue.minestom.render
                .MinecraftWidgetEncoder()
                .encodeSpeakerNameplate(name, "und", theme, assets)
        } catch (_: gg.grounds.dialogue.presentation.DialoguePresenter.FallbackRequired) {
            null
        } catch (_: gg.grounds.dialogue.core.runtime.DialogueFailure) {
            null
        }
    }

    internal val registrations =
        java.util.Collections.unmodifiableMap(
            actualRegistrations
                ?: bindings
                    .map { it.dialogue }
                    .distinct()
                    .associateWith {
                        if (metadataContract == null)
                            LobbyDialogueHostRegistration.create(it, navigator, queues)
                        else
                            LobbyDialogueHostRegistration.create(
                                metadataContract,
                                it,
                                navigator,
                                queues,
                            )
                    }
        )
    private val contents =
        if (authoredContract != null) authoredEntries.mapValues { it.value.validated }
        else
            (if (metadataContract == null) registrations else emptyMap()).mapValues {
                (dialogue, registration) ->
                if (content != null) content(dialogue, generation)
                else
                    when (dialogue) {
                        StageDialogueContent.DIALOGUE_ID ->
                            StageDialogueContent.validated(generation, registration)
                        LobbyGuideContent.DIALOGUE_ID ->
                            LobbyGuideContent.validated(generation, registration)
                        else -> error("Unsupported lobby dialogue $dialogue")
                    }
            }
    private val locales = LobbyDialogueLocale(sessions, locale, observeLocale, authoredEntries)
    private val hostActions = LobbyDialogueHostActions(sessions, instance)
    private val host =
        MinestomDialogueHost(
            MinestomDialogueOptions(
                RuntimeOptions.Budgets(
                    Duration.ofSeconds(2),
                    Duration.ofSeconds(5),
                    Duration.ofSeconds(10),
                    Duration.ofSeconds(30),
                ),
                MinecraftPackProfile.grounds263(),
                assets,
                // NPC rendering owns display entities; HUD sinks stay inactive.
                LocalOutputChannels(
                    { _, _ -> CompletableFuture.completedFuture(null) },
                    true,
                    { player, keys ->
                        player.sendPacket(PostEffectsPacket(keys.toList()))
                        CompletableFuture.completedFuture(null)
                    },
                ),
                UiLabelSource.defaults(),
                Duration.ofMillis(600),
            ),
            theme,
        )

    init {
        sessions.listen()
    }

    fun confirmPack(player: Player, state: DialoguePackReadiness.State) {
        sessions.confirmPack(player) { session ->
            val accepted =
                host.confirmProxyPack(
                    player,
                    0,
                    state.pin,
                    state.revision,
                    state.ready && proxyPackEnabled,
                )
            if (accepted) {
                val ready = state.ready && proxyPackEnabled && state.pin == assets.pin
                sessions.nameplatePackReady(player, ready)
                if (ready) session?.ticket?.updatePreferences(preferences(session))
            }
        }
    }

    internal fun presentation(player: Player) = sessions.presentation(player)

    internal fun npcDialogueViewers(elementId: LocalId? = null): Set<Player> =
        sessions.npcDialogueViewers(elementId)

    override fun start(
        context: SceneActionContext,
        dialogue: String,
        speaker: String,
    ): CompletionStage<SceneActionResult> =
        sessions.coordinateStart {
            if (metadataContract != null || !admission.allowed)
                return@coordinateStart rejected("Lobby dialogue admission denied")
            val binding =
                bindings.singleOrNull {
                    it.elementId == context.elementId &&
                        it.dialogue == dialogue &&
                        it.speaker == speaker
                }
            if (
                !sessions.isOpen ||
                    binding == null ||
                    context.identity != identity ||
                    context.player.instance !== instance ||
                    !context.player.isOnline ||
                    context.trigger != SceneTrigger.RIGHT_CLICK ||
                    context.hand != SceneHand.MAIN
            )
                return@coordinateStart rejected("Lobby dialogue binding rejected")
            if (!sessions.supersedePrevious(context.player))
                return@coordinateStart rejected("A dialogue is already active")
            begin(context.player, binding, null).result
        }

    private data class Start(
        val ticket: MinestomDialogueStart,
        val result: CompletionStage<SceneActionResult>,
    )

    internal data class CinematicPresentation(
        val host: MinestomDialogueHost,
        val preferences: PresentationPreferences,
        val input: InputProfile,
        val attachSpeech: (CinematicSpeech) -> Unit,
    )

    // Only successful terminal nodes are public exits. Intermediate choices may loop or
    // change with the dialogue without changing the cinematic contract.
    fun cinematicOutcomes(id: String): Set<String>? {
        if (metadataContract != null || cinematicBinding(id) == null) return null
        val graph = contents[id]?.definition ?: return null
        val exits =
            graph.nodes
                .filterValues { it is DialogueDefinition.End && it.reason == "completed" }
                .keys
        if (exits.isEmpty()) return null
        val first = graph.nodes[graph.entry]
        if (first is DialogueDefinition.Message && first.choices.isEmpty() && first.next in exits)
            return emptySet()
        return exits
    }

    // The operator verifies every authored graph against the same primary NPC providers.
    // Secondary entries borrow that binding only for cinematic playback. They never become
    // additional right-click registrations or receive their own permissions.
    private fun cinematicBinding(id: String): LobbyDialogueBinding? {
        if (authoredContract == null) return bindings.singleOrNull { it.dialogue == id }
        if (id !in authoredEntries) return null
        return bindings.singleOrNull()?.takeIf {
            registrations[it.dialogue]?.contract == authoredContract
        }
    }

    fun beginCinematic(
        player: Player,
        id: String,
        presentation: CinematicPresentation,
    ): MinestomDialogueStart? =
        sessions.coordinateStart {
            if (
                !admission.allowed ||
                    !sessions.isOpen ||
                    !player.isOnline ||
                    player.instance !== instance ||
                    cinematicOutcomes(id) == null ||
                    !sessions.supersedePrevious(player)
            )
                return@coordinateStart null
            begin(player, requireNotNull(cinematicBinding(id)), presentation, id).ticket
        }

    private fun begin(
        player: Player,
        binding: LobbyDialogueBinding,
        cinematic: CinematicPresentation?,
        dialogue: String = binding.dialogue,
    ): Start {
        val registration = registrations.getValue(binding.dialogue)
        val validated = contents.getValue(dialogue)
        return sessions.admit(
            player,
            if (dialogue == binding.dialogue) binding else binding.copy(dialogue = dialogue),
            validated.definition.locales.defaultTag,
            locales::initialize,
        ) { session ->
            session.cinematic = cinematic?.preferences
            val entry = authoredEntries[dialogue]
            val texts = validated.texts
            val resolver = entry?.resolver ?: TextResolver.catalogue(texts, session.defaultLocale)
            val services =
                DialogueServices(
                    generation,
                    emptyMap(),
                    registration.bindActions { hostActions.bind(session, it) },
                    null,
                    if (cinematic == null) resolver
                    else
                        TextResolver { request ->
                            resolver.resolve(request).thenApply {
                                it.copy(plain = hudText(it.plain))
                            }
                        },
                    registration.capabilities,
                )
            val speechListener =
                if (
                    binding.dialogue == LobbyGuideContent.DIALOGUE_ID &&
                        authoredContract == null &&
                        utterances != null
                )
                    speechListener(session, validated.contentPin)
                else MinestomDialogueSpeechListener.NO_OP
            val ticket =
                try {
                    if (cinematic != null && speechListener is MinestomDialogueRecordedSpeech)
                        cinematic.attachSpeech(
                            CinematicSpeech(
                                player,
                                generation,
                                validated.definition,
                                speechListener,
                            )
                        )
                    (cinematic?.host ?: host).begin(
                        MinestomDialogueRequest(
                            UUID.randomUUID().toString(),
                            player,
                            0,
                            validated,
                            services,
                            emptyMap(),
                            entry?.locale(session.language, 0)
                                ?: LocaleContext(session.language, 0, session.defaultLocale),
                            preferences(session),
                            if (cinematic != null) emptyMap()
                            else
                                mapOf(
                                    binding.speaker to
                                        MinestomSpeakerBinding(
                                            generation,
                                            instance,
                                            {
                                                MinestomSpeakerBinding.AnchorSnapshot(
                                                    binding.position,
                                                    binding.position.yaw(),
                                                    binding.position.add(0.0, 1.6, 0.0),
                                                    sessions.isOpen,
                                                )
                                            },
                                        )
                                ),
                            null,
                            cinematic?.input ?: DIALOGUE_INPUT,
                            0,
                            speechListener,
                            {
                                if (cinematic == null) binding.replacementLabel?.hideFor(player)
                                else null
                            },
                            { position, duration ->
                                if (cinematic == null)
                                    binding.replacementLabel?.riseFor(player, position, duration)
                                else null
                            },
                        )
                    )
                } catch (failure: Throwable) {
                    sessions.release(session)
                    throw failure
                }
            sessions.attachTicket(session, ticket)
            locales.subscribe(session)
            val resultStage =
                ticket
                    .result()
                    .whenComplete { _, failure -> if (failure != null) sessions.release(session) }
                    .thenApply { result -> sessions.started(session, result) }
                    .whenComplete { _, _ -> sessions.cancelReleasedMenus() }
            Start(ticket, resultStage)
        }
    }

    private fun preferences(session: LobbyDialogueSessions.Session): PresentationPreferences {
        val motionReduced = reducedMotion(session.player)
        val base =
            session.cinematic
                ?: if (isGuide(session.binding)) guidePreferences(motionReduced)
                else NPC_PREFERENCES
        val position =
            if (session.cinematic == null) session.binding.replacementLabel?.position else null
        val effects = base.effects + ("npcFaceViewer" to presentation.faceViewer.toString())
        val nameplateEffects =
            if (position == null) effects
            else
                effects +
                    ("npcSpeakerLabelStartHeight" to
                        (position.y() - session.binding.position.y()).toString())
        return PresentationPreferences(
                base.surfaceKey,
                base.graphemeDelay,
                if (position == null && session.cinematic == null) base.reducedMotion
                else motionReduced,
                nameplateEffects,
            )
            .withMessageDurations(
                if (authoredContract != null) emptyMap()
                else
                    utterances
                        ?.messageDurations(
                            session.binding.dialogue,
                            session.binding.speaker,
                            contents.getValue(session.binding.dialogue).texts.locales,
                            contents.getValue(session.binding.dialogue).definition.nodes,
                        )
                        .orEmpty()
            )
    }

    private fun hudText(text: String) = text.replace("’", "'").replace("‘", "'")

    private fun speechListener(
        session: LobbyDialogueSessions.Session,
        contentPin: gg.grounds.dialogue.core.validation.ContentPin,
    ): MinestomDialogueSpeechListener =
        MinestomDialogueRecordedSpeech(
                session.player,
                instance,
                contentPin,
                { sessions.speechCurrent(session) },
                { event ->
                    val view = event.view
                    val content = contents.getValue(session.binding.dialogue)
                    val node = content.definition.nodes[view.nodeId] as? DialogueDefinition.Message
                    val original = content.texts.locales[view.localeTag]?.get(node?.text)
                    // Pin the recording against the original catalogue bytes, even when the
                    // HUD can only render an ASCII apostrophe.
                    val spoken =
                        if (
                            session.cinematic != null &&
                                original != null &&
                                hudText(original) == view.text
                        )
                            original
                        else view.text
                    checkNotNull(utterances)
                        .resolve(
                            session.binding.dialogue,
                            event.speakerRole,
                            event.view.nodeId,
                            event.view.localeTag,
                            spoken,
                        )
                        ?.let {
                            MinestomDialogueRecording(
                                it.soundKey,
                                Duration.ofNanos(it.durationNanos),
                            )
                        }
                },
            )
            .also { session.speech = it }

    fun closeAsync(): CompletionStage<Void> = sessions.close { host.closeAsync() }

    private fun rejected(reason: String): CompletionStage<SceneActionResult> =
        CompletableFuture.completedFuture(SceneActionResult.Rejected(reason))

    private fun isGuide(binding: LobbyDialogueBinding) =
        binding.dialogue == LobbyGuideContent.DIALOGUE_ID ||
            authoredContract == LobbyDialogueHostContract.GUIDE

    companion object {
        fun defaultTheme() =
            DialogueTheme(
                "grounds-npc-v1",
                mapOf(
                    "text" to 0xF3F0EA,
                    "selected" to 0xE7B84B,
                    "muted" to 0xC1B9AA,
                    "hint" to 0xC1B9AA,
                ),
                1.08,
                Duration.ZERO,
            )

        internal fun guidePreferences(reducedMotion: Boolean) =
            PresentationPreferences(
                NPC_PREFERENCES.surfaceKey,
                NPC_PREFERENCES.graphemeDelay,
                reducedMotion,
                NPC_PREFERENCES.effects,
            )

        private val DIALOGUE_INPUT =
            InputProfile.defaults().let { defaults ->
                InputProfile(
                    defaults.open,
                    setOf(InputProfile.Trigger.ATTACK, InputProfile.Trigger.SWAP_HANDS),
                    InputProfile.Trigger.ATTACK,
                    defaults.scroll,
                    defaults.quietPeriod,
                )
            }

        private val NPC_PREFERENCES =
            PresentationPreferences(
                "npc",
                Duration.ofMillis(35),
                true,
                mapOf(
                    "npcVerticalOffset" to "0.35",
                    "vignette" to "true",
                    "npcBackdrop" to "true",
                    "npcEffectsFadeMs" to "250",
                    "typingSound" to "true",
                    "choiceSounds" to "true",
                ),
            )
    }
}

internal data class LobbyDialogueBinding(
    val elementId: LocalId,
    val position: Pos,
    val dialogue: String,
    val speaker: String,
    val replacementLabel: StageDialogueLabel? = null,
    val standaloneLabel: StageDialogueLabel? = null,
)
