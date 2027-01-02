# Changelog

## [2.30.0](https://github.com/groundsgg/minestom-lobby/compare/v2.29.0...v2.30.0) (2027-01-02)


### Features

* **cinematic:** animate private map NPCs and play recorded HUD speech ([#361](https://github.com/groundsgg/minestom-lobby/issues/361)) ([dec45a2](https://github.com/groundsgg/minestom-lobby/commit/dec45a2a96eccdd6989b5127659f4786c074561f))
* **cinematic:** play approved dialogue graphs and route completed exits ([#360](https://github.com/groundsgg/minestom-lobby/issues/360)) ([1894a09](https://github.com/groundsgg/minestom-lobby/commit/1894a091ce33b66d3b970361997fab375a293f8d))
* **cinematic:** play map scenes by ID with independent story branches ([#359](https://github.com/groundsgg/minestom-lobby/issues/359)) ([d5ecb32](https://github.com/groundsgg/minestom-lobby/commit/d5ecb32b77fd7e68c3af6f4787e95545c80ea035))
* **dialogue:** use the native dialogue HUD for cinematic lines and choices ([#358](https://github.com/groundsgg/minestom-lobby/issues/358)) ([b8e062f](https://github.com/groundsgg/minestom-lobby/commit/b8e062f0d593db35695f3ab838a30e991e34bda2)), refs [#357](https://github.com/groundsgg/minestom-lobby/issues/357)
* **lobby:** accept Minecraft 26.4 alongside 26.4.1 ([#347](https://github.com/groundsgg/minestom-lobby/issues/347)) ([ea1309a](https://github.com/groundsgg/minestom-lobby/commit/ea1309ae021ef4849314e0848f8be959f68f27d7))
* **lobby:** bind fixed Guide recordings to Dialogue SDK playback ([#331](https://github.com/groundsgg/minestom-lobby/issues/331)) ([315dd87](https://github.com/groundsgg/minestom-lobby/commit/315dd87e6be6d64c7a17d71a9950b612cafc42a9))
* **lobby:** connect the compass to scene destinations and match services ([#344](https://github.com/groundsgg/minestom-lobby/issues/344)) ([f6d9318](https://github.com/groundsgg/minestom-lobby/commit/f6d93186b29939717a84bd6779e83a6f437c516b))
* **lobby:** connect the walk-in wardrobe to the cinematic camera ([#364](https://github.com/groundsgg/minestom-lobby/issues/364)) ([473e207](https://github.com/groundsgg/minestom-lobby/commit/473e207a5bede89e567c78b142383c6dbf804a25))
* **lobby:** load dialog controls with vanilla hover feedback ([#349](https://github.com/groundsgg/minestom-lobby/issues/349)) ([bc4aabb](https://github.com/groundsgg/minestom-lobby/commit/bc4aabbb347ea9741be1f77715182fda65074dcd))
* **lobby:** play portable market cinematics for individual viewers and groups ([#356](https://github.com/groundsgg/minestom-lobby/issues/356)) ([dc580f2](https://github.com/groundsgg/minestom-lobby/commit/dc580f25035a19a5279fec92387dc500a8a6d288))
* **lobby:** preview a skippable first-spawn intro on the Rewi Stage map ([#355](https://github.com/groundsgg/minestom-lobby/issues/355)) ([14b7193](https://github.com/groundsgg/minestom-lobby/commit/14b7193b019272ee69ec98d5eaabbaad0bf6dfaa)), refs [#354](https://github.com/groundsgg/minestom-lobby/issues/354)
* **lobby:** preview the wardrobe on the verified Stage mainlobby ([#365](https://github.com/groundsgg/minestom-lobby/issues/365)) ([eb3a1eb](https://github.com/groundsgg/minestom-lobby/commit/eb3a1eba26cea83407a094415554f1ba396fcf59))
* **lobby:** update the lobby runtime and block queries for Minecraft 26.4.1 ([#345](https://github.com/groundsgg/minestom-lobby/issues/345)) ([89f95a9](https://github.com/groundsgg/minestom-lobby/commit/89f95a9fd75b29ef669a4c6ed672ec8ffd264f4f))
* **lobby:** use inline queue status in the game compass ([#350](https://github.com/groundsgg/minestom-lobby/issues/350)) ([89f1410](https://github.com/groundsgg/minestom-lobby/commit/89f1410677de78169dd25b57375948ecb143b110))
* open settings with the advancements key ([#334](https://github.com/groundsgg/minestom-lobby/issues/334)) ([f2d1654](https://github.com/groundsgg/minestom-lobby/commit/f2d1654d4b9749125aa927a068bff8c44b8da1ed))
* **settings:** enable redesigned settings menu ([406a6f8](https://github.com/groundsgg/minestom-lobby/commit/406a6f81d130e7264e11f67599c833820cc506b7))
* **settings:** enable redesigned settings UI on Stage ([#340](https://github.com/groundsgg/minestom-lobby/issues/340)) ([ca9cfe8](https://github.com/groundsgg/minestom-lobby/commit/ca9cfe8d84e7e4195f3d42e80b41065b20591aed))


### Bug Fixes

* avoid settings shortcut advancement flicker ([#335](https://github.com/groundsgg/minestom-lobby/issues/335)) ([e13e295](https://github.com/groundsgg/minestom-lobby/commit/e13e2958abe42664e1d8754474b4046e10582787))
* **cinematic:** admit secondary entries from the verified story catalogue ([#362](https://github.com/groundsgg/minestom-lobby/issues/362)) ([5bb0b05](https://github.com/groundsgg/minestom-lobby/commit/5bb0b05a724d28b4d1b6d474147347e45e3ee3ce))
* **lobby:** keep queue checks in the selected card ([#351](https://github.com/groundsgg/minestom-lobby/issues/351)) ([e82c625](https://github.com/groundsgg/minestom-lobby/commit/e82c625d8fd69e88e19db7b60ae75d211509dc97))
* **lobby:** load the scroll-aware compass GUI on Stage ([#348](https://github.com/groundsgg/minestom-lobby/issues/348)) ([0945745](https://github.com/groundsgg/minestom-lobby/commit/09457458849fc7810f356b69e31bb085761e6758))
* **lobby:** use centered queue controls ([#352](https://github.com/groundsgg/minestom-lobby/issues/352)) ([c2b41ea](https://github.com/groundsgg/minestom-lobby/commit/c2b41eac6f9e7545d4f293919b52834821e52cd8))
* **lobby:** use the corrected wardrobe fitting and input hints ([#366](https://github.com/groundsgg/minestom-lobby/issues/366)) ([5fd7908](https://github.com/groundsgg/minestom-lobby/commit/5fd7908cab08b7d9ffd840491d38bcb8f31c0bcb))
* **settings:** update selected options on Stage ([#341](https://github.com/groundsgg/minestom-lobby/issues/341)) ([418ad15](https://github.com/groundsgg/minestom-lobby/commit/418ad159cdbedbd85bc11547957708f3f150b339))
* **stage:** use the lobby runtime with untinted social artwork ([#343](https://github.com/groundsgg/minestom-lobby/issues/343)) ([1d2cd5d](https://github.com/groundsgg/minestom-lobby/commit/1d2cd5d72611f9eb0d6d9db34c4dd0b40c0314c5))
* update player settings initial text ([#338](https://github.com/groundsgg/minestom-lobby/issues/338)) ([b51d885](https://github.com/groundsgg/minestom-lobby/commit/b51d8853ef5ffd262067e07fede7d8effa9f2607))
* use immediate settings dialog opening ([#337](https://github.com/groundsgg/minestom-lobby/issues/337)) ([2cad438](https://github.com/groundsgg/minestom-lobby/commit/2cad4386bae2a9e25b82cc07fcbe676d94212144))


### Performance Improvements

* load settings from service snapshots ([#336](https://github.com/groundsgg/minestom-lobby/issues/336)) ([f81c81f](https://github.com/groundsgg/minestom-lobby/commit/f81c81fe4704ed9ebf5adb1b2f2a5c7113c3c891))

## [2.29.0](https://github.com/groundsgg/minestom-lobby/compare/v2.28.2...v2.29.0) (2026-11-30)

### Features

- **dialogue:** integrate authored stories and bundled content ([#311](https://github.com/groundsgg/minestom-lobby/issues/311)) ([78f72ce](https://github.com/groundsgg/minestom-lobby/commit/78f72ce02425173f76fb7c1a92684537b1b7357c))
- **dialogue:** integrate released SDK 2 and preserve Stage behavior ([#330](https://github.com/groundsgg/minestom-lobby/issues/330)) ([656f83a](https://github.com/groundsgg/minestom-lobby/commit/656f83a32993b7821526772cc9ca12691706f909))
- **lobby:** add an original neutral contributor world ([#328](https://github.com/groundsgg/minestom-lobby/issues/328)) ([5bd320a](https://github.com/groundsgg/minestom-lobby/commit/5bd320a159639c81623942a2e942f6a2516c2462))

### Bug Fixes

- localize lobby admission and command feedback ([#312](https://github.com/groundsgg/minestom-lobby/issues/312)) ([3819c0f](https://github.com/groundsgg/minestom-lobby/commit/3819c0f1bdba33461ec08915064ae62361d8b9d1))

## [2.28.2](https://github.com/groundsgg/minestom-lobby/compare/v2.28.1...v2.28.2) (2026-11-26)

### Bug Fixes

- **scene:** sample Spawn Guide animation every tick ([#305](https://github.com/groundsgg/minestom-lobby/issues/305)) ([b1c729e](https://github.com/groundsgg/minestom-lobby/commit/b1c729e221ba195d7c616280a10d0fa10ff93293))

## [2.28.1](https://github.com/groundsgg/minestom-lobby/compare/v2.28.0...v2.28.1) (2026-11-26)

### Bug Fixes

- **dialogue:** align Guide voice volume and restore typing ticks ([#303](https://github.com/groundsgg/minestom-lobby/issues/303)) ([3d5462c](https://github.com/groundsgg/minestom-lobby/commit/3d5462c453c9abcb8dbe2577506a5d9868575741))

## [2.28.0](https://github.com/groundsgg/minestom-lobby/compare/v2.27.2...v2.28.0) (2026-11-25)

### Features

- **dialogue:** add fluent Guide speech with punctuation pauses ([#301](https://github.com/groundsgg/minestom-lobby/issues/301)) ([61489ea](https://github.com/groundsgg/minestom-lobby/commit/61489eac66c1b447ff955b5fb522968309beca5a))

## [2.27.2](https://github.com/groundsgg/minestom-lobby/compare/v2.27.1...v2.27.2) (2026-11-24)

### Bug Fixes

- **guide:** match speech to the full typing duration ([#298](https://github.com/groundsgg/minestom-lobby/issues/298)) ([3154213](https://github.com/groundsgg/minestom-lobby/commit/31542139fdc63cb3ebdce11fb51a729ab0628c17))

## [2.27.1](https://github.com/groundsgg/minestom-lobby/compare/v2.27.0...v2.27.1) (2026-11-24)

### Bug Fixes

- keep guide speech phrases connected ([#296](https://github.com/groundsgg/minestom-lobby/issues/296)) ([088f308](https://github.com/groundsgg/minestom-lobby/commit/088f308e071ff185c5e506f759cc435771094320))

## [2.27.0](https://github.com/groundsgg/minestom-lobby/compare/v2.26.0...v2.27.0) (2026-11-23)

### Features

- add fluent guide speech and align dialogue orientation ([#294](https://github.com/groundsgg/minestom-lobby/issues/294)) ([c81a704](https://github.com/groundsgg/minestom-lobby/commit/c81a704947570957ab59257fb430cae0ebae6d6d))

## [2.26.0](https://github.com/groundsgg/minestom-lobby/compare/v2.25.0...v2.26.0) (2026-11-23)

### Features

- **lobby:** add spawn guide and live dialogue language ([#292](https://github.com/groundsgg/minestom-lobby/issues/292)) ([683ef58](https://github.com/groundsgg/minestom-lobby/commit/683ef58ba72ce743f7ade8b40873fd8beece1c1e))

## [2.25.0](https://github.com/groundsgg/minestom-lobby/compare/v2.24.0...v2.25.0) (2026-11-23)

### Features

- **dialogue:** enable Stage choice sounds ([#290](https://github.com/groundsgg/minestom-lobby/issues/290)) ([3791141](https://github.com/groundsgg/minestom-lobby/commit/3791141fc67d96ebfaf44ecc9d476b15f68406a6))

## [2.24.0](https://github.com/groundsgg/minestom-lobby/compare/v2.23.1...v2.24.0) (2026-11-23)

### Features

- **dialogue:** enable Stage typing sounds ([#288](https://github.com/groundsgg/minestom-lobby/issues/288)) ([c0e46ac](https://github.com/groundsgg/minestom-lobby/commit/c0e46ac55d93b5f00fee34868af387f1a2c2c2e6))

## [2.23.1](https://github.com/groundsgg/minestom-lobby/compare/v2.23.0...v2.23.1) (2026-11-23)

### Bug Fixes

- **dialogue:** update lobby to dialogue 1.4.1 ([#286](https://github.com/groundsgg/minestom-lobby/issues/286)) ([30c457e](https://github.com/groundsgg/minestom-lobby/commit/30c457e974fbd149edc4fc4a8f9f8fcc7feb8d67))

## [2.23.0](https://github.com/groundsgg/minestom-lobby/compare/v2.22.2...v2.23.0) (2026-11-22)

### Features

- **dialogue:** render input glyph in Stage hint ([#284](https://github.com/groundsgg/minestom-lobby/issues/284)) ([f514c74](https://github.com/groundsgg/minestom-lobby/commit/f514c7456a1264d28eb73749ffad7ba7397018b5))

## [2.22.2](https://github.com/groundsgg/minestom-lobby/compare/v2.22.1...v2.22.2) (2026-11-22)

### Bug Fixes

- **dialogue:** render two private backdrop faces ([#282](https://github.com/groundsgg/minestom-lobby/issues/282)) ([ac94471](https://github.com/groundsgg/minestom-lobby/commit/ac9447109ad85a8a853fbdc647f1f241c4e96580))

## [2.22.1](https://github.com/groundsgg/minestom-lobby/compare/v2.22.0...v2.22.1) (2026-11-22)

### Bug Fixes

- **dialogue:** use stronger Grounds vignette ([#280](https://github.com/groundsgg/minestom-lobby/issues/280)) ([5f0382f](https://github.com/groundsgg/minestom-lobby/commit/5f0382f55255a4f85d23b7f6e014b0bc27a03360))

## [2.22.0](https://github.com/groundsgg/minestom-lobby/compare/v2.21.1...v2.22.0) (2026-11-22)

### Features

- **dialogue:** use native vignette fade ([#278](https://github.com/groundsgg/minestom-lobby/issues/278)) ([206949d](https://github.com/groundsgg/minestom-lobby/commit/206949d23eb024f6c64fd538c887698329c8de59))

## [2.21.1](https://github.com/groundsgg/minestom-lobby/compare/v2.21.0...v2.21.1) (2026-11-21)

### Bug Fixes

- **stage:** show NPC backdrop immediately with dialogue ([66df064](https://github.com/groundsgg/minestom-lobby/commit/66df064f63bbae6a7bc0c93837c7ec9d4a09b74d))

## [2.21.0](https://github.com/groundsgg/minestom-lobby/compare/v2.20.0...v2.21.0) (2026-11-21)

### Features

- **stage:** fade NPC dialogue vignette and backdrop ([fded563](https://github.com/groundsgg/minestom-lobby/commit/fded5633326db335829daefe7691d72e1fff00e7))

## [2.20.0](https://github.com/groundsgg/minestom-lobby/compare/v2.19.3...v2.20.0) (2026-11-21)

### Features

- **dialogue:** enable the Stage vignette test ([#272](https://github.com/groundsgg/minestom-lobby/issues/272)) ([41900db](https://github.com/groundsgg/minestom-lobby/commit/41900db8a10fd6ffae96fe44f7c15b7273249655))

## [2.19.3](https://github.com/groundsgg/minestom-lobby/compare/v2.19.2...v2.19.3) (2026-11-20)

### Bug Fixes

- **dialogue:** adopt corrected bitmap font bundle ([#270](https://github.com/groundsgg/minestom-lobby/issues/270)) ([c040012](https://github.com/groundsgg/minestom-lobby/commit/c0400126bd007b69932f3a74f3f295216111362f))

## [2.19.2](https://github.com/groundsgg/minestom-lobby/compare/v2.19.1...v2.19.2) (2026-11-20)

### Bug Fixes

- **dialogue:** lower panels and hide the NPC nameplate ([#268](https://github.com/groundsgg/minestom-lobby/issues/268)) ([bfe5ad4](https://github.com/groundsgg/minestom-lobby/commit/bfe5ad4b86925cf3dad6fecec50d8724a3fb03d4))

## [2.19.1](https://github.com/groundsgg/minestom-lobby/compare/v2.19.0...v2.19.1) (2026-11-20)

### Bug Fixes

- **dialogue:** restore gradual text and raise Stage panels ([#266](https://github.com/groundsgg/minestom-lobby/issues/266)) ([813cada](https://github.com/groundsgg/minestom-lobby/commit/813cadab9260df5e49034aff4bcceb1ab440af44))

## [2.19.0](https://github.com/groundsgg/minestom-lobby/compare/v2.18.0...v2.19.0) (2026-11-20)

### Features

- **lobby:** render NPC dialogues with the Grounds pack theme ([#264](https://github.com/groundsgg/minestom-lobby/issues/264)) ([074fd7a](https://github.com/groundsgg/minestom-lobby/commit/074fd7ab3f2c52c220cce12f50fbe01bdd356518))

## [2.18.0](https://github.com/groundsgg/minestom-lobby/compare/v2.17.0...v2.18.0) (2026-11-20)

### Features

- **stage:** preview NPC dialogues in the lobby ([#263](https://github.com/groundsgg/minestom-lobby/issues/263)) ([80f9103](https://github.com/groundsgg/minestom-lobby/commit/80f910356ad1358e2624399a0c717aab2b3d4143))

### Bug Fixes

- preserve audible NPC gestures with released libraries ([633657a](https://github.com/groundsgg/minestom-lobby/commit/633657abc9be06673c908bc85cb68cb0729ca8d5))

## [2.17.0](https://github.com/groundsgg/minestom-lobby/compare/v2.16.0...v2.17.0) (2026-11-10)

### Features

- **lod:** enable entitled serving on stage lobby ([#256](https://github.com/groundsgg/minestom-lobby/issues/256)) ([a6e5718](https://github.com/groundsgg/minestom-lobby/commit/a6e5718deeeb04232d18a773d91ad7e5145ab395))

## [2.16.0](https://github.com/groundsgg/minestom-lobby/compare/v2.15.0...v2.16.0) (2026-11-10)

### Features

- **lobby:** gate lod delivery with network permissions ([b066204](https://github.com/groundsgg/minestom-lobby/commit/b0662042c7de9c0442fed0757602b2b3b5ba9403))

### Bug Fixes

- **light:** use corrected map lighting in the lobby ([#253](https://github.com/groundsgg/minestom-lobby/issues/253)) ([2910dcc](https://github.com/groundsgg/minestom-lobby/commit/2910dccfa9bc3ad7547c809fa070d71c3d39f3af))
- **lobby:** accept verified published map updates ([#254](https://github.com/groundsgg/minestom-lobby/issues/254)) ([a8fb33e](https://github.com/groundsgg/minestom-lobby/commit/a8fb33e32a9a100d54540ed65b5e3803033eca47))
- **lobby:** consume prelit maps and prepare NPC terrain before admission ([#234](https://github.com/groundsgg/minestom-lobby/issues/234)) ([a0eea16](https://github.com/groundsgg/minestom-lobby/commit/a0eea169eea6e43164abe80f6d50b9adf44d0dba))
- **npc:** initialize mounted collider poses for each viewer ([#232](https://github.com/groundsgg/minestom-lobby/issues/232)) ([aac1a30](https://github.com/groundsgg/minestom-lobby/commit/aac1a30e618d645c2f82beefb06ee69a184da99e))
- **npc:** synchronize personal scale interpolation across parts ([#230](https://github.com/groundsgg/minestom-lobby/issues/230)) ([4a517f8](https://github.com/groundsgg/minestom-lobby/commit/4a517f8ee397d703168c3299d52b802f309d1676))
- **stage:** make smith and sales props physically solid ([#247](https://github.com/groundsgg/minestom-lobby/issues/247)) ([38b0993](https://github.com/groundsgg/minestom-lobby/commit/38b0993bb8b989fddefcfbfa140fbb4f9d8c5a7d))

### Performance Improvements

- **npc:** avoid boxed pose conversion intermediates ([#245](https://github.com/groundsgg/minestom-lobby/issues/245)) ([d68f1e9](https://github.com/groundsgg/minestom-lobby/commit/d68f1e9de47baca31e8a45f3e052482b5315bbfe))
- **npc:** avoid per-viewer interval boxing ([#240](https://github.com/groundsgg/minestom-lobby/issues/240)) ([751edf6](https://github.com/groundsgg/minestom-lobby/commit/751edf6545951b4be360d59e7ea00145a78a539c))
- **npc:** prepare model parts and bound initial activation work ([#243](https://github.com/groundsgg/minestom-lobby/issues/243)) ([795ab00](https://github.com/groundsgg/minestom-lobby/commit/795ab002ad9d94e1a2df038332a2fbba4b9cf269))
- **npc:** reuse stable per-display viewer snapshot iterators ([#246](https://github.com/groundsgg/minestom-lobby/issues/246)) ([154f302](https://github.com/groundsgg/minestom-lobby/commit/154f30200ab2eab5b9889a22084598e9d47b095c))
- **npc:** serialize common metadata once for viewers ([#237](https://github.com/groundsgg/minestom-lobby/issues/237)) ([83e1fba](https://github.com/groundsgg/minestom-lobby/commit/83e1fbaad23142c24dc0dee6c728bc453851b672))
- **npc:** share serialized delivery within viewer distance cohorts ([#239](https://github.com/groundsgg/minestom-lobby/issues/239)) ([ac9b33a](https://github.com/groundsgg/minestom-lobby/commit/ac9b33a292d4dc2b238ef67169b1a7cebf4bce40))
- **npc:** skip rebuilding unchanged viewer maps ([#242](https://github.com/groundsgg/minestom-lobby/issues/242)) ([4b2b664](https://github.com/groundsgg/minestom-lobby/commit/4b2b6647912ba3d17d00aead5d0335c4ae7c45a7))

## [2.15.0](https://github.com/groundsgg/minestom-lobby/compare/v2.14.3...v2.15.0) (2026-11-01)

### Features

- **lobby:** render animated Scene NPCs and demonstrate native collision on Stage ([#225](https://github.com/groundsgg/minestom-lobby/issues/225)) ([d7b5488](https://github.com/groundsgg/minestom-lobby/commit/d7b5488faea46011e62e4ef18f3e5cfd06c21fd4))

### Bug Fixes

- **npc:** extend visibility with stable distance transitions ([#228](https://github.com/groundsgg/minestom-lobby/issues/228)) ([27337b9](https://github.com/groundsgg/minestom-lobby/commit/27337b9b5cea915c46f978e7d3fc43f83d194061))

### Performance Improvements

- **npc:** bound render work and eliminate redundant display packets ([#227](https://github.com/groundsgg/minestom-lobby/issues/227)) ([8beaea2](https://github.com/groundsgg/minestom-lobby/commit/8beaea2469ab6555df64605ab5644c1d12d2989e))

## [2.14.3](https://github.com/groundsgg/minestom-lobby/compare/v2.14.2...v2.14.3) (2026-10-31)

### Bug Fixes

- **deps:** include immediate localized scoreboard updates ([#223](https://github.com/groundsgg/minestom-lobby/issues/223)) ([10675a6](https://github.com/groundsgg/minestom-lobby/commit/10675a69ae7a2c40b9ba9058168ab42193fb0cc3))

## [2.14.2](https://github.com/groundsgg/minestom-lobby/compare/v2.14.1...v2.14.2) (2026-10-31)

### Bug Fixes

- **deps:** bundle functional alert settings 1.10.0 ([#221](https://github.com/groundsgg/minestom-lobby/issues/221)) ([49d543d](https://github.com/groundsgg/minestom-lobby/commit/49d543de64d457d942416c674d1901d75b984467))

## [2.14.1](https://github.com/groundsgg/minestom-lobby/compare/v2.14.0...v2.14.1) (2026-10-31)

### Bug Fixes

- **deps:** bundle recipient-scoped chat mentions 2.18.2 ([#219](https://github.com/groundsgg/minestom-lobby/issues/219)) ([4540c13](https://github.com/groundsgg/minestom-lobby/commit/4540c1368b0473986a75a7533dd527549c4368a8))

## [2.14.0](https://github.com/groundsgg/minestom-lobby/compare/v2.13.0...v2.14.0) (2026-10-30)

### Features

- **chat:** enable mention sounds and persistent settings ([#215](https://github.com/groundsgg/minestom-lobby/issues/215)) ([560103d](https://github.com/groundsgg/minestom-lobby/commit/560103d80b92de6c5ca9e8cf065880f08acd4c5f))
- enable saved scoreboard visibility in settings ([#217](https://github.com/groundsgg/minestom-lobby/issues/217)) ([772b1aa](https://github.com/groundsgg/minestom-lobby/commit/772b1aae2a0b51e2ca8484f15457b2bc5fe121b5))

### Bug Fixes

- **deps:** bundle signed conversation chat 2.18.0 ([#218](https://github.com/groundsgg/minestom-lobby/issues/218)) ([3d340fc](https://github.com/groundsgg/minestom-lobby/commit/3d340fc4a1270da93e317bb9a7ffb20633351b30))

## [2.13.0](https://github.com/groundsgg/minestom-lobby/compare/v2.12.3...v2.13.0) (2026-10-30)

### Features

- **sidebar:** use published compact lobby scoreboard ([#212](https://github.com/groundsgg/minestom-lobby/issues/212)) ([f9f7c53](https://github.com/groundsgg/minestom-lobby/commit/f9f7c53e6469ee6bd0b8dbcba7f94528d128e341))

### Bug Fixes

- **deps:** bundle signed player chat 2.16.0 ([#214](https://github.com/groundsgg/minestom-lobby/issues/214)) ([47e5a21](https://github.com/groundsgg/minestom-lobby/commit/47e5a21b8fd3cb56eb2111343f04820104ed36d7))

## [2.12.3](https://github.com/groundsgg/minestom-lobby/compare/v2.12.2...v2.12.3) (2026-10-30)

### Bug Fixes

- **deps:** update plugin-player to 1.7.1 ([#210](https://github.com/groundsgg/minestom-lobby/issues/210)) ([264a856](https://github.com/groundsgg/minestom-lobby/commit/264a856dffdb495af2883f9b446408142fcf9ab3))

## [2.12.2](https://github.com/groundsgg/minestom-lobby/compare/v2.12.1...v2.12.2) (2026-10-30)

### Performance Improvements

- build on Minestom 2026.10.25b-26.3-grounds ([#208](https://github.com/groundsgg/minestom-lobby/issues/208)) ([9b51826](https://github.com/groundsgg/minestom-lobby/commit/9b51826f7b63345cae00728a35610c9e8367554d))

## [2.12.1](https://github.com/groundsgg/minestom-lobby/compare/v2.12.0...v2.12.1) (2026-10-29)

### Bug Fixes

- consume shared native status and gray player names ([#206](https://github.com/groundsgg/minestom-lobby/issues/206)) ([b6f1c7e](https://github.com/groundsgg/minestom-lobby/commit/b6f1c7e95f411c193277aee37c6b8a604a7ab085))

## [2.12.0](https://github.com/groundsgg/minestom-lobby/compare/v2.11.0...v2.12.0) (2026-10-25)

### Features

- **deps:** Chat & Voice in /settings (plugin-player 1.7.0, plugin-voice 1.4.0) ([#204](https://github.com/groundsgg/minestom-lobby/issues/204)) ([dfc7317](https://github.com/groundsgg/minestom-lobby/commit/dfc7317cc327444681d321cd2bbba38a01d833d0))

## [2.11.0](https://github.com/groundsgg/minestom-lobby/compare/v2.10.1...v2.11.0) (2026-10-25)

### Features

- **deps:** update plugin-voice to 1.3.0 ([#202](https://github.com/groundsgg/minestom-lobby/issues/202)) ([1469bff](https://github.com/groundsgg/minestom-lobby/commit/1469bffc31e70827b57d6726840ca8e9ad7e3578))

## [2.10.1](https://github.com/groundsgg/minestom-lobby/compare/v2.10.0...v2.10.1) (2026-10-25)

### Bug Fixes

- **deps:** update plugin-player to 1.6.1 ([#200](https://github.com/groundsgg/minestom-lobby/issues/200)) ([3a2aec5](https://github.com/groundsgg/minestom-lobby/commit/3a2aec5402c7446a60aa85b8d20518bf8379da7a))

## [2.10.0](https://github.com/groundsgg/minestom-lobby/compare/v2.9.0...v2.10.0) (2026-10-25)

### Features

- **settings:** /settings from plugin-player ([#198](https://github.com/groundsgg/minestom-lobby/issues/198)) ([e3b9164](https://github.com/groundsgg/minestom-lobby/commit/e3b9164d8d38c0dca77eaa1becdb4381e0ae6be5))

## [2.9.0](https://github.com/groundsgg/minestom-lobby/compare/v2.8.2...v2.9.0) (2026-10-25)

### Features

- **deps:** update plugin-voice to 1.2.0 ([#196](https://github.com/groundsgg/minestom-lobby/issues/196)) ([a8fca6c](https://github.com/groundsgg/minestom-lobby/commit/a8fca6cfe7041e96fb73ec8157c594852b9d96dc))

## [2.8.2](https://github.com/groundsgg/minestom-lobby/compare/v2.8.1...v2.8.2) (2026-10-25)

### Bug Fixes

- **deps:** update plugin-lobby to 2.19.0 ([#194](https://github.com/groundsgg/minestom-lobby/issues/194)) ([729820d](https://github.com/groundsgg/minestom-lobby/commit/729820d597406778a3747c1df39bafa41947a912))

## [2.8.1](https://github.com/groundsgg/minestom-lobby/compare/v2.8.0...v2.8.1) (2026-10-25)

### Bug Fixes

- **deps:** update plugin-lobby to 2.18.0 ([#192](https://github.com/groundsgg/minestom-lobby/issues/192)) ([b1bfcd1](https://github.com/groundsgg/minestom-lobby/commit/b1bfcd1258ae571553000b8216cc9a1cabb6c285))

## [2.8.0](https://github.com/groundsgg/minestom-lobby/compare/v2.7.3...v2.8.0) (2026-10-25)

### Features

- **deps:** update plugin-voice to 1.1.0 ([#190](https://github.com/groundsgg/minestom-lobby/issues/190)) ([00023fb](https://github.com/groundsgg/minestom-lobby/commit/00023fbac9bbfe763bc8b698246aa18d1c0724a1))

## [2.7.3](https://github.com/groundsgg/minestom-lobby/compare/v2.7.2...v2.7.3) (2026-10-25)

### Bug Fixes

- **deps:** update plugin-voice to 1.0.2 ([#188](https://github.com/groundsgg/minestom-lobby/issues/188)) ([1b9b782](https://github.com/groundsgg/minestom-lobby/commit/1b9b7822a62edd1648ae3e28ae900330aa5e805e))

## [2.7.2](https://github.com/groundsgg/minestom-lobby/compare/v2.7.1...v2.7.2) (2026-10-24)

### Bug Fixes

- plugin-voice 1.0.1, voice secrets for clients that ask before spawning ([#186](https://github.com/groundsgg/minestom-lobby/issues/186)) ([c3416fd](https://github.com/groundsgg/minestom-lobby/commit/c3416fd9ce2f12275d919743180229ae81b86226))

## [2.7.1](https://github.com/groundsgg/minestom-lobby/compare/v2.7.0...v2.7.1) (2026-10-24)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.17.1 ([#184](https://github.com/groundsgg/minestom-lobby/issues/184)) ([6eb7256](https://github.com/groundsgg/minestom-lobby/commit/6eb7256fdcecc3a41aa006826186bfbff662fd76))

## [2.7.0](https://github.com/groundsgg/minestom-lobby/compare/v2.6.2...v2.7.0) (2026-10-24)

### Features

- select the voice chat provider when VOICE_HOST is set ([#180](https://github.com/groundsgg/minestom-lobby/issues/180)) ([5e12a61](https://github.com/groundsgg/minestom-lobby/commit/5e12a610e7417dfe81846f5f23d003324f347904))

## [2.6.2](https://github.com/groundsgg/minestom-lobby/compare/v2.6.1...v2.6.2) (2026-10-24)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.17.0 ([#181](https://github.com/groundsgg/minestom-lobby/issues/181)) ([2255d42](https://github.com/groundsgg/minestom-lobby/commit/2255d426203c4c25d28f07107f760bab3cd9eb7c))

## [2.6.1](https://github.com/groundsgg/minestom-lobby/compare/v2.6.0...v2.6.1) (2026-10-24)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.16.0 and plugin-permissions to 1.5.0 ([#178](https://github.com/groundsgg/minestom-lobby/issues/178)) ([7e53542](https://github.com/groundsgg/minestom-lobby/commit/7e535427d5fb6a4bec4a095bcb9b28dbd3455dd3))

## [2.6.0](https://github.com/groundsgg/minestom-lobby/compare/v2.5.3...v2.6.0) (2026-10-23)

### Features

- **lobby:** restart onto a newly pinned lobby map ([#176](https://github.com/groundsgg/minestom-lobby/issues/176)) ([c10ed44](https://github.com/groundsgg/minestom-lobby/commit/c10ed44da6363baf96c5469b37fa469d33538e9d))

## [2.5.3](https://github.com/groundsgg/minestom-lobby/compare/v2.5.2...v2.5.3) (2026-10-23)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.15.0 ([#174](https://github.com/groundsgg/minestom-lobby/issues/174)) ([019cb56](https://github.com/groundsgg/minestom-lobby/commit/019cb568de2759a2586012fe3277787b7519e7a0))

## [2.5.2](https://github.com/groundsgg/minestom-lobby/compare/v2.5.1...v2.5.2) (2026-10-23)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.14.0 ([#172](https://github.com/groundsgg/minestom-lobby/issues/172)) ([ef01466](https://github.com/groundsgg/minestom-lobby/commit/ef01466ce3632cee9a9e38a8c6c65b0ed35bda6a))

## [2.5.1](https://github.com/groundsgg/minestom-lobby/compare/v2.5.0...v2.5.1) (2026-10-19)

### Bug Fixes

- **players:** use the petrol MOD badge catalog ([#169](https://github.com/groundsgg/minestom-lobby/issues/169)) ([d143527](https://github.com/groundsgg/minestom-lobby/commit/d1435272ceb450a5cbd0e02aa1c991bee7e65116))

### Performance Improvements

- **world:** light the lobby spawn before the first player arrives ([#171](https://github.com/groundsgg/minestom-lobby/issues/171)) ([784a2cc](https://github.com/groundsgg/minestom-lobby/commit/784a2ccf8392dfe199e3e4600032638cb8766901))

## [2.5.0](https://github.com/groundsgg/minestom-lobby/compare/v2.4.1...v2.5.0) (2026-10-17)

### Features

- **catalog:** retain and register embedded permission manifests ([#166](https://github.com/groundsgg/minestom-lobby/issues/166)) ([1e7da90](https://github.com/groundsgg/minestom-lobby/commit/1e7da9007a573fd0c384bcf807d94a6acda6906a))

### Bug Fixes

- **players:** enable initial rank entries and the MOD badge ([#167](https://github.com/groundsgg/minestom-lobby/issues/167)) ([df8b478](https://github.com/groundsgg/minestom-lobby/commit/df8b478c7cf17c930cc0ba8cf6bc89a00c7f9fba))

## [2.4.1](https://github.com/groundsgg/minestom-lobby/compare/v2.4.0...v2.4.1) (2026-10-17)

### Bug Fixes

- **deps:** bump plugin-chat to 2.6.2 ([#164](https://github.com/groundsgg/minestom-lobby/issues/164)) ([e9136ed](https://github.com/groundsgg/minestom-lobby/commit/e9136ed7607110f206412a237f49e0fa4604bc16))
- keep lobby clock stable in custom map worlds ([#163](https://github.com/groundsgg/minestom-lobby/issues/163)) ([9c700e7](https://github.com/groundsgg/minestom-lobby/commit/9c700e7d967017a39311ee29fe7419f5a59c7833))
- **players:** match overhead rank badges to the tab list ([#162](https://github.com/groundsgg/minestom-lobby/issues/162)) ([fcfbed9](https://github.com/groundsgg/minestom-lobby/commit/fcfbed99e3ba3c2cfdb0136e5a8afcf8eb01aa82))

## [2.4.0](https://github.com/groundsgg/minestom-lobby/compare/v2.3.0...v2.4.0) (2026-10-17)

### Features

- **players:** consume native rank nameplates ([#161](https://github.com/groundsgg/minestom-lobby/issues/161)) ([4a9fa81](https://github.com/groundsgg/minestom-lobby/commit/4a9fa81f4e2f1e93f84c8563e41976b70817e4b5))

### Bug Fixes

- **chat:** align context and message-level colors ([#157](https://github.com/groundsgg/minestom-lobby/issues/157)) ([ed5cea8](https://github.com/groundsgg/minestom-lobby/commit/ed5cea807907aac69b3f38cb29182a92c6779fb1))
- **chat:** consume rank-coloured names without role tags ([#160](https://github.com/groundsgg/minestom-lobby/issues/160)) ([035cee5](https://github.com/groundsgg/minestom-lobby/commit/035cee5cfc07acb17806f72044c159a625b6c9bf))
- **deps:** bump plugin-permissions to 1.2.0 ([#159](https://github.com/groundsgg/minestom-lobby/issues/159)) ([294e19a](https://github.com/groundsgg/minestom-lobby/commit/294e19a95f2e60ec3c1d5fdf5386f3b056c453b7))

## [2.3.0](https://github.com/groundsgg/minestom-lobby/compare/v2.2.11...v2.3.0) (2026-10-17)

### Features

- **world:** open the lobby under its own world identity ([#155](https://github.com/groundsgg/minestom-lobby/issues/155)) ([0b3d007](https://github.com/groundsgg/minestom-lobby/commit/0b3d007e1a41ef352eb4c6e9b819f31482d1d2ca))

## [2.2.11](https://github.com/groundsgg/minestom-lobby/compare/v2.2.10...v2.2.11) (2026-10-17)

### Bug Fixes

- **build:** resolve dependencies through the runner mirror in Docker builds ([#154](https://github.com/groundsgg/minestom-lobby/issues/154)) ([5938fbb](https://github.com/groundsgg/minestom-lobby/commit/5938fbb22953a3136ba98bf56c3f276bf3b6dab9))
- **chat:** integrate published unified chat modules ([#146](https://github.com/groundsgg/minestom-lobby/issues/146)) ([7c42056](https://github.com/groundsgg/minestom-lobby/commit/7c42056ce07548321b22349ce424a5e682898a15))
- **deps:** bump plugin-chat-minestom to 2.5.0 ([#151](https://github.com/groundsgg/minestom-lobby/issues/151)) ([94527fe](https://github.com/groundsgg/minestom-lobby/commit/94527febe1b403b71cfc6a858adc584e2b3e282c))

## [2.2.10](https://github.com/groundsgg/minestom-lobby/compare/v2.2.9...v2.2.10) (2026-10-15)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.12.0 ([#149](https://github.com/groundsgg/minestom-lobby/issues/149)) ([4101c0a](https://github.com/groundsgg/minestom-lobby/commit/4101c0a7f178c373e8e56e9b80f2bd984e5c3b40))

## [2.2.9](https://github.com/groundsgg/minestom-lobby/compare/v2.2.8...v2.2.9) (2026-10-15)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.11.0 ([#147](https://github.com/groundsgg/minestom-lobby/issues/147)) ([6ea2bcc](https://github.com/groundsgg/minestom-lobby/commit/6ea2bccdf712e295be50dc40d372cab1765da00f))

## [2.2.8](https://github.com/groundsgg/minestom-lobby/compare/v2.2.7...v2.2.8) (2026-10-14)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.9.0 ([#144](https://github.com/groundsgg/minestom-lobby/issues/144)) ([511534a](https://github.com/groundsgg/minestom-lobby/commit/511534a53a51634f137bf47fd712132345915414))

## [2.2.7](https://github.com/groundsgg/minestom-lobby/compare/v2.2.6...v2.2.7) (2026-10-14)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.8.0 ([#142](https://github.com/groundsgg/minestom-lobby/issues/142)) ([3a2ccc6](https://github.com/groundsgg/minestom-lobby/commit/3a2ccc6e4ac6554f23688495a8e42a63096ed947))

## [2.2.6](https://github.com/groundsgg/minestom-lobby/compare/v2.2.5...v2.2.6) (2026-10-14)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.6.0 ([#139](https://github.com/groundsgg/minestom-lobby/issues/139)) ([cb01a0e](https://github.com/groundsgg/minestom-lobby/commit/cb01a0e0b466765bfa7bd1f08f26df03cc847a2a))

## [2.2.5](https://github.com/groundsgg/minestom-lobby/compare/v2.2.4...v2.2.5) (2026-10-14)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.5.0 ([#137](https://github.com/groundsgg/minestom-lobby/issues/137)) ([86e14ac](https://github.com/groundsgg/minestom-lobby/commit/86e14acb0ce48541dbb63e08e6147f089893067a))

## [2.2.4](https://github.com/groundsgg/minestom-lobby/compare/v2.2.3...v2.2.4) (2026-10-14)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.3.0 ([#135](https://github.com/groundsgg/minestom-lobby/issues/135)) ([0d4a3ba](https://github.com/groundsgg/minestom-lobby/commit/0d4a3ba3e0c936fa3b99a0e96a1fdeb9d4391f71))

## [2.2.3](https://github.com/groundsgg/minestom-lobby/compare/v2.2.2...v2.2.3) (2026-10-13)

### Bug Fixes

- keep airborne NPC contacts from slamming players down ([#133](https://github.com/groundsgg/minestom-lobby/issues/133)) ([35f6df0](https://github.com/groundsgg/minestom-lobby/commit/35f6df061a3de9ff06f226d0dbad0f1b2603b51f))

## [2.2.2](https://github.com/groundsgg/minestom-lobby/compare/v2.2.1...v2.2.2) (2026-10-13)

### Bug Fixes

- add gentle NPC bounce lift and stationary labels ([#131](https://github.com/groundsgg/minestom-lobby/issues/131)) ([f9deb27](https://github.com/groundsgg/minestom-lobby/commit/f9deb27b4ff184fa689cfd6cda9cb457764b16f4))

## [2.2.1](https://github.com/groundsgg/minestom-lobby/compare/v2.2.0...v2.2.1) (2026-10-13)

### Bug Fixes

- deliver NPC bounce within the same player tick ([#129](https://github.com/groundsgg/minestom-lobby/issues/129)) ([a8a558c](https://github.com/groundsgg/minestom-lobby/commit/a8a558cf33aa1b04115a41bf846fa93c0f5bebd0))

## [2.2.0](https://github.com/groundsgg/minestom-lobby/compare/v2.1.1...v2.2.0) (2026-10-13)

### Features

- read fractional NPC bounce distance ([#127](https://github.com/groundsgg/minestom-lobby/issues/127)) ([adb9e15](https://github.com/groundsgg/minestom-lobby/commit/adb9e15c53ce714a72aeed7c91786f8d2770bf6d))

## [2.1.1](https://github.com/groundsgg/minestom-lobby/compare/v2.1.0...v2.1.1) (2026-10-13)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.2.1 ([#125](https://github.com/groundsgg/minestom-lobby/issues/125)) ([175b3c7](https://github.com/groundsgg/minestom-lobby/commit/175b3c717a40bf6cc7429c7349ea643b6d0e4606))

## [2.1.0](https://github.com/groundsgg/minestom-lobby/compare/v2.0.4...v2.1.0) (2026-10-13)

### Features

- support optional NPC collision scenes ([#123](https://github.com/groundsgg/minestom-lobby/issues/123)) ([727412b](https://github.com/groundsgg/minestom-lobby/commit/727412bb9e5c203eaa5d69e74ca6c78b8c4bd84f))

## [2.0.4](https://github.com/groundsgg/minestom-lobby/compare/v2.0.3...v2.0.4) (2026-10-12)

### Bug Fixes

- align scene asset catalog with stable PackSet ([#121](https://github.com/groundsgg/minestom-lobby/issues/121)) ([feb6e46](https://github.com/groundsgg/minestom-lobby/commit/feb6e46916078cdf8818007e23065eec226364cc))

## [2.0.3](https://github.com/groundsgg/minestom-lobby/compare/v2.0.2...v2.0.3) (2026-10-12)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.2.0 ([#119](https://github.com/groundsgg/minestom-lobby/issues/119)) ([ffb8f28](https://github.com/groundsgg/minestom-lobby/commit/ffb8f283526bfc7e38893e90dc8ed45c98212660))

## [2.0.2](https://github.com/groundsgg/minestom-lobby/compare/v2.0.1...v2.0.2) (2026-10-12)

### Bug Fixes

- **deps:** bump plugin-lobby to 2.1.0 ([#117](https://github.com/groundsgg/minestom-lobby/issues/117)) ([edf9d96](https://github.com/groundsgg/minestom-lobby/commit/edf9d96e09d4e404ce8147b5620330813576d3d0))

## [2.0.1](https://github.com/groundsgg/minestom-lobby/compare/v2.0.0...v2.0.1) (2026-10-07)

### Bug Fixes

- load 26.3 worlds whose block palettes hold bare ids ([#115](https://github.com/groundsgg/minestom-lobby/issues/115)) ([9904caa](https://github.com/groundsgg/minestom-lobby/commit/9904caa7a59dec9d09289658bf1e2ac612f40d36))

## [2.0.0](https://github.com/groundsgg/minestom-lobby/compare/v1.23.0...v2.0.0) (2026-10-06)

### ⚠ BREAKING CHANGES

- the lobby accepts Minecraft 26.3 clients only.

### Features

- move the lobby to minecraft 26.3 ([#113](https://github.com/groundsgg/minestom-lobby/issues/113)) ([da5d5d1](https://github.com/groundsgg/minestom-lobby/commit/da5d5d14be404bd0e4105689eb5dfad3e7a7e5e4))

## [1.23.0](https://github.com/groundsgg/minestom-lobby/compare/v1.22.0...v1.23.0) (2026-09-21)

### Features

- publish analytics events from the lobby ([#111](https://github.com/groundsgg/minestom-lobby/issues/111)) ([a152244](https://github.com/groundsgg/minestom-lobby/commit/a152244ea94fcfaa98c275ac764ceafb4a78930e))

## [1.22.0](https://github.com/groundsgg/minestom-lobby/compare/v1.21.1...v1.22.0) (2026-09-14)

### Features

- enable notifications in minestom lobby ([#109](https://github.com/groundsgg/minestom-lobby/issues/109)) ([82983db](https://github.com/groundsgg/minestom-lobby/commit/82983db5326cf2b46fcc6e853e12b7bfbcbabb80))

## [1.21.1](https://github.com/groundsgg/minestom-lobby/compare/v1.21.0...v1.21.1) (2026-09-08)

### Bug Fixes

- **deps:** bump plugin-lobby to 1.14.2 ([#106](https://github.com/groundsgg/minestom-lobby/issues/106)) ([25f52a3](https://github.com/groundsgg/minestom-lobby/commit/25f52a3c90c9f8b23d64029a649ae1cfea49ef35))
- **deps:** bump plugin-lobby to 1.14.4 ([#108](https://github.com/groundsgg/minestom-lobby/issues/108)) ([fffde86](https://github.com/groundsgg/minestom-lobby/commit/fffde86582a4e261a9a1965dc2288ae0a4bfdeed))

## [1.21.0](https://github.com/groundsgg/minestom-lobby/compare/v1.20.3...v1.21.0) (2026-09-07)

### Features

- host the versioned lobby scene ([#102](https://github.com/groundsgg/minestom-lobby/issues/102)) ([b4300d5](https://github.com/groundsgg/minestom-lobby/commit/b4300d59e348acbc35071be7e423b5c12d9e6f13))

## [1.20.3](https://github.com/groundsgg/minestom-lobby/compare/v1.20.2...v1.20.3) (2026-09-07)

### Bug Fixes

- **deps:** bump plugin-lobby to 1.14.1 ([#103](https://github.com/groundsgg/minestom-lobby/issues/103)) ([cc62ac6](https://github.com/groundsgg/minestom-lobby/commit/cc62ac6c629400772ebc4ddd11073c5a8b889038))

## [1.20.2](https://github.com/groundsgg/minestom-lobby/compare/v1.20.1...v1.20.2) (2026-09-03)

### Bug Fixes

- **deps:** release the plugin-lobby 1.14.0 bump ([#100](https://github.com/groundsgg/minestom-lobby/issues/100)) ([0f324e4](https://github.com/groundsgg/minestom-lobby/commit/0f324e458829625b921dd4cf923c15e0e5ce75e0))

## [1.20.1](https://github.com/groundsgg/minestom-lobby/compare/v1.20.0...v1.20.1) (2026-09-02)

### Bug Fixes

- preserve authored map block appearance ([#97](https://github.com/groundsgg/minestom-lobby/issues/97)) ([c31501d](https://github.com/groundsgg/minestom-lobby/commit/c31501de1f5c42231b6ecdf623eec89e1c268f9b))

## [1.20.0](https://github.com/groundsgg/minestom-lobby/compare/v1.19.3...v1.20.0) (2026-08-23)

### Features

- the sidebar shows Coins ([#95](https://github.com/groundsgg/minestom-lobby/issues/95)) ([5278b5b](https://github.com/groundsgg/minestom-lobby/commit/5278b5b7392ffd001054d362dc0ac7ce75f63d38))

## [1.19.3](https://github.com/groundsgg/minestom-lobby/compare/v1.19.2...v1.19.3) (2026-08-23)

### Bug Fixes

- the sidebar shows the player's rank again ([#93](https://github.com/groundsgg/minestom-lobby/issues/93)) ([c1a34f8](https://github.com/groundsgg/minestom-lobby/commit/c1a34f85a2617ee88eef0a4f7f20116364bb1019))

## [1.19.2](https://github.com/groundsgg/minestom-lobby/compare/v1.19.1...v1.19.2) (2026-08-23)

### Bug Fixes

- **deps:** plugin-lobby-minestom 1.11.1 -&gt; 1.11.2 ([#90](https://github.com/groundsgg/minestom-lobby/issues/90)) ([e94d8ed](https://github.com/groundsgg/minestom-lobby/commit/e94d8ed74fd99ac8a56dddcdc5cf1e05f36f9b51))

## [1.19.1](https://github.com/groundsgg/minestom-lobby/compare/v1.19.0...v1.19.1) (2026-08-22)

### Bug Fixes

- use dimension-aware anvil loader ([#87](https://github.com/groundsgg/minestom-lobby/issues/87)) ([e6f824d](https://github.com/groundsgg/minestom-lobby/commit/e6f824d7bf8a5b0f8b324383640fd4924f450a2f))

## [1.19.0](https://github.com/groundsgg/minestom-lobby/compare/v1.18.1...v1.19.0) (2026-08-22)

### Features

- load and expose the versioned lobby spawn ([#85](https://github.com/groundsgg/minestom-lobby/issues/85)) ([c38dfc7](https://github.com/groundsgg/minestom-lobby/commit/c38dfc73b77a0e40886cec81752707e2864da46f))

## [1.18.1](https://github.com/groundsgg/minestom-lobby/compare/v1.18.0...v1.18.1) (2026-08-22)

### Bug Fixes

- **deps:** release the lobby menus a Bedrock player can use ([#83](https://github.com/groundsgg/minestom-lobby/issues/83)) ([0660553](https://github.com/groundsgg/minestom-lobby/commit/0660553fba4e800f3099f2aeaf6d6b315adfe2e5))

## [1.18.0](https://github.com/groundsgg/minestom-lobby/compare/v1.17.0...v1.18.0) (2026-08-21)

### Features

- the sidebar shows the player's rank ([#80](https://github.com/groundsgg/minestom-lobby/issues/80)) ([a4d965c](https://github.com/groundsgg/minestom-lobby/commit/a4d965c61a992c70e1302e5b0ea751b1d26469ac))

## [1.17.0](https://github.com/groundsgg/minestom-lobby/compare/v1.16.0...v1.17.0) (2026-08-13)

### Features

- double jump in the lobby ([#78](https://github.com/groundsgg/minestom-lobby/issues/78)) ([c6129bf](https://github.com/groundsgg/minestom-lobby/commit/c6129bf72af0731bce56b63bf148294d3a66b8f6))

## [1.16.0](https://github.com/groundsgg/minestom-lobby/compare/v1.15.0...v1.16.0) (2026-08-11)

### Features

- **chat:** enable player reporting in lobby ([#76](https://github.com/groundsgg/minestom-lobby/issues/76)) ([a8f3ac6](https://github.com/groundsgg/minestom-lobby/commit/a8f3ac613cdeb413d4aa992a5389e1ba612c3d8f))

## [1.15.0](https://github.com/groundsgg/minestom-lobby/compare/v1.14.1...v1.15.0) (2026-08-10)

### Features

- **lobby:** plugin-lobby 1.7.0 — the duel menu ([#74](https://github.com/groundsgg/minestom-lobby/issues/74)) ([8758899](https://github.com/groundsgg/minestom-lobby/commit/8758899a287ce3374626c66a3115ee2b0324ab3c))

## [1.14.1](https://github.com/groundsgg/minestom-lobby/compare/v1.14.0...v1.14.1) (2026-08-03)

### Bug Fixes

- actually use the map service path ([#71](https://github.com/groundsgg/minestom-lobby/issues/71)) ([e14e6fd](https://github.com/groundsgg/minestom-lobby/commit/e14e6fd9a9e66082cce470ec11e3bc7ae396c376))

## [1.14.0](https://github.com/groundsgg/minestom-lobby/compare/v1.13.0...v1.14.0) (2026-08-03)

### Features

- load the lobby world from the map service ([#69](https://github.com/groundsgg/minestom-lobby/issues/69)) ([3bf6acf](https://github.com/groundsgg/minestom-lobby/commit/3bf6acfb1eec5aa5d7a84eb7584b77f4abdc4afc))

## [1.13.0](https://github.com/groundsgg/minestom-lobby/compare/v1.12.0...v1.13.0) (2026-08-03)

### Features

- **deps:** runtime 0.6.0 — the server can publish its own metrics ([#67](https://github.com/groundsgg/minestom-lobby/issues/67)) ([aaab297](https://github.com/groundsgg/minestom-lobby/commit/aaab29764e8ef61b047d0fa2ae3a6ba61d612628))

## [1.12.0](https://github.com/groundsgg/minestom-lobby/compare/v1.11.0...v1.12.0) (2026-08-02)

### Features

- a compass with every registered game mode ([#65](https://github.com/groundsgg/minestom-lobby/issues/65)) ([4077483](https://github.com/groundsgg/minestom-lobby/commit/4077483936ea1b3b6e092e25566ad1f275e575ac))

## [1.11.0](https://github.com/groundsgg/minestom-lobby/compare/v1.10.0...v1.11.0) (2026-08-02)

### Features

- the sidebar shows name, region and playtime ([#63](https://github.com/groundsgg/minestom-lobby/issues/63)) ([306f553](https://github.com/groundsgg/minestom-lobby/commit/306f55351bf739b2210ade48951af3b52702f014))

## [1.10.0](https://github.com/groundsgg/minestom-lobby/compare/v1.9.1...v1.10.0) (2026-08-02)

### Features

- playtime shows whole minutes ([#61](https://github.com/groundsgg/minestom-lobby/issues/61)) ([fc92579](https://github.com/groundsgg/minestom-lobby/commit/fc92579379d57b4da813408d1dc1d9311f521191))

## [1.9.1](https://github.com/groundsgg/minestom-lobby/compare/v1.9.0...v1.9.1) (2026-08-02)

### Bug Fixes

- the lobby starts again ([#59](https://github.com/groundsgg/minestom-lobby/issues/59)) ([c2bff39](https://github.com/groundsgg/minestom-lobby/commit/c2bff391ac1c6e706ba4770af0308cf6f0ae3628))

## [1.9.0](https://github.com/groundsgg/minestom-lobby/compare/v1.8.0...v1.9.0) (2026-08-02)

### Features

- translated menus and a lobby sidebar ([#57](https://github.com/groundsgg/minestom-lobby/issues/57)) ([f15aa48](https://github.com/groundsgg/minestom-lobby/commit/f15aa48b828c792fc2fcf620a043998c3805a358))

## [1.8.0](https://github.com/groundsgg/minestom-lobby/compare/v1.7.0...v1.8.0) (2026-08-02)

### Features

- the lobby list shows player counts ([#55](https://github.com/groundsgg/minestom-lobby/issues/55)) ([169be72](https://github.com/groundsgg/minestom-lobby/commit/169be728786aa43391041c73ebce27ac12237c2f))

## [1.7.0](https://github.com/groundsgg/minestom-lobby/compare/v1.6.2...v1.7.0) (2026-08-02)

### Features

- the navigator offers regions, not datacentres ([#53](https://github.com/groundsgg/minestom-lobby/issues/53)) ([f59678b](https://github.com/groundsgg/minestom-lobby/commit/f59678b2b7956ee0b421e85672fb569262e1267e))

## [1.6.2](https://github.com/groundsgg/minestom-lobby/compare/v1.6.1...v1.6.2) (2026-08-02)

### Bug Fixes

- actually select the chat module, do not just ship it ([#51](https://github.com/groundsgg/minestom-lobby/issues/51)) ([4302b36](https://github.com/groundsgg/minestom-lobby/commit/4302b3644e462717e9f6ca1475dd7bd39d6e8d01))

## [1.6.1](https://github.com/groundsgg/minestom-lobby/compare/v1.6.0...v1.6.1) (2026-08-02)

### Bug Fixes

- the navigator's clock actually appears ([#49](https://github.com/groundsgg/minestom-lobby/issues/49)) ([40621aa](https://github.com/groundsgg/minestom-lobby/commit/40621aac10072e15594c1aeb8c38253ff41e3585))

## [1.6.0](https://github.com/groundsgg/minestom-lobby/compare/v1.5.0...v1.6.0) (2026-08-02)

### Features

- zones and regions the navigator offers are now live ([#47](https://github.com/groundsgg/minestom-lobby/issues/47)) ([38ad56f](https://github.com/groundsgg/minestom-lobby/commit/38ad56f8d62fc3a9326bb49a72ffc300db9b027f))

## [1.5.0](https://github.com/groundsgg/minestom-lobby/compare/v1.4.0...v1.5.0) (2026-08-02)

### Features

- load the lobby navigator ([#45](https://github.com/groundsgg/minestom-lobby/issues/45)) ([160bab0](https://github.com/groundsgg/minestom-lobby/commit/160bab0228c4dad86153bbc518ccb95335a43cd1))

## [1.4.0](https://github.com/groundsgg/minestom-lobby/compare/v1.3.0...v1.4.0) (2026-07-29)

### Features

- **permissions:** consume live snapshot invalidations ([#43](https://github.com/groundsgg/minestom-lobby/issues/43)) ([3d71763](https://github.com/groundsgg/minestom-lobby/commit/3d71763a5642c5a72c847eee316d96fccd505ae3))

## [1.3.0](https://github.com/groundsgg/minestom-lobby/compare/v1.2.1...v1.3.0) (2026-07-27)

### Features

- **permissions:** use REST runtime client ([#41](https://github.com/groundsgg/minestom-lobby/issues/41)) ([0b67565](https://github.com/groundsgg/minestom-lobby/commit/0b67565f3a32f09195d516c9197f0aa03d133d0f))

## [1.2.1](https://github.com/groundsgg/minestom-lobby/compare/v1.2.0...v1.2.1) (2026-07-25)

### Bug Fixes

- **deps:** update permissions runtime to 0.6.0 ([#39](https://github.com/groundsgg/minestom-lobby/issues/39)) ([6ff31c8](https://github.com/groundsgg/minestom-lobby/commit/6ff31c8d2ea8aa20868f97cb6631385eb466cae7))

## [1.2.0](https://github.com/groundsgg/minestom-lobby/compare/v1.1.2...v1.2.0) (2026-07-24)

### Features

- load the chat module in the lobby ([#37](https://github.com/groundsgg/minestom-lobby/issues/37)) ([f050633](https://github.com/groundsgg/minestom-lobby/commit/f0506332904ff7efcea8698fc1a422046dbd37f4))

## [1.1.2](https://github.com/groundsgg/minestom-lobby/compare/v1.1.1...v1.1.2) (2026-07-14)

### Bug Fixes

- load the lobby map with Minestom's own AnvilLoader ([#33](https://github.com/groundsgg/minestom-lobby/issues/33)) ([5a055a0](https://github.com/groundsgg/minestom-lobby/commit/5a055a077ecb0fa199d6dd6958609dad64cbbc5c))

## [1.1.1](https://github.com/groundsgg/minestom-lobby/compare/v1.1.0...v1.1.1) (2026-07-14)

### Bug Fixes

- resolve vanilla-maps from the repo that actually publishes it ([#31](https://github.com/groundsgg/minestom-lobby/issues/31)) ([0bb6d60](https://github.com/groundsgg/minestom-lobby/commit/0bb6d60edd81cf96fc7da21ea4044f06f26a9da9))

## [1.1.0](https://github.com/groundsgg/minestom-lobby/compare/v1.0.2...v1.1.0) (2026-07-14)

### Features

- load the authored lobby map instead of flat grass ([#29](https://github.com/groundsgg/minestom-lobby/issues/29)) ([c4d9cfb](https://github.com/groundsgg/minestom-lobby/commit/c4d9cfbe44fa727d2c06e2f70b3167e92dbe25de))

## [1.0.2](https://github.com/groundsgg/minestom-lobby/compare/v1.0.1...v1.0.2) (2026-07-14)

### Bug Fixes

- bump plugin-permissions-minestom to 0.5.0 ([#27](https://github.com/groundsgg/minestom-lobby/issues/27)) ([c2402ee](https://github.com/groundsgg/minestom-lobby/commit/c2402ee029421bc41000c6341a793acf88ec97c3))

## [1.0.1](https://github.com/groundsgg/minestom-lobby/compare/v1.0.0...v1.0.1) (2026-07-13)

### Bug Fixes

- **runtime:** bump runtime-core to 0.4.0 so permission manifests register ([#25](https://github.com/groundsgg/minestom-lobby/issues/25)) ([b833419](https://github.com/groundsgg/minestom-lobby/commit/b83341925de6269ab35534cb81aea70ab438f1a5))

## [1.0.0](https://github.com/groundsgg/minestom-lobby/compare/v0.4.1...v1.0.0) (2026-07-12)

### ⚠ BREAKING CHANGES

- update the lobby to Minecraft 26.2 ([#23](https://github.com/groundsgg/minestom-lobby/issues/23))

### Features

- update the lobby to Minecraft 26.2 ([#23](https://github.com/groundsgg/minestom-lobby/issues/23)) ([25d054a](https://github.com/groundsgg/minestom-lobby/commit/25d054a8b891469263e688d6cd5807f10df8ce00))

## [0.4.1](https://github.com/groundsgg/minestom-lobby/compare/v0.4.0...v0.4.1) (2026-07-09)

### Bug Fixes

- **deps:** update plugin permissions to 0.3.0 ([#22](https://github.com/groundsgg/minestom-lobby/issues/22)) ([91c6439](https://github.com/groundsgg/minestom-lobby/commit/91c64390c6822b51b3b08fada0850279eadd0112))
- **lobby:** merge runtime provider descriptors ([7f889cb](https://github.com/groundsgg/minestom-lobby/commit/7f889cbcfeab7cf64729ba202b819c07c8cc89b3))

## [0.4.0](https://github.com/groundsgg/minestom-lobby/compare/v0.3.0...v0.4.0) (2026-07-05)

### Features

- enable permissions runtime in lobby ([327f729](https://github.com/groundsgg/minestom-lobby/commit/327f7292193fcbb7d9827bb684d639de02e9cb70))

### Bug Fixes

- resolve permissions package in ci ([be9e7db](https://github.com/groundsgg/minestom-lobby/commit/be9e7db0f46ae216b02b37a2b40c9648272a46fe))

## [0.3.0](https://github.com/groundsgg/minestom-lobby/compare/v0.2.0...v0.3.0) (2026-07-02)

### Features

- use runtime bootstrap ([#18](https://github.com/groundsgg/minestom-lobby/issues/18)) ([ba09052](https://github.com/groundsgg/minestom-lobby/commit/ba09052060cc267be0a835d5b0ed80a1ee1ba8ec))

## [0.2.0](https://github.com/groundsgg/minestom-lobby/compare/v0.1.1...v0.2.0) (2026-07-01)

### Features

- **agones:** register the lobby as an Agones GameServer ([#16](https://github.com/groundsgg/minestom-lobby/issues/16)) ([352b23c](https://github.com/groundsgg/minestom-lobby/commit/352b23c334c360d5a44d538101f39456807fd551))

### Bug Fixes

- **docker:** use shadow JAR for fat JAR with dependencies ([#12](https://github.com/groundsgg/minestom-lobby/issues/12)) ([80755b6](https://github.com/groundsgg/minestom-lobby/commit/80755b6ff65ece0f713ddaa0aa65d48c607bc179))
- update lobby to MC 26.1.2 and bind the standard 25565 port ([#17](https://github.com/groundsgg/minestom-lobby/issues/17)) ([1f90800](https://github.com/groundsgg/minestom-lobby/commit/1f9080014fe771c2a29a78a5642b8460771474f9))

## [0.1.1](https://github.com/groundsgg/minestom-lobby/compare/v0.1.0...v0.1.1) (2026-03-08)

### Bug Fixes

- add publish workflow for GitHub Packages ([#9](https://github.com/groundsgg/minestom-lobby/issues/9)) ([3cae0b6](https://github.com/groundsgg/minestom-lobby/commit/3cae0b689120b8e50a464f563483d33613498ef4))

## [0.1.0](https://github.com/groundsgg/minestom-lobby/compare/v0.0.1...v0.1.0) (2026-01-18)

### Features

- initial commit ([4d2e73e](https://github.com/groundsgg/minestom-lobby/commit/4d2e73efefc240dcebc2b388c57a8a21c3c0d666))
- integrate velocity ([#1](https://github.com/groundsgg/minestom-lobby/issues/1)) ([7fca078](https://github.com/groundsgg/minestom-lobby/commit/7fca0780a9ad38d8cf959f2dcdbd112704754424))
