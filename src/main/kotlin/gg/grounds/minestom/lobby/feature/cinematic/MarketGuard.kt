package gg.grounds.minestom.lobby.feature.cinematic

// Adapted from Grounds Cinematic 0.8.0. See META-INF/LICENSE-cinematic-examples.txt.
import gg.grounds.cinematic.actor.ActorBinding
import gg.grounds.cinematic.actor.ClipPose
import gg.grounds.cinematic.actor.RootPose
import gg.grounds.cinematic.core.Pose
import java.util.UUID
import kotlin.math.*
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.*
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import net.minestom.server.network.packet.server.play.*
import net.minestom.server.network.packet.server.play.data.PositionPath

/** Viewer-local guard. No entity is registered with the shared instance. */
internal class MarketGuard(
    private val viewer: Player,
    private val item: Material = Material.GOLDEN_AXE,
) : ActorBinding {
    private val id = Entity.generateId()
    private var visible = false
    override val clips = animations

    companion object {
        val animations =
            mapOf(
                "walk" to .8,
                "idle" to 3.0,
                "wave" to 2.0,
                "run" to .48,
                "sneak" to 1.4,
                "fly" to 2.0,
                "talk" to 1.0,
            )
    }

    override fun render(root: RootPose, clip: ClipPose, head: Pose) {
        val p = root.position
        val pos = Pos(p.x, p.y, p.z, root.yaw.toFloat(), 0f)
        if (!visible) {
            visible = true
            viewer.sendPacket(
                SpawnEntityPacket(
                    id,
                    UUID.randomUUID(),
                    EntityType.ARMOR_STAND,
                    pos,
                    pos.yaw(),
                    0,
                    Vec.ZERO,
                )
            )
            viewer.sendPacket(
                EntityEquipmentPacket(
                    id,
                    mapOf(
                        EquipmentSlot.HELMET to ItemStack.of(Material.PLAYER_HEAD),
                        EquipmentSlot.CHESTPLATE to ItemStack.of(Material.IRON_CHESTPLATE),
                        EquipmentSlot.LEGGINGS to ItemStack.of(Material.CHAINMAIL_LEGGINGS),
                        EquipmentSlot.BOOTS to ItemStack.of(Material.IRON_BOOTS),
                        EquipmentSlot.MAIN_HAND to ItemStack.of(item),
                    ),
                )
            )
        } else
            viewer.sendPacket(
                EntityPositionSyncPacket(
                    id,
                    PositionPath.Linear(pos),
                    pos.yaw(),
                    0f,
                    pos.yaw(),
                    false,
                )
            )
        val t = clip.seconds / (clips[clip.clip] ?: 1.0)
        val stride = if (clip.clip in listOf("walk", "run", "sneak")) sin(t * PI * 2) * 37 else 0.0
        val wave = if (clip.clip == "wave") min(1.0, min(t, 1 - t) * 6) else 0.0
        val x = head.lookAt.x - head.position.x
        val z = head.lookAt.z - head.position.z
        val pitch = Math.toDegrees(atan2(head.position.y - head.lookAt.y, hypot(x, z)))
        val yaw = Math.IEEEremainder(Math.toDegrees(atan2(-x, z)) - root.yaw, 360.0)
        viewer.sendPacket(
            EntityMetaDataPacket(
                id,
                mapOf(
                    MetadataDef.ENTITY_FLAGS.index() to Metadata.Byte(32),
                    MetadataDef.ArmorStand.ARMOR_STAND_FLAGS.index() to Metadata.Byte(28),
                    MetadataDef.ArmorStand.HEAD_ROTATION.index() to
                        Metadata.Rotation(Vec(pitch, yaw, 0.0)),
                    MetadataDef.ArmorStand.LEFT_LEG_ROTATION.index() to
                        Metadata.Rotation(Vec(stride, 0.0, 0.0)),
                    MetadataDef.ArmorStand.RIGHT_LEG_ROTATION.index() to
                        Metadata.Rotation(Vec(-stride, 0.0, 0.0)),
                    MetadataDef.ArmorStand.LEFT_ARM_ROTATION.index() to
                        Metadata.Rotation(Vec(-stride - .1, 0.0, -5.0)),
                    MetadataDef.ArmorStand.RIGHT_ARM_ROTATION.index() to
                        Metadata.Rotation(
                            Vec(
                                stride - 10 - wave * 105,
                                0.0,
                                -5 - wave * (48 + 16 * sin(t * 6 * PI)),
                            )
                        ),
                ),
            )
        )
    }

    override fun close() {
        if (visible && viewer.isOnline) viewer.sendPacket(DestroyEntitiesPacket(id))
        visible = false
    }
}
