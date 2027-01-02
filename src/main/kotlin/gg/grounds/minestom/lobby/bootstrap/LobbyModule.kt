package gg.grounds.minestom.lobby.bootstrap

import gg.grounds.GameServerRetirement
import gg.grounds.minestom.lobby.config.LobbyConfiguration
import gg.grounds.minestom.lobby.development.LobbyDevelopmentSetup
import gg.grounds.minestom.lobby.development.StageWardrobe
import gg.grounds.minestom.lobby.feature.cinematic.CinematicActors
import gg.grounds.minestom.lobby.feature.cinematic.CinematicRuntime
import gg.grounds.minestom.lobby.feature.cinematic.LobbyIntro
import gg.grounds.minestom.lobby.feature.dialogue.DialoguePackReadiness
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogueAdmission
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialoguePreparation
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogueRuntimeVerification
import gg.grounds.minestom.lobby.feature.dialogue.LobbyDialogues
import gg.grounds.minestom.lobby.feature.guide.LobbyGuideContent
import gg.grounds.minestom.lobby.feature.guide.guideSceneRenderers
import gg.grounds.minestom.lobby.feature.lod.LobbyLodPilot
import gg.grounds.minestom.lobby.feature.lod.LobbyLodServing
import gg.grounds.minestom.lobby.feature.spawn.LobbyEvents
import gg.grounds.minestom.lobby.feature.spawn.SpawnCommand
import gg.grounds.minestom.lobby.scene.*
import gg.grounds.minestom.lobby.scene.LobbySceneHost
import gg.grounds.minestom.lobby.scene.LobbySceneLoader
import gg.grounds.minestom.lobby.world.LobbyMap
import gg.grounds.minestom.lobby.world.LobbyPinWatcher
import gg.grounds.minestom.lobby.world.LobbyPinWatcherSetup
import gg.grounds.minestom.lobby.world.LobbyTerrain
import gg.grounds.minestom.lobby.world.LobbyWorld
import gg.grounds.minestom.lobby.world.WardrobeZone
import gg.grounds.modules.get
import gg.grounds.modules.register
import gg.grounds.npc.core.model.NpcModel
import gg.grounds.permissions.Permissions
import gg.grounds.resourcepacks.catalog.GroundsAssetCatalog
import gg.grounds.runtime.GroundsModule
import gg.grounds.runtime.GroundsServerContext
import gg.grounds.scene.format.AssetKey
import gg.grounds.scene.minestom.SceneRuntimeCreationResult
import gg.grounds.scene.minestom.SceneRuntimeFactory
import gg.grounds.scene.minestom.SceneRuntimeRequest
import io.micrometer.core.instrument.MeterRegistry
import java.util.concurrent.CompletionStage
import java.util.concurrent.TimeUnit
import net.minestom.server.MinecraftServer
import net.minestom.server.event.Event
import net.minestom.server.event.EventNode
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
    private var intro: LobbyIntro? = null
    private var spawnCommand: SpawnCommand? = null
    private var sceneHost: LobbySceneHost? = null
    private var world: LobbyMap? = null
    private var lodPilot: AutoCloseable? = null
    private var cinematics: CinematicRuntime? = null
    private var pinWatcher: LobbyPinWatcher? = null
    private var developmentSetup: LobbyDevelopmentSetup? = null

    override val id: String = "grounds.lobby"

    override fun install(ctx: GroundsServerContext) {
        val development = configuration.developmentSettings()
        val content = GroundsNpcModelSource.configured(configuration.npcContent)
        val demoPack =
            LobbyDevelopmentSetup.configurePack(
                development,
                configuration::npcAddonSelection,
                content,
            )
        val created = createWorld()
        world = created
        val (instanceContainer, spawn, loaded) = created
        val admission = LobbyDialogueAdmission(configuration.dialogueDistribution.required)
        val wardrobe: WardrobeZone?
        var stageDialogue: LobbyDialogues? = null
        var models: Map<AssetKey, NpcModel> = emptyMap()
        val prepared =
            try {
                val preparation =
                    LobbyDialoguePreparation.prepare(
                        loaded,
                        instanceContainer,
                        { ctx.services },
                        configuration.dialogueDistribution,
                        admission,
                        loadScene = {
                            val assets = GroundsAssetCatalog.catalog
                            LobbySceneLoader(
                                    assets,
                                    guideSceneRenderers(
                                        assets,
                                        content.load(assets).also { models = it },
                                    ),
                                )
                                .load(loaded)
                        },
                        sceneSelection = lobbyDialogueSceneSelection(development, loaded.source),
                        onComposition = { stageDialogue = it.dialogues },
                        presentation = configuration.dialoguePresentation,
                    )
                val request = preparation.request
                when (val decision = preparation.decision) {
                    is LobbyDialogueRuntimeVerification.Denied ->
                        logger.warn(
                            "Dialogue startup denied (sceneId={}, mapVersion={}, reason={})",
                            request?.identity?.sceneId?.value ?: "absent",
                            request?.identity?.mapVersion ?: "absent",
                            decision.code,
                        )
                    is LobbyDialogueRuntimeVerification.Admitted ->
                        logger.info(
                            "Dialogue startup admitted (sceneId={}, mapVersion={}, buildGeneration={})",
                            request?.identity?.sceneId?.value,
                            request?.identity?.mapVersion,
                            decision.buildGeneration,
                        )
                    LobbyDialogueRuntimeVerification.Unconfigured -> Unit
                }
                if (
                    admission.allowed &&
                        preparation.composition
                            ?.registrations
                            ?.containsKey(LobbyGuideContent.DIALOGUE_ID) == true
                )
                    logger.info(
                        "Prepared lobby guide successfully (sceneId={}, mapVersion={}, elementId={})",
                        request!!.identity.sceneId.value,
                        request.identity.mapVersion,
                        "spawn-guide",
                    )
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
                wardrobe =
                    configuration.cosmeticsPackPin?.let {
                        StageWardrobe.prepare(created, configuration.wardrobePreview)
                    }
                LobbyTerrain.prepare(created, centres)
                logger.info(
                    "Prepared lobby visitor terrain in {} ms (chunks={})",
                    (System.nanoTime() - started) / 1_000_000,
                    instanceContainer.chunks.size,
                )
                request
            } catch (failure: Exception) {
                stageDialogue?.closeAsync()
                // The lobby has no admission listener yet. Release the unused world.
                MinecraftServer.getInstanceManager().unregisterInstance(instanceContainer)
                throw failure
            }
        prepared?.scene?.elements?.filterIsInstance<gg.grounds.scene.format.Npc>()?.let { npcs ->
            ctx.services.register<gg.grounds.lobby.CompassNpc>(
                CompassDestinations(instanceContainer, npcs)
            )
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
        val setup = LobbyDevelopmentSetup(development, instanceContainer, prepared?.scene, demoPack)
        developmentSetup = setup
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
        val restoreDemo =
            setup.prepareAccess { player ->
                ctx.services.get<Permissions>()?.hasPermission(player.uuid, "grounds.scene.edit") ==
                    true
            }
        val arrival =
            if (configuration.introEnabled)
                LobbyIntro.load(loaded.root, instanceContainer, spawn, loaded.source)
            else null
        intro = arrival
        val preview =
            CinematicRuntime.load(
                loaded.root,
                instanceContainer,
                configuration.cinematicPackPin,
                arrival,
                configuration.cinematicHotbarFont,
                preparedDialogue,
                CinematicActors(
                    models,
                    prepared
                        ?.scene
                        ?.elements
                        ?.filterIsInstance<gg.grounds.scene.format.Npc>()
                        .orEmpty(),
                ),
            ) { player ->
                ctx.services.get<Permissions>()?.hasPermission(player.uuid, "grounds.scene.edit") ==
                    true
            }
        cinematics = preview
        val command =
            SpawnCommand(spawn) { player ->
                preview?.leave(player)
                arrival?.stop(player)
                restoreDemo(player)
            }
        MinecraftServer.getCommandManager().register(command)
        spawnCommand = command

        val node = ctx.eventNode("grounds-lobby")
        configuration.cosmeticsPackPin?.let { pin ->
            wardrobe?.register(node, instanceContainer)
            val ready = net.minestom.server.tag.Tag.Boolean("grounds:cosmetics-ready")
            DialoguePackReadiness { player, state ->
                    player.setTag(ready, state.ready && state.pin == pin)
                }
                .register(node, "grounds:cosmetics_pack")
        }
        arrival?.register(node, MinecraftServer.getCommandManager()) { preview?.stopPlayback(it) }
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
        setup.registerDemo(node)
        if (host == null) LobbyEvents.register(node, instanceContainer, spawn)
        else LobbyEvents.register(node, instanceContainer, spawn, host.ready) { host.isClosed }
        preview?.register(node, MinecraftServer.getCommandManager())
        setup.registerPackOffer(node) { player, id -> arrival?.expectPack(player, id) }
        MinecraftServer.getGlobalEventHandler().addChild(node)
        eventNode = node
        pinWatcher =
            LobbyPinWatcherSetup.start(
                loaded,
                configuration.pinWatcher,
                configuration.mapDistribution,
                // Looked up when needed: the Agones module may install after this one.
                retirement = { ctx.services.get<GameServerRetirement>() },
            )

        logger.info(
            "Installed lobby module successfully (serverType={}, environment={})",
            ctx.serverType,
            ctx.environment,
        )
    }

    override fun start() {
        // GroundsServer invokes module start only after MinecraftServer.start has enabled ticks.
        sceneHost?.start()
        developmentSetup?.start(sceneHost)
    }

    override fun stop() {
        cinematics?.close()
        cinematics = null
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
        intro?.close()
        intro = null
        developmentSetup?.close()
        developmentSetup = null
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
