package gg.grounds.minestom.lobby.development

import gg.grounds.minestom.lobby.scene.GroundsNpcModelSource
import gg.grounds.minestom.lobby.scene.LobbySceneHost
import gg.grounds.scene.format.Npc
import gg.grounds.scene.format.SceneDocument
import net.minestom.server.MinecraftServer
import net.minestom.server.entity.Player
import net.minestom.server.event.Event
import net.minestom.server.event.EventNode
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import net.minestom.server.instance.Instance
import org.slf4j.LoggerFactory

/** Owns explicit development resources while retaining their bootstrap installation phases. */
internal class LobbyDevelopmentSetup(
    private val settings: LobbyDevelopmentSettings,
    private val instance: Instance,
    private val scene: SceneDocument?,
    private val pack: NpcDemoPack?,
) : AutoCloseable {
    private val logger = LoggerFactory.getLogger(LobbyDevelopmentSetup::class.java)
    private var nativeSolidPocs =
        if (settings.nativeSolidEnabled) {
            val stations =
                scene!!.elements.filterIsInstance<Npc>().filter {
                    it.id.value in NATIVE_SOLID_DEMO_IDS
                }
            require(stations.size == 3) { "Native SOLID demo stations missing" }
            stations.map { NativeSolidPoc(instance, it) }
        } else emptyList()
    private var demoAccess: StageNpcDemoAccess? = null
    private var demoCommand: StageNpcDemoCommand? = null

    /** Runs before spawn construction; permission lookup remains in the actual player callback. */
    fun prepareAccess(permitted: (Player) -> Boolean): (Player) -> Unit {
        val demo =
            if (settings.npcDemoEnabled)
                StageNpcDemoAccess(
                    instance,
                    scene?.elements?.filterIsInstance<Npc>()?.single {
                        it.id.value == "demo-hands"
                    },
                    permitted,
                )
            else null
        demoAccess = demo
        return { demo?.restore(it) }
    }

    /** Runs after readiness and LOD registration, on the module's event node. */
    fun registerDemo(node: EventNode<Event>) {
        val demo = demoAccess ?: return
        val command = StageNpcDemoCommand(demo)
        MinecraftServer.getCommandManager().register(command)
        demoCommand = command
        demo.register(node)
    }

    /** Runs after world admission so the listener sees its selected spawning instance. */
    fun registerPackOffer(
        node: EventNode<Event>,
        beforeOffer: (Player, java.util.UUID) -> Unit = { _, _ -> },
    ) {
        if (demoAccess == null || settings.npcInContentPack) return
        val selectedPack = requireNotNull(pack)
        // Minestom waits for the request's future before completing configuration.
        node.addListener(AsyncPlayerConfigurationEvent::class.java) {
            if (it.spawningInstance === instance && it.player.isOnline) {
                beforeOffer(it.player, selectedPack.id)
                selectedPack.offer(it.player)
            }
        }
    }

    /**
     * Runs after the module starts the same scene host; captured probes retain their own fences.
     */
    fun start(host: LobbySceneHost?) {
        nativeSolidPocs.forEach { probe ->
            host!!
                .ready
                .thenCompose { probe.start() }
                .whenComplete { _, error ->
                    if (error != null)
                        logger.warn(
                            "Native SOLID probe startup failed (station={})",
                            probe.stationId,
                            error,
                        )
                    else
                        logger.info(
                            "Native SOLID probe ready (station={}, cubes={})",
                            probe.stationId,
                            probe.cubes.size,
                        )
                }
        }
    }

    override fun close() {
        nativeSolidPocs.forEach { it.close() }
        nativeSolidPocs = emptyList()
        demoCommand?.let(MinecraftServer.getCommandManager()::unregister)
        demoCommand = null
        demoAccess?.close()
        demoAccess = null
    }

    companion object {
        /** Runs before world creation; disabled demos do not evaluate addon or model content. */
        fun configurePack(
            settings: LobbyDevelopmentSettings,
            addon: () -> LobbyNpcAddonSelection,
            content: GroundsNpcModelSource.ConfiguredSource,
        ): NpcDemoPack? =
            if (settings.npcDemoEnabled) NpcDemoPack.configured(addon(), content) else null
    }
}
