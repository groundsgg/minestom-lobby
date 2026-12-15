package gg.grounds.minestom.lobby.scene

import gg.grounds.lobby.CompassNpc
import gg.grounds.lobby.scene.LobbySceneCatalogs
import gg.grounds.scene.format.ApplicationAction
import gg.grounds.scene.format.Npc
import gg.grounds.scene.format.SceneTrigger
import gg.grounds.scene.format.StringArgument
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance

internal fun compassDestinations(npcs: List<Npc>): Map<String, List<Pos>> =
    npcs
        .flatMap { npc ->
            val origin = npc.transform.position
            val point = Pos(origin.x, origin.y, origin.z, -npc.transform.rotation.yaw.toFloat(), 0f)
            npc.bindings
                .filter { it.trigger == SceneTrigger.RIGHT_CLICK }
                .flatMap { binding ->
                    binding.actions.filterIsInstance<ApplicationAction>().mapNotNull { action ->
                        val game =
                            when (action.key) {
                                LobbySceneCatalogs.OPEN_DUEL_MENU -> "duel"
                                LobbySceneCatalogs.TOGGLE_QUEUE ->
                                    when (
                                        (action.arguments[LobbySceneCatalogs.MODE]
                                                as? StringArgument)
                                            ?.value
                                    ) {
                                        "bedwars-2x1",
                                        "bedwars-squads" -> "bedwars"
                                        "keystone-2x1",
                                        "keystone-squads" -> "keystone"
                                        "survivalgames-solo" -> "survivalgames"
                                        "getdown" -> "getdown"
                                        else -> null
                                    }
                                else -> null
                            }
                        game?.let { it to point }
                    }
                }
        }
        .groupBy({ it.first }, { it.second })

internal class CompassDestinations(private val instance: Instance, npcs: List<Npc>) : CompassNpc {
    private val destinations = compassDestinations(npcs)

    private fun landing(player: Player, gameId: String): Pos? {
        if (!player.isOnline || player.instance !== instance) return null
        for (origin in
            destinations[gameId].orEmpty().sortedBy { it.distanceSquared(player.position) }) {
            for (distance in listOf(2.5, 2.0, 3.0)) {
                val front = origin.add(origin.direction().mul(distance))
                val feet =
                    Pos(front.blockX() + 0.5, front.blockY().toDouble(), front.blockZ() + 0.5)
                if (instance.getChunkAt(feet)?.isLoaded != true) continue
                if (
                    instance.getBlock(feet.sub(0.0, 1.0, 0.0)).isSolid &&
                        instance.getBlock(feet).isAir &&
                        instance.getBlock(feet.add(0.0, 1.0, 0.0)).isAir
                )
                    return feet.withLookAt(origin)
            }
        }
        return null
    }

    override fun available(player: Player, gameId: String) = landing(player, gameId) != null

    override fun teleport(player: Player, gameId: String): Boolean {
        val point = landing(player, gameId) ?: return false
        player.teleport(point)
        return true
    }
}
