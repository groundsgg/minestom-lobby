package gg.grounds.minestom.lobby.feature.cinematic

// Adapted from Grounds Cinematic 0.8.0. See META-INF/LICENSE-cinematic-examples.txt.
import gg.grounds.cinematic.audio.AudioClip
import gg.grounds.cinematic.audio.AudioTrack
import gg.grounds.cinematic.dialogue.DialogueLine
import gg.grounds.cinematic.dialogue.DialoguePanel
import gg.grounds.cinematic.dialogue.DialoguePort
import gg.grounds.cinematic.dialogue.DialoguePrompt
import gg.grounds.cinematic.dialogue.DialogueResult
import gg.grounds.cinematic.dialogue.DialogueTrack
import gg.grounds.cinematic.minestom.media.VanillaAudio
import gg.grounds.cinematic.scene.CompiledCinematic
import gg.grounds.minestom.lobby.feature.dialogue.CinematicDialogues
import gg.grounds.minestom.lobby.integration.LobbyMessage
import gg.grounds.minestom.lobby.integration.LobbyMessages
import gg.grounds.minigame.minestom.SidebarLocale
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Player
import net.minestom.server.event.player.PlayerInputEvent

/** One active question per viewer. Only a choice offered by the current prompt is accepted. */
internal class SceneDialogue(
    private val player: Player,
    private val dialogues: CinematicDialogues,
    private val sceneId: String,
) : DialoguePort {
    private var current: CinematicDialogues.Line? = null

    fun answer(id: String) {
        current?.answer(id)
    }

    fun scroll(slot: Int) {
        current?.scroll(slot)
    }

    fun input(event: PlayerInputEvent) {
        val active = current ?: return
        when {
            event.hasPressedLeftKey() != event.hasPressedRightKey() ->
                active.move(if (event.hasPressedLeftKey()) -1 else 1)
            event.hasPressedJumpKey() -> active.confirm()
        }
    }

    fun tick() {
        current?.tick()
    }

    fun track(
        plan: CompiledCinematic,
        lines: List<DialogueLine>,
        onReply: (DialogueResult) -> Unit,
    ): DialogueTrack {
        val translations =
            mapOf(
                "place" to LobbyMessage.MARKET_PLACE,
                "intro" to LobbyMessage.MARKET_INTRO,
                "welcome" to LobbyMessage.MARKET_WELCOME,
                "where" to LobbyMessage.MARKET_WHERE,
                "gate" to LobbyMessage.MARKET_GATE,
                "square" to LobbyMessage.MARKET_SQUARE,
            )
        return DialogueTrack(
            plan,
            lines,
            { SidebarLocale.localeOf(player) },
            { _, id ->
                if (sceneId != "market") null
                else
                    translations[id]?.let {
                        PlainTextComponentSerializer.plainText()
                            .serialize(LobbyMessages.text.render(it, player))
                    }
            },
            this,
            onReply,
        )
    }

    override fun open(prompt: DialoguePrompt): DialoguePanel =
        dialogues
            .Line(
                player,
                prompt,
                if (prompt.line.speaker == "guard") LobbyMessage.MARKET_GUARD
                else LobbyMessage.CINEMATIC_NARRATOR,
            )
            .also { current = it }
}

internal fun sceneSounds(
    player: Player,
    plan: CompiledCinematic,
    clips: List<AudioClip>,
): AudioTrack =
    AudioTrack(
        plan,
        clips,
        SidebarLocale.localeOf(player),
        { id, _ -> sceneSound(id) },
        VanillaAudio(player, Vec.ZERO),
    )

/** Only names present in the server's vanilla sound registry are eligible for playback. */
internal fun sceneSound(id: String): String? =
    when (id) {
        "gate" -> "minecraft:block.wooden_door.open"
        "step" -> "minecraft:block.wood.step"
        else ->
            if (id.startsWith("minecraft:"))
                net.minestom.server.sound.SoundEvent.fromKey(id)?.key()?.asString()
            else null
    }
