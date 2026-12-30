package gg.grounds.minestom.lobby.feature.cinematic

// Adapted from Grounds Cinematic 0.8.0. See META-INF/LICENSE-cinematic-examples.txt.
import gg.grounds.cinematic.core.Pose
import gg.grounds.cinematic.core.Vec3
import gg.grounds.cinematic.visual.VisualChannel
import gg.grounds.cinematic.visual.VisualEffect
import gg.grounds.cinematic.visual.VisualLease
import gg.grounds.cinematic.visual.VisualRegistry
import kotlin.math.roundToInt
import net.kyori.adventure.key.Key
import net.minestom.server.entity.Player
import net.minestom.server.network.packet.server.common.PostEffectsPacket
import net.minestom.server.network.packet.server.play.ParticlePacket
import net.minestom.server.particle.Particle

private val edge = VisualEffect(VisualChannel.PACK, "cinematic:vignette")
private val sparks = VisualEffect(VisualChannel.PARTICLE, "demo:sparks")

/** Only offer shader passes to viewers with the verified cinematic pack. */
internal fun sceneEffects(
    player: Player,
    packed: Boolean,
    pivot: Vec3,
    fadeEnd: Double,
): VisualRegistry {
    val registry = VisualRegistry(packed)
    registry.register(edge) {
        object : VisualLease {
            var last = 0

            fun set(level: Int) {
                if (last == level || !player.isOnline) return
                val keys =
                    if (level == 0) emptyList() else listOf(Key.key("cinematic", "vignette_$level"))
                player.sendPacket(PostEffectsPacket(keys))
                last = level
            }

            override fun render(seconds: Double, intensity: Double, pose: Pose): Pose {
                val gain =
                    if (fadeEnd == 0.0) 1.0 else ((seconds - fadeEnd) / 0.25).coerceIn(0.0, 1.0)
                set((20 * intensity * gain).roundToInt())
                return pose
            }

            override fun close() {
                set(0)
            }
        }
    }
    registry.register(sparks) {
        object : VisualLease {
            var previous = -1

            override fun render(seconds: Double, intensity: Double, pose: Pose): Pose {
                val step = (seconds * 5).toInt()
                if (step != previous && intensity > 0) {
                    player.sendPacket(
                        ParticlePacket(
                            Particle.END_ROD,
                            pivot.x,
                            pivot.y + 1.6,
                            pivot.z + 1.0,
                            1.3f,
                            .6f,
                            .2f,
                            .01f,
                            (intensity * 6).roundToInt().coerceAtLeast(1),
                        )
                    )
                }
                previous = step
                return pose
            }

            override fun close() {}
        }
    }
    return registry
}
