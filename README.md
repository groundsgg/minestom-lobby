# Minestom Lobby

The Grounds lobby application, implemented in Kotlin on Minestom with the Grounds runtime. It composes map loading, Scene/NPC rendering, Dialogue, the navigator, chat and optional service providers. See [release history](CHANGELOG.md) and [dependency pins](build.gradle.kts).

## Start here

Contributors need **JDK 25**, the checked-in Gradle wrapper and GitHub package-read credentials for Grounds build plugins and runtime dependencies. The repository is source-visible; it does **not** currently provide an anonymous build path. A fresh anonymous checkout fails during settings evaluation because `github.user` is absent; supplying placeholder credentials still cannot resolve the Grounds convention plugin. See [Contributing](CONTRIBUTING.md#dependency-access) for the exact boundary.

Keep credentials in your user Gradle properties, outside the checkout:

```properties
github.user=YOUR_GITHUB_USERNAME
github.token=YOUR_PACKAGE_READ_TOKEN
```

Build before starting the application:

```sh
./gradlew --no-parallel --max-workers=1 test
./gradlew --no-parallel --max-workers=1 spotlessApply
./gradlew --no-parallel --max-workers=1 build
```

For a local standalone online-mode lobby, the repository includes an [original neutral world](fixtures/neutral-lobby/README.md) without a Stage scene or licensed NPC requirements. Run from the repository root in a clean local shell:

```sh
GROUNDS_BIND_HOST=127.0.0.1 GROUNDS_BIND_PORT=25565 \
  GROUNDS_PROXY_MODE=auto GROUNDS_ONLINE_MODE=true \
  CHAT_GLOBAL_ENABLED=false CHAT_GROUP= ANALYTICS_ENABLED=false \
  GROUNDS_LOBBY_MAP_PATH="$PWD/fixtures/neutral-lobby" \
  ./gradlew --no-parallel --max-workers=1 run
```

`GROUNDS_BIND_HOST`, `GROUNDS_BIND_PORT` and `GROUNDS_SERVER_BRAND` configure the runtime address and brand. Unset published-map (`GROUNDS_LOBBY_MAP`), `NATS_URL`, Agones SDK ports, permissions/notifications, `VOICE_HOST`, LOD serving/pilot, Stage NPC demo/dialogue preview/native probe, NPC content/addon and dialogue distribution/binding inputs. Unset Velocity/Bungee forwarding inputs too: `auto` with a Velocity secret selects forwarding even with online mode enabled. Do not pass `-Dgrounds.npc.content` or private build/review overrides. See [local runtime prerequisites](CONTRIBUTING.md#local-runtime-and-content) for the explicit environment reset. This path still requires build artifact access; it is not a credential-free public SDK demo. The [Dialogue SDK's neutral standalone example](https://github.com/groundsgg/library-dialogue/tree/main/examples/standalone-minestom) serves that separate use case.

The settings provider can still attempt its default NATS invalidation connection and report degraded settings when no backend is available; this is not a network-free runtime. The included fixture and offline subprocess tests establish stored terrain and server-side startup/admission/shutdown wiring. A fresh checkout/package-access run of this online command and an authenticated compatible Minecraft client join/spawn remain separate qualification gates.

Behind Velocity, configure modern forwarding and the matching secret, then enable the desired shared chat behavior. See [operations](docs/operations.md#behind-velocity) before connecting players. Shared chat, reports and routing use network services/proxy delivery; remote players must not be assumed local.

## Find the right entry point

| Goal                                                    | Entry point                                                                                     |
| ------------------------------------------------------- | ----------------------------------------------------------------------------------------------- |
| Build, test or contribute                               | [Contributing](CONTRIBUTING.md)                                                                 |
| Understand current packages and lifecycle               | [Architecture](docs/architecture.md)                                                            |
| Configure world, proxy, chat or service providers       | [Operations](docs/operations.md)                                                                |
| Author or qualify a scene / private NPC distribution    | [Scene and asset operations](docs/operations.md#versioned-lobby-scene)                          |
| Author a Guide Story or verify its private distribution | [Dialogue authoring and admission](docs/operations.md#optional-dialogue-startup-verification)   |
| Configure ordinary LOD serving                          | [LOD serving](docs/lod-serving.md)                                                              |
| Inspect the older finite pilot                          | [LOD pilot](docs/lod-pilot.md)                                                                  |
| Inspect historical decisions and results                | [Historical plans](docs/superpowers/plans), [historical specifications](docs/superpowers/specs) |

Licensed NPC archives stay external to Git and public artifacts. Private distribution qualification, native-client acceptance, real multi-proxy transfers and deployment are separate checks; a successful build does not activate a map or publish a pack.

## License

Licensed under the [GNU Affero General Public License v3.0](LICENSE).
