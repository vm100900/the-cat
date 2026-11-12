# Skyblock world preset: report

Status: DONE_WITH_CONCERNS (the Create World screen and an actual player join to a void world are not verified; that needs a client)

## Formats and APIs checked against the real 26.3 jars
These come from `~/.gradle/caches/fabric-loom/26.3/minecraft-merged.jar` (vanilla data and lang) and from the deobf jar read with javap.
- World preset: `data/<ns>/worldgen/world_preset/<id>.json` = `{"dimensions": {"minecraft:overworld"|"minecraft:the_nether"|"minecraft:the_end": {"type": <dimension_type>, "generator": {...}}}}`. The Nether and End blocks are copied verbatim from vanilla `normal.json`.
- Flat generator: `{"type":"minecraft:flat","settings":{"biome","features","lakes","layers":[{block,height}],"structure_overrides":[]}}`. Vanilla's `the_void` flat preset sets `features:true`, which places the void-biome stone start platform. We use `features:false` with `layers: []`.
- Create World list: tag `data/minecraft/tags/worldgen/world_preset/normal.json` (vanilla lists normal, flat, large_biomes, amplified, single_biome_surface; `extended` includes `#normal`). We append to it with `replace:false`.
- Screen name: `WorldCreationUiState$WorldTypeEntry` uses `Component.translatable(id.toLanguageKey("generator"))`, which gives the key `generator.thecat.skyblock`.
- Detection: `ServerLevel.getChunkSource().getGenerator() instanceof FlatLevelSource`, then `FlatLevelSource.settings().getLayers()` (a List<BlockState>) must contain no non-air block. This also matches vanilla's own one-air-layer "The Void" superflat preset.
- World spawn: `ServerLevel.setRespawnData(LevelData.RespawnData.of(dimension, pos, yaw, pitch))`. This is the same call `SetWorldSpawnCommand` makes. A player's own respawn target is `ServerPlayer.getRespawnConfig()`, which is null when there is no bed or anchor.
- Vanilla `PlayerSpawnFinder` picks respawn spots from the heightmap inside `respawn_radius`. In a void world that would put a respawning player on the cube roof. To fix this, a `ServerPlayerEvents.AFTER_RESPAWN` hook (Fabric) moves a player who died and has no personal respawn config to the world spawn cell, as long as that cell and the one above it are still air.

## Files
Created:
- src/main/resources/data/thecat/worldgen/world_preset/skyblock.json
- src/main/resources/data/minecraft/tags/worldgen/world_preset/normal.json
- src/main/resources/assets/thecat/lang/en_us.json (`generator.thecat.skyblock` = "Skyblock")
- src/test/java/com/thecat/logic/StarterLayoutVoidTest.java (3 tests)
- src/gametest/java/com/thecat/StarterGameTest.java (1 gametest, registered in src/gametest/resources/fabric.mod.json)

Changed:
- StarterLayout: adds `VOID_FLOOR_Y = 64`, `isVoidWorld(flat, nonAirLayers)` and `voidLayout(x, z, minY, maxY)` (clamped). It still has no Minecraft imports.
- StarterKitHandler:
  - adds `isVoidWorld(ServerLevel)`.
  - `build(level, player, layout, voidWorld)` is now public. It takes the mode as a parameter. In void mode it skips the dirt base and sets the world spawn to the player's interior cell. Void mode also skips the lava spiral search. The logging, try/catch, once-only flag, chest roll and dog cell are unchanged.
  - adds the AFTER_RESPAWN hook.
- SpecialCatEntity.rescueIfNeeded: when the cat falls out of the world and its owner is online, it is now placed on the owner's own position instead of 1 block +X. Over the void, +X could be open air and the cat would fall again every 5 s. All other rescue cases still use +1 X.
- DataFilesTest: 2 new tests that parse the preset, tag and lang JSON with Gson and check the expected keys.

## Build height
The cube floor is at y = 64, so the interior is y 65..67 and the world spawn / player cell is (spawnX, 65, spawnZ). 64 is the classic sea-level spawn height. A void flat world's own spawn height is useless: the headless run below gave world spawn (8, -64, 8), which is minY. So only the spawn x/z is used. The y is clamped into [minY+1, maxY-5] for unusual dimension heights.

