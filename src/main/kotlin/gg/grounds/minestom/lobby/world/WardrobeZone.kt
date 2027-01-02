package gg.grounds.minestom.lobby.world

import gg.grounds.lobby.WardrobeStage
import java.nio.file.Path
import net.minestom.server.coordinate.Point
import net.minestom.server.coordinate.Pos
import net.minestom.server.event.Event
import net.minestom.server.event.EventNode
import net.minestom.server.event.player.PlayerTickEvent
import net.minestom.server.instance.Instance
import net.minestom.server.tag.Tag

/** Two inclusive block corners in the versioned map. Only the player's feet count. */
internal class WardrobeZone(
    private val a: Point,
    private val b: Point,
    val stage: Pos? = null,
    val camera: Pos? = null,
) {
    private val x = minOf(a.blockX(), b.blockX())..maxOf(a.blockX(), b.blockX())
    private val y = minOf(a.blockY(), b.blockY())..maxOf(a.blockY(), b.blockY())
    private val z = minOf(a.blockZ(), b.blockZ())..maxOf(a.blockZ(), b.blockZ())

    operator fun contains(point: Point) =
        point.blockX() in x && point.blockY() in y && point.blockZ() in z

    fun register(node: EventNode<Event>, world: Instance) {
        val inside = Tag.Boolean("grounds:wardrobe-inside")
        node.addListener(PlayerTickEvent::class.java) { event ->
            val player = event.player
            val here = player.instance === world && player.position in this
            if (here != (player.getTag(inside) == true)) {
                player.setTag(inside, here)
                WardrobeStage.set(player, stage.takeIf { here }) {
                    camera?.let { FittingCamera.open(player, it) }
                }
            }
        }
    }

    companion object {
        fun read(root: Path): WardrobeZone? {
            val a = LobbyPoints.read(root, "wardrobe_a") ?: return null
            val b = LobbyPoints.read(root, "wardrobe_b") ?: return null
            return WardrobeZone(
                a,
                b,
                LobbyPoints.read(root, "wardrobe_stage"),
                LobbyPoints.read(root, "wardrobe_camera"),
            )
        }
    }
}
