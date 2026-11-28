package gg.grounds.minestom.lobby.bootstrap

import gg.grounds.GameServerRetirement
import gg.grounds.minestom.lobby.config.LobbyConfiguration
import gg.grounds.minestom.lobby.development.NpcDemoPack
import gg.grounds.minestom.lobby.development.StageNpcDemoAccess
import gg.grounds.minestom.lobby.development.StageNpcDemoCommand
import gg.grounds.minestom.lobby.development.requireStageNpcDemoMap
import gg.grounds.minestom.lobby.feature.dialogue.DialoguePackReadiness
import gg.grounds.minestom.lobby.feature.dialogue.LobbyAuthoredDialogueCatalogue
import gg.grounds.minestom.lobby.feature.dialogue.LobbyAuthoredDialogueInputs
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogueAdmission
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogueRuntimeVerification
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogues
import gg.grounds.minestom.lobby.feature.dialogue.LobbySceneComposition
import gg.grounds.minestom.lobby.feature.guide.LobbyGuideContent
import gg.grounds.minestom.lobby.feature.lod.LobbyLodPilot
import gg.grounds.minestom.lobby.feature.lod.LobbyLodServing
import gg.grounds.minestom.lobby.feature.spawn.LobbyEvents
import gg.grounds.minestom.lobby.feature.spawn.SpawnCommand
import gg.grounds.minestom.lobby.scene.*
import gg.grounds.minestom.lobby.scene.LobbySceneHost
import gg.grounds.minestom.lobby.scene.LobbySceneLoader
import gg.grounds.minestom.lobby.world.LoadedLobbyMap
import gg.grounds.minestom.lobby.world.LobbyMap
import gg.grounds.minestom.lobby.world.LobbyMapSource
import gg.grounds.minestom.lobby.world.LobbyPinWatcher
import gg.grounds.minestom.lobby.world.LobbyRepin
import gg.grounds.minestom.lobby.world.LobbyTerrain
import gg.grounds.minestom.lobby.world.LobbyWorld
import gg.grounds.minestom.lobby.world.MapDistribution
import gg.grounds.modules.get
import gg.grounds.permissions.Permissions
import gg.grounds.resourcepacks.catalog.GroundsAssetCatalog
import gg.grounds.runtime.GroundsModule
import gg.grounds.runtime.GroundsServerContext
import gg.grounds.scene.minestom.SceneRuntimeCreationResult
import gg.grounds.scene.minestom.SceneRuntimeFactory
import gg.grounds.scene.minestom.SceneRuntimeRequest
import io.micrometer.core.instrument.MeterRegistry
import io.nats.client.Nats
import io.nats.client.Options
import java.util.concurrent.CompletionStage
import java.util.concurrent.TimeUnit
import net.minestom.server.MinecraftServer
import net.minestom.server.event.Event
import net.minestom.server.event.EventNode
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import net.minestom.server.thread.MinestomThread
import org.slf4j.LoggerFactory

