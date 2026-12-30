package gg.grounds.minestom.lobby.feature.cinematic

// Adapted from Grounds Cinematic 0.8.0. See META-INF/LICENSE-cinematic-examples.txt.
import gg.grounds.cinematic.actor.ActorProvider
import gg.grounds.cinematic.core.Vec3
import gg.grounds.cinematic.dialogue.DialoguePanel
import gg.grounds.cinematic.dialogue.DialoguePort
import gg.grounds.cinematic.dialogue.DialoguePrompt
import gg.grounds.cinematic.minestom.media.VanillaAudio
import gg.grounds.cinematic.story.StoryProviders
import gg.grounds.cinematic.visual.VisualRegistry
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

    /** Supply viewer-specific UI, catalogue and sound bindings to the portable story runtime. */
    fun providers(actors: ActorProvider, visuals: VisualRegistry): StoryProviders {
        val translations =
            mapOf(
                "place" to LobbyMessage.MARKET_PLACE,
                "intro" to LobbyMessage.MARKET_INTRO,
                "welcome" to LobbyMessage.MARKET_WELCOME,
                "where" to LobbyMessage.MARKET_WHERE,
                "gate" to LobbyMessage.MARKET_GATE,
                "square" to LobbyMessage.MARKET_SQUARE,
            )
        return StoryProviders(
            actors,
            this,
            { _, id ->
                if (sceneId != "market") null
                else
                    translations[id]?.let {
                        PlainTextComponentSerializer.plainText()
                            .serialize(LobbyMessages.text.render(it, player))
                    }
            },
            { SidebarLocale.localeOf(player) },
            VanillaAudio(player, Vec.ZERO),
            { id, _ -> sceneSound(id) },
            visuals,
            { _, _, _ -> player.position.let { Vec3(it.x(), it.y() + player.eyeHeight, it.z()) } },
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
