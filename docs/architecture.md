# Lobby architecture

This describes the current source. The application is a single Gradle project with Kotlin sources in `gg.grounds.minestom.lobby`. Bootstrap and composition live in `bootstrap`; shared concrete adapters live in `integration`; explicitly selected demos live in `development`. Feature owners cover dialogue, guide speech, LOD and spawn, alongside scene and world packages. These are application integrations around the Scene, NPC and Dialogue libraries, not engines implemented by this application.

```mermaid
flowchart LR
    Main[Main / LobbyServer] --> Config[LobbyConfiguration]
    Config --> Providers[Grounds runtime and selected providers]
    Main --> Module[LobbyModule]
    Module --> World[LobbyWorld / MapDistribution]
    Module --> Prepared[LobbyDialoguePreparation]
    Prepared --> Scene[LobbySceneLoader / LobbySceneHost]
    Scene --> Renderers[LobbySceneRenderers / Scene / NPC SDKs]
    Prepared --> Dialogue[LobbyDialogues / Dialogue SDK]
    Dialogue --> Sessions[LobbyDialogueSessions]
    Dialogue --> Speech[Guide speech listener / output]
    Module --> Development[LobbyDevelopmentSetup]
    Module --> Watcher[LobbyPinWatcherSetup]
    Module --> LOD[Optional LOD adapters]
```

## Source and responsibility map

Configuration is captured once by [LobbyConfiguration](../src/main/kotlin/gg/grounds/minestom/lobby/config/LobbyConfiguration.kt). [Main](../src/main/kotlin/gg/grounds/minestom/lobby/bootstrap/Main.kt) delegates to [LobbyServer](../src/main/kotlin/gg/grounds/minestom/lobby/bootstrap/LobbyServer.kt), which disables Minestom's competing signal hook before configuration or provider discovery, selects runtime providers and builds the Grounds server. Provider selection is concrete: navigator, chat and settings are always selected; Agones, permissions, notifications and voice depend on their configured inputs. Notifications require permissions. The analytics module is installed unless explicitly disabled (`ANALYTICS_ENABLED=false`).

[LobbyModule](../src/main/kotlin/gg/grounds/minestom/lobby/bootstrap/LobbyModule.kt) owns installation and lifecycle composition. It creates the configured world, prepares the selected scene and dialogue synchronously, prepares terrain, then registers spawn admission, event listeners, development hooks and the optional map-pin watcher. [LobbyDialoguePreparation](../src/main/kotlin/gg/grounds/minestom/lobby/feature/dialogue/LobbyDialoguePreparation.kt) captures authored inputs and operator selection before loading the scene, creates the composition used by the runtime request, and verifies that composition. A selected malformed or unsupported `scene.json` fails preflight; a present malformed authored Story, incompatible Story/scene pairing, or denied required authored runtime admission also fails preparation. An absent optional scene permits ordinary spawning; a denied optional legacy dialogue distribution also leaves ordinary spawning available. Static input validation and the later asynchronous runtime creation/readiness are separate gates.

## Feature owners

