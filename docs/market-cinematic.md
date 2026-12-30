# Cinematic previews

At world startup the lobby discovers scene documents in `cinematics/scenes/`.
Each file name must match the scene ID. The lobby validates each document and
its bindings independently. A broken scene does not disable its neighbours.
Keep camera paths within the loaded chunks of each viewer. Previews require
`grounds.scene.edit`.

## Play by ID

- Run `/cineplay <scene>` for a solo preview.
- Join with `/cineplay <scene> join`. Run `/cineplay <scene> start` to start only
  that scene's waiting group on this lobby instance.
- Use `/cineplay <scene> pause` or `/cineplay <scene> resume` for the group clock.
- Answer via the HUD or `/cineplay <scene> answer <choice>`. Each viewer follows
  their own branch. Sneak or use `/cineplay <scene> skip` to leave individually.

The [harbor example](../src/test/resources/cinematics/scenes/harbor.json) has no
template. Choose `pier` to visit the dock and hear its bell, or `beacon` for the
lighthouse. Scenes use their authored coordinates and default track values.
Sound IDs may refer to vanilla sound events. The [market example](../src/test/resources/cinematics/scenes/market.json)
also uses the guard model and the gate and footstep sound aliases. Neither
fixture is installed automatically.

## Market shortcut

When a valid `market.json` is present the following shortcuts remain available.

- Run `/market` for an independent preview. Starting the market cancels your
  pending or active intro, including while your pack is loading.
- When the lobby intro is enabled, `/intro` at spawn switches your camera back
  once the intro is ready. Other market viewers keep their current playback.
- Use `/spawn` to leave either scene and return to spawn.
- Each participant runs `/market join` in the same lobby instance. A participant runs
  `/market start` to start the waiting group together.
- Use `/market pause` and `/market resume` to control the shared clock.
- Use the mouse wheel or your left and right movement keys to select an answer.
  Jump to confirm.
  While text is appearing, jump once to reveal the line and again to confirm.
  Each viewer chooses independently. The locked camera stays in place.
  You can also use `/market gate` or `/market square`.
- Press Shift or use `/market skip` to leave the queue or playback individually.

## Client checks

Set `GROUNDS_CINEMATIC_PACK_SHA256` to the proxy's `DIALOGUE_ASSET_PIN` only
when the exact platform pack identified by `DIALOGUE_PACK_SHA1` contains the cinematic
passes. This value identifies the asset revision. The lobby matches it against
the proxy's `grounds:dialogue_pack` readiness pin. Missing or mismatched confirmation selects the particle fallback.
Losing confirmation during a packed preview ends that viewer's session.

The Minestom dialogue host presents every line through its native HUD with the
speaker, typing animation, sounds and answers below the text. The cinematic
timeline owns timeouts, camera effects and branching. Without a confirmed SDK
asset pin, the host uses its native chat fallback.

To build a local preview pack, start with the cinematic pack for Minecraft
26.4.1 and the matching Lobby shadow JAR. Use a new destination file.

```sh
python3 tools/build_cinematic_dialogue_pack.py cinematic.zip build/libs/*-all.jar preview.zip
```

The tool checks font and texture hashes against the bundled dialogue manifest.
It adds HUD font variants with a 64-pixel lower baseline for the cinematic
camera. Use the printed SDK asset pin for both readiness settings and the
printed SHA-1 for the pack offer. Set `GROUNDS_CINEMATIC_HOTBAR_FONT=true`
only with these variants installed. Otherwise the native HUD keeps its usual
position. For a shared pack retain all regular NPC dialogue assets.

For [market acceptance](https://github.com/groundsgg/library-cinematic/issues/10),
check both endings, the guard animation, positional footsteps, fades and vignette
with the pack and particles without it. Pause a group, resume, then disconnect one
viewer. Verify camera, player controls and effects are restored on exit. Record the
map version and client observations after the in-game check.
