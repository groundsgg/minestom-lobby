package gg.grounds.minestom.lobby.feature.cinematic

import gg.grounds.cinematic.actor.*
import gg.grounds.cinematic.core.Pose
import gg.grounds.cinematic.core.Vec3
import gg.grounds.npc.core.animation.NpcPoseSampler
import gg.grounds.npc.core.math.*
import gg.grounds.npc.core.model.NpcModel
import gg.grounds.npc.minestom.transform.NpcDisplayTransforms
import gg.grounds.npc.minestom.transform.NpcRenderTransform
import gg.grounds.scene.format.AssetKey
import gg.grounds.scene.format.Npc
import kotlin.math.*
import net.minestom.server.component.DataComponents
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.*
import net.minestom.server.entity.metadata.display.ItemDisplayMeta
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import net.minestom.server.network.packet.server.play.*
import net.minestom.server.network.packet.server.play.data.PositionPath

/** Snapshot of the same installed models and visible map elements as the lobby renderer. */
internal class CinematicActors(
    models: Map<AssetKey, NpcModel> = emptyMap(),
    elements: List<Npc> = emptyList(),
) {
    private val catalog = models.mapKeys { it.key.value }
    private val templates = elements.filter { it.visible }.associateBy { it.id.value }

    private fun resolve(role: Actor): NpcModel? =
        when (role.source) {
            ActorSource.MODEL -> catalog[role.reference]
            ActorSource.TEMPLATE -> templates[role.reference]?.let { catalog[it.body.value] }
            ActorSource.WORLD -> null // A preview never takes control of a shared character.
        }

    private fun legacy(role: Actor) = role.source == ActorSource.MODEL && role.reference == "guard"

    fun validate(role: Actor) {
        val supported =
            if (legacy(role)) MarketGuard.animations.keys
            else requireNotNull(resolve(role)).animations.keys
        require(role.clips.all { it.clip in supported })
        require(role.points.all { it.custom == null || it.custom in supported })
    }

    fun bind(player: Player, role: Actor): ActorBinding {
        if (legacy(role)) return MarketGuard(player)
        val scale =
            if (role.source == ActorSource.TEMPLATE)
                templates.getValue(role.reference).transform.scale.let {
                    NpcVector3(it.x, it.y, it.z)
                }
            else NpcVector3(1.0, 1.0, 1.0)
        return PersonalActor(player, requireNotNull(resolve(role)), scale)
    }
}

/**
 * Sample the NPC skeleton at the absolute cinematic time, including after pauses and seeks.
 * Displays are packet-only. They never enter the world entity tracker or run an animation clock.
 */
private class PersonalActor(
    private val player: Player,
    private val model: NpcModel,
    private val scale: NpcVector3,
) : ActorBinding {
    private val facing = NpcMatrix.rotation(NpcVector3(0.0, 180.0, 0.0))
    private val binding = NpcPoseSampler.prepare(model, facing)
    private val parts =
        model.parts.map { part ->
            Entity(EntityType.ITEM_DISPLAY).apply {
                editEntityMeta(ItemDisplayMeta::class.java) {
                    it.setItemStack(
                        ItemStack.of(Material.PAPER).with(DataComponents.ITEM_MODEL, part.model)
                    )
                    it.setTransformationInterpolationDuration(2)
                    it.setViewRange(2f)
                }
            }
        }
    private var last: Pos? = null
    private var closed = false
    override val clips = model.animations.mapValues { it.value.lengthSeconds }

    override fun anchor(name: String, root: RootPose): Vec3? {
        val point =
            when (name) {
                "head" -> model.headBone?.origin
                "body" -> model.bounds.center
                "feet" -> NpcVector3.ZERO
                else -> model.bones.find { it.id == name }?.origin
            } ?: return null
        val theta = Math.toRadians(root.yaw)
        val x = point.x * scale.x
        val z = point.z * scale.z
        val p = root.position
        return Vec3(
            p.x + x * cos(theta) - z * sin(theta),
            p.y + point.y * scale.y,
            p.z + x * sin(theta) + z * cos(theta),
        )
    }

    override fun render(root: RootPose, clip: ClipPose, head: Pose) {
        check(!closed)
        val x = head.lookAt.x - head.position.x
        val z = head.lookAt.z - head.position.z
        val pitch = Math.toDegrees(atan2(head.position.y - head.lookAt.y, hypot(x, z)))
        val yaw = Math.IEEEremainder(Math.toDegrees(atan2(-x, z)) - root.yaw, 360.0)
        val pose = binding.sample(clip.clip, clip.seconds, NpcVector3(pitch, -yaw, 0.0))
        val p = root.position
        val pos = Pos(p.x, p.y, p.z)
        val transform =
            NpcRenderTransform(
                NpcTransform(NpcVector3.ZERO, NpcVector3(0.0, -root.yaw, 0.0), scale)
            )
        val previous = last
        last = pos
        parts.forEachIndexed { index, display ->
            if (previous == null)
                player.sendPacket(
                    SpawnEntityPacket(
                        display.entityId,
                        display.uuid,
                        EntityType.ITEM_DISPLAY,
                        pos,
                        0f,
                        0,
                        Vec.ZERO,
                    )
                )
            else if (previous != pos)
                player.sendPacket(
                    EntityPositionSyncPacket(
                        display.entityId,
                        PositionPath.Linear(pos),
                        0f,
                        0f,
                        0f,
                        false,
                    )
                )
            val meta = display.entityMeta as ItemDisplayMeta
            val changed =
                NpcDisplayTransforms.applyModel(meta, transform, facing * pose.parts[index])
            if (previous == null || changed) {
                meta.setTransformationInterpolationStartDelta(0)
                player.sendPacket(display.metadataPacket)
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        if (last != null && player.isOnline)
            parts.forEach { player.sendPacket(DestroyEntitiesPacket(it.entityId)) }
    }
}
