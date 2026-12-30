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
- Use your left and right movement keys to select an answer and jump to confirm.
  Each viewer chooses independently. The locked camera stays in place.
  You can also use `/market gate` or `/market square`.
- Press Shift or use `/market skip` to leave the queue or playback individually.

## Client checks

Set `GROUNDS_CINEMATIC_PACK_SHA256` to the proxy's `DIALOGUE_ASSET_PIN` only
when the exact platform pack identified by `DIALOGUE_PACK_SHA1` contains the cinematic
passes. This value identifies the asset revision. The lobby matches it against
the proxy's `grounds:dialogue_pack` readiness pin. Missing or mismatched confirmation selects the particle fallback.
Losing confirmation during a packed preview ends that viewer's session.

For choices at hotbar height, merge [the font overlay](../cinematic-pack/assets/)
into the pack's `assets/` directory, update both pack hashes and set
`GROUNDS_CINEMATIC_HOTBAR_FONT=true` only for that revision. The font references
the vanilla ASCII texture and lowers the action bar text by 56 GUI pixels on
Java 26.4.1. Without the flag, confirmed pack or supported glyphs, choices stay
at the normal action bar height. Dialogue Core handles selection and confirmation.
The cinematic timeline owns the timeout and the next scene.

For [market acceptance](https://github.com/groundsgg/library-cinematic/issues/10),
check both endings, the guard animation, positional footsteps, fades and vignette
with the pack and particles without it. Pause a group, resume, then disconnect one
viewer. Verify camera, player controls and effects are restored on exit. Record the
map version and client observations after the in-game check.
