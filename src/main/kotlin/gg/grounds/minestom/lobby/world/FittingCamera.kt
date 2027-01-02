package gg.grounds.minestom.lobby.world

import gg.grounds.cinematic.minestom.playback.DisplayCamera
import gg.grounds.lobby.WardrobeCamera
import kotlin.math.*
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Player
import net.minestom.server.network.packet.server.play.PlayerPositionAndLookPacket

/** Short viewer-only dolly. The player keeps their actual mode and position. */
internal class FittingCamera
private constructor(
    private val player: Player,
    private val view: DisplayCamera,
    private val eye: Pos,
    private val end: Pos,
) : WardrobeCamera {
    private var frame = 0

    override fun advance() {
        if (frame < 10 && view.attached()) view.move(pose(eye, end, ++frame))
    }

    override fun close() {
        val restore = view.attached()
        view.close()
        if (restore) {
            // The client continues local spectator movement while the camera owns its view.
            // Reset that drift to the current server position, including after a server teleport.
            val pos = player.position
            player.sendPacket(
                PlayerPositionAndLookPacket(
                    player.nextTeleportId,
                    pos,
                    Vec.ZERO,
                    pos.yaw(),
                    pos.pitch(),
                    0,
                )
            )
        }
    }

    companion object {
        fun pose(eye: Pos, end: Pos, frame: Int): Pos {
            val t = (frame / 10.0).coerceIn(0.0, 1.0)
            val u = t * t * (3 - 2 * t)
            val delta =
                Math.IEEEremainder((eye.yaw() - end.yaw()).toDouble(), 360.0).coerceIn(-25.0, 25.0)
            return Pos(
                eye.x() + (end.x() - eye.x()) * u,
                eye.y() + (end.y() - eye.y()) * u,
                eye.z() + (end.z() - eye.z()) * u,
                (end.yaw() + delta * (1 - u)).toFloat(),
                (end.pitch() + (eye.pitch() - end.pitch()).coerceIn(-15f, 15f) * (1 - u)).toFloat(),
            )
        }

        fun open(player: Player, end: Pos): FittingCamera? {
            val eye = player.position.add(0.0, player.eyeHeight, 0.0)
            if (eye.distanceSquared(end) > 100.0) return null
            val terrain =
                object : DisplayCamera.Terrain {
                    override fun ready(position: Pos) =
                        player.instance?.getChunkAt(position)?.isLoaded == true

                    override fun close() {}
                }
            if ((0..10).any { !terrain.ready(pose(eye, end, it)) }) return null
            val view = DisplayCamera(player, terrain)
            view.show(pose(eye, end, 0))
            return FittingCamera(player, view, eye, end)
        }
    }
}
