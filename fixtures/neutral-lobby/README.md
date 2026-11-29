# Neutral Lobby contributor world

This original repository-owned world is licensed under the repository's [GNU AGPL v3.0](../../LICENSE). It was generated from the explicit recipe in [NeutralLobbyWorldFixture.kt](../../src/test/kotlin/gg/grounds/minestom/lobby/world/NeutralLobbyWorldFixture.kt), using the published Minestom dependency declared in [build.gradle.kts](../../build.gradle.kts). No terrain, models, audio, textures or other bytes were copied from the private Lobby, Stage maps or licensed content.

The only populated chunk is `(0, 0)`: a 16 × 16 stone platform at `y=64`, spanning `x=0..15` and `z=0..15`, with air above and below. `map.json` places the spawn at `(8.5, 65, 8.5)`, yaw and pitch zero. The world contains no scene, Story, entities or resource-pack requirement. Outside the platform is empty space; this is a small contributor fixture, not a playable production lobby.

Start the world with the [README command](../../README.md#start-here). The real-bootstrap subprocess tests copy the two world inputs to a temporary directory and verify persisted terrain, spawn, ticks, server-side admission and JVM-hook shutdown. Their explicit offline test configuration does not qualify online authentication or a Minecraft client join.

To generate a new world after configuring JDK 25 and package access:

```sh
./gradlew --no-parallel --max-workers=1 generateNeutralLobbyWorld
```

The default output is `build/fixtures/neutral-lobby`. For another new output directory, supply `-PneutralFixtureOutput=/absolute/path/to/new-world`. The generator refuses any existing output, including a file or symlink, saves the chunk, then reopens it through `LobbyWorld.open` and checks the platform, air and spawn. A failed generation may leave its newly created directory for inspection; select a new output directory for another attempt. It never updates this checked-in fixture automatically.

The block recipe and spawn metadata are reproducible. Anvil region timestamps may vary, so byte-identical region output is not promised. Replacing the checked-in world requires an explicit reviewed update, with generator/reopen and real-bootstrap tests repeated.