## Void safety
- Dirt does not fall, and the cube and dog cell contain no gravity blocks. The chest's 2 gravel stays inside the chest.
- The dog cell sits against the +X wall and floats with the cube. If the dog chews his way out through the bottom he falls into the void. That is accepted.
- The cat is immune to void damage. While its owner is online it is rescued below minY-8 onto the owner's spot. With the owner offline it goes to the world spawn +1 (y 66, still inside the cube).

## Tests
`JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew test runGameTest --rerun-tasks`: BUILD SUCCESSFUL. 29/29 unit tests pass (24 old + 5 new) and 12/12 gametests pass (11 old + 1 new). The new gametest builds in void mode 40 blocks above the test area and checks:
- the cube walls and air interior
- 10 blocks of air below the whole footprint
- the dog cell is enclosed and against the +X wall
- the chest contents, with the bonus roll all-or-nothing
- the world spawn equals the interior cell
- the player is inside
- 1 cat and 1 dog are present

It then restores the respawn data and clears the blocks. (It uses `makeMockServerPlayerInLevel`, which is deprecated and gives a removal warning.)

Extra headless check: I added a temporary Loom run config (since removed; build.gradle is back to the original) that started a dedicated server in a throwaway dir with `level-type=thecat:skyblock`. The world was created without errors. `world_gen_settings.dat` shows the overworld as `minecraft:flat` with biome `minecraft:the_void`, `layers: []` and `structure_overrides: []`, and the Nether and End as `minecraft:noise`. The server reached "Done" and stopped cleanly. I deleted the throwaway dir afterwards.

## Not verified without a client
- That "Skyblock" shows up and can be picked on the Create World screen. The tag and lang key are checked, but the screen itself was not seen.
- A real player joining a void world: that the cube is built at y 64 and the world spawn moved. Only the build routine was exercised, in the gametest. No player joined the headless server.
- The respawn-into-cube hook after death, and the cat falling into the void next to a live owner.

## Fix round 1: respawn safety

The respawn fix now runs for every death respawn into the overworld of a void world, whether or not the player has a respawn config. Before, it only ran when there was no bed or anchor, so a broken or blocked bed, which falls back to the world spawn, could still leave the player in a bad spot. Respawns that are not deaths (`alive == true`, for example leaving the End) and respawns into other dimensions are not touched.

**When a landing is "unsafe"** (`StarterLayout.isUnsafeLanding`, pure): the landing counts as unsafe in either case below.
- No collidable block (non-empty collision shape) within `SAFE_DROP = 3` blocks under the player's feet, meaning they would fall into the void.
- The feet are on the starter cube's roof (`isOnRoof`: y = sy+5 over the 5x5 top). The cube is found from the world spawn with `StarterLayout.fromSpawnCell`.

An unsafe landing is moved into the cube interior cell, which is the world spawn, as long as that cell and the one above it are air. If the cell is blocked, the player is not moved and a warning is logged. Any other landing is left alone. That covers a bed on solid island ground and a respawn in the cube interior.

**Files changed:**
- StarterLayout: adds `SAFE_DROP`, `fromSpawnCell`, `isOnRoof` and `isUnsafeLanding`.
- StarterKitHandler: `onRespawn` now only checks for death, the overworld and a void world. The work is in a thin public `fixVoidRespawn(level, player)`.
- StarterLayoutVoidTest: 3 new tests covering a void landing, the roof case, and a bed on solid ground or in the interior.
- StarterGameTest: new gametest `voidRespawnFixMovesUnsafeLandingsIntoTheCube`. It builds in void mode high above the test area, then checks that a player on the roof is moved inside, a player in open air beside the cube is moved inside, and a player on a stone floor (a stand-in for a bed respawn) is not moved.

**Not covered by the gametest:** the actual Fabric `AFTER_RESPAWN` path (a real death plus vanilla's bed fallback). The test helper cannot kill and respawn a mock player through the player list, so the gametest calls `fixVoidRespawn` directly.

**Tests:** `JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew test runGameTest --rerun-tasks` gives BUILD SUCCESSFUL. 32/32 unit tests pass (29 + 3) and 13/13 gametests pass (12 + 1).
