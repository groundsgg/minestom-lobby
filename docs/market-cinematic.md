# Market cinematic preview

The lobby reads `cinematics/scenes/market.json` from the loaded world at startup. The
[example](../src/test/resources/cinematics/scenes/market.json) is a test resource. It is
not installed on other maps. Use a map with the matching market geometry and keep the
camera path within the player's loaded chunks.

Only players with `grounds.scene.edit` can start previews. The market template binds
`host` to a private guard, `door` to the authored pivot and `question` to the entry
question. The lobby accepts the guard model and the gate and footstep sound events.

## Controls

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