- **World and scene:** [LobbyWorld](../src/main/kotlin/gg/grounds/minestom/lobby/world/LobbyWorld.kt) and [MapDistribution](../src/main/kotlin/gg/grounds/minestom/lobby/world/MapDistribution.kt) resolve the local or CDN-pinned map and preserve its loaded identity. [LobbySceneLoader](../src/main/kotlin/gg/grounds/minestom/lobby/scene/LobbySceneLoader.kt) validates and prepares scene inputs; [LobbySceneHost](../src/main/kotlin/gg/grounds/minestom/lobby/scene/LobbySceneHost.kt) asynchronously creates and closes the runtime. [LobbySceneRenderers](../src/main/kotlin/gg/grounds/minestom/lobby/scene/LobbySceneRenderers.kt) adapts shared Scene/NPC rendering, with [dialogue label visibility](../src/main/kotlin/gg/grounds/minestom/lobby/scene/LobbyDialogueLabels.kt) scoped to viewers of the matching dialogue NPC.
- **Dialogue and interactions:** [LobbyDialogues](../src/main/kotlin/gg/grounds/minestom/lobby/feature/dialogue/LobbyDialogues.kt) composes the host, locale preferences, renderers and speech listener. [LobbyDialogueSessions](../src/main/kotlin/gg/grounds/minestom/lobby/feature/dialogue/LobbyDialogueSessions.kt) owns connection identity and session lifetime under one lock; [LobbyDialogueLocale](../src/main/kotlin/gg/grounds/minestom/lobby/feature/dialogue/LobbyDialogueLocale.kt) resolves supported locales and refreshes sessions; [LobbyDialogueHostActions](../src/main/kotlin/gg/grounds/minestom/lobby/feature/dialogue/LobbyDialogueHostActions.kt) scopes finite menu actions to the current session and returns completion on the instance scheduler.
- **Guide speech:** [GuideSpeechListener](../src/main/kotlin/gg/grounds/minestom/lobby/feature/guide/speech/GuideSpeechListener.kt) accepts matching speaker, session, node-visit, render-revision and locale events. [GuideSpeechOutput](../src/main/kotlin/gg/grounds/minestom/lobby/feature/guide/speech/GuideSpeechOutput.kt), [GuideSpeechPlayback](../src/main/kotlin/gg/grounds/minestom/lobby/feature/guide/speech/GuideSpeechPlayback.kt) and [GuideSpeechMotion](../src/main/kotlin/gg/grounds/minestom/lobby/feature/guide/speech/GuideSpeechMotion.kt) own viewer-specific audio and additive head motion. [GuideSceneRendering](../src/main/kotlin/gg/grounds/minestom/lobby/feature/guide/GuideSceneRendering.kt) supplies a 50 ms detailed cadence only for the `spawn-guide` root (`partId == null`); other scene renderers keep the shared cadence. Dialogue reveal callbacks provide speech sampling; speech creates no independent scheduled task.
- **Development and map watcher:** [LobbyDevelopmentSettings](../src/main/kotlin/gg/grounds/minestom/lobby/development/LobbyDevelopmentSettings.kt) selects explicit probes and demos; [LobbyDevelopmentSetup](../src/main/kotlin/gg/grounds/minestom/lobby/development/LobbyDevelopmentSetup.kt) owns their access, listeners, commands and resources while keeping them in their required install/start phases. [LobbyPinWatcherSetup](../src/main/kotlin/gg/grounds/minestom/lobby/world/LobbyPinWatcherSetup.kt) starts the optional published-map watcher; [LobbyPinWatcher](../src/main/kotlin/gg/grounds/minestom/lobby/world/LobbyPinWatcher.kt) owns its NATS subscription and CDN poller. It is skipped for local maps or when `NATS_URL` is unset. LOD adapters remain optional.

## Startup and shutdown

The server bootstrap disables Minestom's signal shutdown before reading configuration or discovering providers. Grounds builds the server and calls module installation before Minestom starts ticking. Installation captures development settings, resolves world/content inputs, prepares the selected scene and dialogue, and registers admission only after preparation succeeds. Scene runtime creation begins in module `start`, after ticks are enabled, and is asynchronous; spawn admission waits for readiness within its bounded budget and rechecks the player's connection and closed state before assignment.

On shutdown, Grounds owns the signal-driven sequence. The lobby first closes its map watcher, then optional LOD and development resources; failures in this earlier cleanup can delay reaching the scene gate. It closes the scene host's admission gate before removing the event node and command; scene shutdown closes dialogue sessions and private output before closing the scene runtime. The lifecycle caller waits up to 30 seconds for cleanup on a non-tick thread. If cleanup fails or times out, provider teardown cannot safely continue. Late scene creation after closure is closed by its completion callback. The watcher fences polling and late messages before releasing its dispatcher and NATS connection; it does not wait for CDN reads or retract an already committed retirement.

## Session, scheduler and network boundaries

A dialogue session is tied to the exact `Player` object, connection and scene instance, not only to a UUID. `LobbyDialogueSessions` uses one lock for session mutation and identity checks. Provider menu futures are collected for cancellation and cancelled after leaving that lock because cancellation may enter a provider's own lock. Asynchronous menu completion returns to the Minestom instance scheduler and is rechecked against the current session before delivery. Player, instance and speaker objects remain borrowed live handles.

Minestom instance/tick scheduling owns entity and world mutations. Guide speech samples only confirmed reveal callbacks, and its output owns viewer-specific playback and motion leases. Scene runtime readiness gates local admission; it does not establish provider availability or successful network-wide delivery. Identity, presence, permissions, routing, shared chat and durable delivery remain the responsibility of existing network services and providers. A player connected to another proxy is not local to this server. Local fixtures and static validation do not prove multi-proxy delivery or native-client acceptance.

## Configuration and contributor path

See [operations](operations.md) for environment inputs, map/pack handling and private distribution contracts. The [contributor guide](../CONTRIBUTING.md#dependency-access) and [README](../README.md#start-here) document the actual JDK 25 and authenticated package-read boundary; a source-visible checkout does not currently provide an anonymous build. The always-selected settings provider can still attempt its default NATS invalidation connection and report degraded settings without a backend, so this is not a network-free runtime. The delivered [neutral fixture README](../fixtures/neutral-lobby/README.md) describes the original local world, links to the root start command and documents the generation recipe.

[Historical plans](superpowers/plans) and [specifications](superpowers/specs) preserve decisions and measured results. They do not replace current source or reopen waived acceptance scope. Building the application does not activate a map, publish a pack or deploy the service.