internal class LobbyModule(
    private val fatalStop: () -> Unit,
    private val configuration: LobbyConfiguration,
    private val createWorld: () -> LobbyMap = {
        LobbyWorld.createInstance(configuration.world, configuration.mapDistribution)
    },
    private val createRuntime:
        (SceneRuntimeRequest) -> CompletionStage<SceneRuntimeCreationResult> =
        SceneRuntimeFactory::create,
) : GroundsModule {
    private val logger = LoggerFactory.getLogger(LobbyModule::class.java)
    private var eventNode: EventNode<Event>? = null
    private var spawnCommand: SpawnCommand? = null
    private var sceneHost: LobbySceneHost? = null
    private var world: LobbyMap? = null
    private var lodPilot: AutoCloseable? = null
    private var pinWatcher: LobbyPinWatcher? = null
    private var demoAccess: StageNpcDemoAccess? = null
    private var demoCommand: StageNpcDemoCommand? = null
    private var nativeSolidPocs = emptyList<gg.grounds.minestom.lobby.development.NativeSolidPoc>()

    override val id: String = "grounds.lobby"

    override fun install(ctx: GroundsServerContext) {
        val development = configuration.developmentSettings()
        val demoEnabled = development.npcDemoEnabled
        val dialoguePreview = development.dialoguePreviewEnabled
        val nativeSolidEnabled = development.nativeSolidEnabled
        val content = GroundsNpcModelSource.configured(configuration.npcContent)
        val demoPack =
            if (demoEnabled) NpcDemoPack.configured(configuration.npcAddonSelection(), content)
            else null
        val created = createWorld()
        world = created
        val (instanceContainer, spawn, loaded) = created
        val admission =
            gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogueAdmission(
                configuration.dialogueDistribution.required
            )
        var composition: gg.grounds.minestom.lobby.feature.dialogue.LobbySceneComposition? = null
        var stageDialogue: LobbyDialogues? = null
        val prepared =
            try {
                val authoredInputs =
                    LobbyAuthoredDialogueInputs.read(loaded.root.toAbsolutePath().normalize())
                val operatorPreparation =
                    LobbyDialogueRuntimeVerification.prepare(configuration.dialogueDistribution)
                val catalogue =
                    LobbyAuthoredDialogueCatalogue.load(
                        authoredInputs,
                        operatorPreparation as? LobbyDialogueRuntimeVerification.Prepared,
                    )
                val candidate = (catalogue as? LobbyAuthoredDialogueCatalogue.Present)?.candidate
                require(candidate == null || (!dialoguePreview && !nativeSolidEnabled)) {
                    "Authored Story cannot use a transformed scene"
                }
                val assets = GroundsAssetCatalog.catalog
                LobbySceneLoader(assets, LobbySceneRenderers(assets, content.load(assets)))
                    .load(loaded)
                    .also {
                        require(candidate == null || it != null) {
                            "Authored Story requires a scene"
                        }
                    }
                    ?.let { prepared ->
                        if (nativeSolidEnabled)
                            prepared.copy(
                                scene =
                                    gg.grounds.minestom.lobby.development.nativeSolidDemoScene(
                                        prepared.scene
                                    )
                            )
                        else prepared
                    }
                    .also { if (demoEnabled) requireStageNpcDemoMap(loaded.source, it?.scene) }
                    ?.let { prepared ->
                        val composed =
                            if (candidate != null)
                                LobbySceneComposition.createAuthored(
                                    prepared,
                                    instanceContainer,
                                    ctx.services,
                                    candidate,
                                    admission,
                                )
                            else
                                gg.grounds.minestom.lobby.feature.dialogue.LobbySceneComposition
                                    .create(
                                        prepared,
                                        instanceContainer,
                                        ctx.services,
                                        dialoguePreview,
                                        admission,
                                    )
                        composition = composed
                        stageDialogue = composed.dialogues
                        composed.request
                    }
                    .also {
                        candidate?.requireUnchanged()
                        val decision =
                            if (operatorPreparation is LobbyDialogueRuntimeVerification.Prepared)
                                LobbyDialogueRuntimeVerification.verify(
                                    operatorPreparation,
                                    loaded.root.resolve("scene.json"),
                                    composition,
                                    dialoguePreview || nativeSolidEnabled,
                                )
                            else
                                when (operatorPreparation) {
                                    is LobbyDialogueRuntimeVerification.Denied ->
                                        LobbyDialogueRuntimeVerification.Denied(
                                            operatorPreparation.code
                                        )
                                    else -> LobbyDialogueRuntimeVerification.Unconfigured
                                }
                        require(
                            candidate == null ||
                                decision is LobbyDialogueRuntimeVerification.Admitted
                        ) {
                            "Authored Story runtime admission denied: $decision"
                        }
                        candidate?.requireUnchanged()
                        admission.complete(decision)
                        when (decision) {
                            is gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogueRuntimeVerification.Denied ->
                                logger.warn(
                                    "Dialogue startup denied (sceneId={}, mapVersion={}, reason={})",
                                    it?.identity?.sceneId?.value ?: "absent",
                                    it?.identity?.mapVersion ?: "absent",
                                    decision.code,
                                )
                            is gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogueRuntimeVerification.Admitted ->
                                logger.info(
                                    "Dialogue startup admitted (sceneId={}, mapVersion={}, buildGeneration={})",
                                    it?.identity?.sceneId?.value,
                                    it?.identity?.mapVersion,
                                    decision.buildGeneration,
                                )
                            gg.grounds.minestom.lobby.feature.dialogue
                                .LobbyDialogueRuntimeVerification
                                .Unconfigured -> Unit
                        }
                        if (
                            admission.allowed &&
                                composition
                                    ?.registrations
                                    ?.containsKey(
                                        gg.grounds.minestom.lobby.feature.guide.LobbyGuideContent
                                            .DIALOGUE_ID
                                    ) == true
                        )
                            logger.info(
                                "Prepared lobby guide successfully (sceneId={}, mapVersion={}, elementId={})",
                                composition.request.identity.sceneId.value,
                                composition.request.identity.mapVersion,
                                "spawn-guide",
                            )
                    }
                    .also { request ->
                        val started = System.nanoTime()
                        val centres =
                            request
                                ?.scene
                                ?.elements
                                ?.filterIsInstance<gg.grounds.scene.format.Npc>()
                                ?.map { npc ->
                                    npc.transform.position.let {
                                        net.minestom.server.coordinate.Vec(it.x, it.y, it.z)
                                    }
                                }
                                .orEmpty()
                        LobbyTerrain.prepare(created, centres)
                        logger.info(
                            "Prepared lobby visitor terrain in {} ms (chunks={})",
                            (System.nanoTime() - started) / 1_000_000,
                            instanceContainer.chunks.size,
                        )
                    }
            } catch (failure: Exception) {
                stageDialogue?.closeAsync()
                // The lobby has no admission listener yet. Release the unused world.
                MinecraftServer.getInstanceManager().unregisterInstance(instanceContainer)
                throw failure
            }
        val preparedDialogue = stageDialogue
        val host =
            prepared?.let { request ->
                LobbySceneHost(
                    { createRuntime(request) },
                    { preparedDialogue?.closeAsync() },
                    fatalStop,
                )
            }
        if (nativeSolidEnabled) {
            val stations =
                prepared!!.scene.elements.filterIsInstance<gg.grounds.scene.format.Npc>().filter {
                    it.id.value in gg.grounds.minestom.lobby.development.NATIVE_SOLID_DEMO_IDS
                }
            require(stations.size == 3) { "Native SOLID demo stations missing" }
            nativeSolidPocs =
                stations.map {
                    gg.grounds.minestom.lobby.development.NativeSolidPoc(instanceContainer, it)
                }
        }
        sceneHost = host
        if (prepared != null)
            logger.info(
                "Prepared lobby scene {} (map={}, version={}, assets={}, actions={})",
                prepared.identity.sceneId.value,
                prepared.identity.mapId,
                prepared.identity.mapVersion,
                prepared.assets.version,
                prepared.actions.version,
            )
        if (admission.allowed && preparedDialogue != null && prepared != null)
            logger.info(
                "Prepared lobby dialogues successfully (sceneId={}, mapVersion={})",
                prepared.identity.sceneId.value,
                prepared.identity.mapVersion,
            )
        val demo =
            if (demoEnabled)
                StageNpcDemoAccess(
                    instanceContainer,
                    prepared
                        ?.scene
                        ?.elements
                        ?.filterIsInstance<gg.grounds.scene.format.Npc>()
                        ?.single { it.id.value == "demo-hands" },
                ) { player ->
                    ctx.services
                        .get<Permissions>()
                        ?.hasPermission(player.uuid, "grounds.scene.edit") == true
                }
            else null
        demoAccess = demo
        val command = SpawnCommand(spawn) { demo?.restore(it) }
        MinecraftServer.getCommandManager().register(command)
        spawnCommand = command

        val node = ctx.eventNode("grounds-lobby")
        preparedDialogue?.let { dialogue ->
            DialoguePackReadiness(dialogue::confirmPack).register(node)
        }
        val lod = configuration.lodSettings()
        lodPilot =
            if (lod.serving != null)
                LobbyLodServing.install(
                    node,
                    created,
                    lod.serving,
                    { ctx.services.get<Permissions>() },
                    { ctx.services.get<MeterRegistry>() },
                )
            else
                LobbyLodPilot.install(
                    node,
                    created,
                    lod.pilot,
                    { ctx.services.get<Permissions>() },
                    { ctx.services.get<MeterRegistry>() },
                )
        if (demo != null) {
            val testCommand = StageNpcDemoCommand(demo)
            MinecraftServer.getCommandManager().register(testCommand)
            demoCommand = testCommand
            demo.register(node)
        }
        if (host == null) LobbyEvents.register(node, instanceContainer, spawn)
        else LobbyEvents.register(node, instanceContainer, spawn, host.ready) { host.isClosed }
        if (demo != null) {
            val pack = requireNotNull(demoPack)
            // Minestom waits for the request's future before completing configuration.
            node.addListener(AsyncPlayerConfigurationEvent::class.java) {
                if (it.spawningInstance === instanceContainer && it.player.isOnline)
                    pack.offer(it.player)
            }
        }
        MinecraftServer.getGlobalEventHandler().addChild(node)
        eventNode = node
        watchPins(loaded, ctx)

        logger.info(
            "Installed lobby module successfully (serverType={}, environment={})",
            ctx.serverType,
            ctx.environment,
        )
    }

    override fun start() {
        // GroundsServer invokes module start only after MinecraftServer.start has enabled ticks.
        sceneHost?.start()
        nativeSolidPocs.forEach { probe ->
            sceneHost!!
                .ready
                .thenCompose { probe.start() }
                .whenComplete { _, error ->
                    if (error != null) logger.warn("Native SOLID probe could not start", error)
                    else
                        logger.info(
                            "Native SOLID probe ready (station={}, cubes={})",
                            probe.stationId,
                            probe.cubes.size,
                        )
                }
        }
    }

    /**
     * Retires this lobby when its map is re-pinned; see [LobbyRepin]. Only a published map can be
     * re-pinned: a lobby on the image's baked-in world got there because the map service was
     * unreachable, and retiring it would only start another one that cannot reach it either.
     */
    private fun watchPins(loaded: LoadedLobbyMap, ctx: GroundsServerContext) {
        val source = loaded.source as? LobbyMapSource.Published ?: return
        val natsUrl = configuration.pinWatcher.natsUrl
        if (natsUrl.isNullOrBlank()) {
            logger.info(
                "Lobby map pin watcher disabled (map={}, reason=nats_unset)",
                source.address,
            )
            return
        }
        val distribution = MapDistribution(configuration.mapDistribution)
        pinWatcher =
            LobbyPinWatcher.start(
                source = source,
                subject = "maps.pins.${distribution.environment}",
                pinnedOnCdn = { distribution.pinnedDigest(source.address) },
                // Looked up when needed: the Agones module may install after this one.
                retire = {
                    ctx.services.get<GameServerRetirement>()?.retire()
                        ?: logger.warn(
                            "Lobby map retirement unavailable (map={}, reason=service_missing)",
                            source.address,
                        )
                },
                connect = {
                    Nats.connectReconnectOnConnect(
                        Options.Builder().server(natsUrl).connectionName("lobby-pins").build()
                    )
                },
            )
    }

    override fun stop() {
        val watcher = pinWatcher
        pinWatcher = null
        runCatching { watcher?.close() }
            .onFailure { failure ->
                logger.warn(
                    "Lobby map pin watcher cleanup failed (module={}, reason={})",
                    id,
                    failure.javaClass.simpleName,
                )
            }
        runCatching { lodPilot?.close() }.onFailure { logger.warn("LOD pilot shutdown failed") }
        lodPilot = null
        nativeSolidPocs.forEach { it.close() }
        nativeSolidPocs = emptyList()
        demoCommand?.let(MinecraftServer.getCommandManager()::unregister)
        demoCommand = null
        demoAccess?.close()
        demoAccess = null
        // Close the admission gate first, even if an event already captured our listener node.
        val cleanup = sceneHost?.closeAsync()?.toCompletableFuture()
        eventNode?.let(MinecraftServer.getGlobalEventHandler()::removeChild)
        eventNode = null
        spawnCommand?.let(MinecraftServer.getCommandManager()::unregister)
        spawnCommand = null
        if (cleanup != null) {
            try {
                check(Thread.currentThread() !is MinestomThread) {
                    "Lobby scene shutdown must run on a non-tick lifecycle thread"
                }
                cleanup.get(30, TimeUnit.SECONDS)
            } catch (failure: Exception) {
                if (failure is InterruptedException) Thread.currentThread().interrupt()
                logger.error(
                    "Lobby scene cleanup failed or exceeded 30 seconds; provider teardown cannot safely continue",
                    failure,
                )
                throw IllegalStateException(
                    "Lobby scene cleanup did not complete successfully",
                    failure,
                )
            }
        }
    }
}
