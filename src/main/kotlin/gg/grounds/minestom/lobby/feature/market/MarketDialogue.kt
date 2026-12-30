package gg.grounds.minestom.lobby.feature.market

// Adapted from Grounds Cinematic 0.8.0. See META-INF/LICENSE-cinematic-examples.txt.
import gg.grounds.cinematic.audio.AudioClip
import gg.grounds.cinematic.audio.AudioTrack
import gg.grounds.cinematic.core.Vec3
import gg.grounds.cinematic.dialogue.DialogueLine
import gg.grounds.cinematic.dialogue.DialogueMode
import gg.grounds.cinematic.dialogue.DialoguePanel
import gg.grounds.cinematic.dialogue.DialoguePort
import gg.grounds.cinematic.dialogue.DialoguePrompt
import gg.grounds.cinematic.dialogue.DialogueResult
import gg.grounds.cinematic.dialogue.DialogueTrack
import gg.grounds.cinematic.minestom.media.VanillaAudio
import gg.grounds.cinematic.scene.CompiledCinematic
import gg.grounds.minestom.lobby.feature.dialogue.CinematicChoice
import gg.grounds.minestom.lobby.integration.LobbyMessage
import gg.grounds.minestom.lobby.integration.LobbyMessages
import gg.grounds.minigame.minestom.SidebarLocale
import java.util.UUID
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.*
import net.minestom.server.event.player.PlayerInputEvent
import net.minestom.server.network.packet.server.play.*
import net.minestom.server.network.packet.server.play.data.PositionPath

/** One active question per viewer. Only a choice offered by the current prompt is accepted. */
internal class MarketDialogue(private val player: Player, private val hotbar: Boolean) :
    DialoguePort {
    private var question: CinematicChoice? = null

    fun answer(id: String) {
        question?.answer(id)
    }

    fun input(event: PlayerInputEvent) {
        val active = question ?: return
        when {
            event.hasPressedLeftKey() != event.hasPressedRightKey() ->
                active.move(if (event.hasPressedLeftKey()) -1 else 1)
            event.hasPressedJumpKey() -> active.answer()
        }
    }

    fun tick() {
        question?.tick()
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
                translations[id]?.let {
                    PlainTextComponentSerializer.plainText()
                        .serialize(LobbyMessages.text.render(it, player))
                }
            },
            this,
            onReply,
        )
    }

    override fun open(prompt: DialoguePrompt): DialoguePanel {
        val text = Component.text(prompt.text)
        val mode = prompt.line.mode
        val choice =
            if (mode == DialogueMode.INTERACTIVE)
                CinematicChoice(player, prompt, hotbar).also { question = it }
            else null
        if (choice == null) player.sendMessage(text)
        if (mode == DialogueMode.SUBTITLE) player.sendActionBar(text)
        val id = if (mode == DialogueMode.SPATIAL) Entity.generateId() else null
        fun pos(v: Vec3) = Pos(v.x, v.y + .65, v.z)
        if (id != null) {
            player.sendPacket(
                SpawnEntityPacket(
                    id,
                    UUID.randomUUID(),
                    EntityType.TEXT_DISPLAY,
                    pos(checkNotNull(prompt.head)),
                    0f,
                    0,
                    Vec.ZERO,
                )
            )
            try {
                player.sendPacket(
                    EntityMetaDataPacket(
                        id,
                        mapOf(
                            MetadataDef.TextDisplay.TEXT.index() to Metadata.Component(text),
                            MetadataDef.Display.BILLBOARD_CONSTRAINTS.index() to Metadata.Byte(3),
                        ),
                    )
                )
            } catch (e: Exception) {
                player.sendPacket(DestroyEntitiesPacket(id))
                throw e
            }
        }

        return object : DialoguePanel {
            override fun move(head: Vec3?) {
                if (id != null && head != null)
                    player.sendPacket(
                        EntityPositionSyncPacket(
                            id,
                            PositionPath.Linear(pos(head)),
                            0f,
                            0f,
                            0f,
                            false,
                        )
                    )
            }

            override fun close() {
                if (question === choice) question = null
                choice?.close()
                if (!player.isOnline) return
                if (id != null) player.sendPacket(DestroyEntitiesPacket(id))
                if (mode == DialogueMode.SUBTITLE) player.sendActionBar(Component.empty())
            }
        }
    }
}

internal fun marketSounds(
    player: Player,
    plan: CompiledCinematic,
    clips: List<AudioClip>,
): AudioTrack =
    AudioTrack(
        plan,
        clips,
        SidebarLocale.localeOf(player),
        { id, _ ->
            when (id) {
                "gate" -> "minecraft:block.wooden_door.open"
                "step" -> "minecraft:block.stone.step"
                else -> null
            }
        },
        VanillaAudio(player, Vec.ZERO),
    )
