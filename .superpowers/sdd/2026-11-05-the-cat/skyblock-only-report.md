# Skyblock-only report

Status: DONE_WITH_CONCERNS. The code, tests, docs and release are done. Both versions are green with 0 flakes after the final changes. Not verified: a real client and creating a real world with the preset (see the end).

## The gate
- **Where it lives.** `src/main/java/com/thecat/event/SkyblockWorld.java` has `isSkyblock(ServerLevel)` and `isSkyblock(MinecraftServer)` (which checks that server's overworld).
  - It returns true only for the overworld level, when the overworld's chunk generator is a `FlatLevelSource` with no non-air layer.
  - `detect(level)` is the real, unforced detection.
  - `isSkyblockGenerator(boolean overworld, ChunkGenerator)` lets the detection be fed preset generators.
  - The pure rule is `src/main/java/com/thecat/logic/SkyblockRules.java`: `isSkyblock(overworld, flatGenerator, nonAirLayers)`, plus a plain-id form for JSON. That file also holds the message key and text.
  - This reuses the old `StarterKitHandler.isVoidWorld` and `StarterLayout.isVoidWorld` logic, which were removed. The gate adds the overworld-only rule.
- **Preset check.** `data/thecat/worldgen/world_preset/skyblock.json` has an overworld of `minecraft:flat` with `layers: []`, biome the_void and features false. The Nether and End are noise. Detection is true for it, checked by a unit test on the JSON and by a gametest on the preset loaded from the running game's registry. It is false for normal, large biomes, amplified, single biome, the classic superflat, flat_all_dimensions (the gametest world) and every other dimension. Vanilla's all-air "The Void" superflat also counts as Skyblock; this is documented in the spec and asserted in a test.
- **Test hook.** `SkyblockWorld.forceForTest(Boolean)`. The default is null, meaning the real detection.
  - The gametest-only environment type `thecat:forced_skyblock` (`src/gametest/java/com/thecat/ForcedSkyblockEnvironment.java`, registered in `GameTestSetup`) forces the gate for its batch. Its teardown puts the previous value back.
  - The environments are in `src/gametest/resources/data/thecat/test_environment/forced_skyblock.json` and `forced_skyblock_solo.json`.
  - The vanilla runner batches tests by environment and runs batches one after another, so a forced batch never overlaps a test that expects the real gate.
  - A message listener hook, `setMessageListenerForTest`, captures the chat line.

### Call sites (every one calls the gate)
- **`StarterKitHandler.onJoin(ServerPlayer)`**, the join handler, now public. When the world is not Skyblock, `SkyblockWorld.tellNotSkyblock` sends one system message and the handler returns false. Otherwise it applies the pending death, then runs `joinIsland`.
  - The message is `Component.translatableWithFallback("message.thecat.not_skyblock", "The Cat only works in Skyblock worlds. Create a new world with the Skyblock world type to play.")`. The key is in en_us.json.
  - It is sent once per JOIN event, with no tick-based repeat, and never in Skyblock.
- **`StarterKitHandler.joinIsland`**: kit, STARTED flag, personal respawn point.
- **`StarterKitHandler.startIsland`** (both overloads): slot allocation, build, world spawn for slot 0, ledger. It returns null outside Skyblock.
- **`StarterKitHandler.onRespawn(player, alive)`**: the respawn-safety hook, now public.
- **`BloodlineHandler.registerIsland`**: ledger registration. It now always writes void=1, and the `voidWorld` parameter was removed.
- **`BloodlineHandler.active(server, owner)`**: the single gameplay read of a ledger. It returns null outside Skyblock, and also for ledgers with void=0, which only the removed surface path could write. These all read through it:
  - `onSpecialCatDied`, `onBloodlineCatDied`, `checkExtinction` and `resetIsland`
  - `runReset`, the one place that kills, deletes and rebuilds
  - `tracksDeaths` and `isStaleIslandDog`
  - `onJoin(player, kill)` (the offline-owner pending death)
  - the SERVER_STARTED resume, which is also gated directly
  - `IslandRegistry.standingCell`'s ledger fallback and `adoptLegacyIslands`
- **`BloodlineHandler.tickPendingResets`**: when the world is not Skyblock, it drops the retry queue.
- **`IslandRegistry.standingCell`**: returns null outside Skyblock. This disables the respawn fix and the cat's and dog's rescue to the island. `IslandRegistry.adoptLegacyIslands` is gated too.
- **`SpecialCatEntity.rescueAnchor`**: returns null outside Skyblock (the test override is still checked first). `rescueLanding` then returns null, and `rescue` only starts its cooldown, with no teleport and no emerge. **My choice:** a void or stuck rescue does nothing in other worlds. The consequence is that a command-summoned special cat that falls into the void there keeps falling, because it is void-immune.
- **`SpecialCatEntity.spawnBloodline`**: no bloodline cats outside Skyblock; the special cat simply dies.
- **`SleepPrizeHandler.onWake(ServerPlayer, bed, fullSleep)`**: the new public event entry. `STOP_SLEEPING` calls it, and it returns EMPTY outside Skyblock.

### Deliberately left ungated
- **Internal build routines:** `buildWorld`, `build`, `growTree`, `fillChest`, `guideBook` and `loadIslandChunks`. They are only reached through gated entry points or from tests, which need to build islands in the non-Skyblock test world.
- **`SleepPrizeHandler.handleWake`**: the internal rule, reached through `onWake`; the existing prize gametests call it directly. `createPrize` and the pool are also ungated.
- **`StarterKitHandler.fixRespawn(level, player)`**: internal, and its island lookup is gated anyway.
- **Storage and helpers:** `BloodlineHandler.get`, `put` and `forget`, `IslandRegistry.book`, `save`, `entry`, `putForTest` and `forget`, and `markStarted`. `defaultKiller` and `killForBloodline` are only reached from the gated reset or join.
- **Registrations and entity behaviour:** all registrations (entities, block, particle, attachments), so the mod loads everywhere. Entity behaviour (damage filter, hunger, hostility, chewing, sleep, leash) stays as it is.
- **The dog's own rescue**, to his nearest own special cat or the level's spawn column. Only its island fallback is gated, through `standingCell`.

### Other behaviour change
- **World spawn during a reset rebuild.** `runReset` now moves the world spawn only when the owner's slot is 0. Before, it also moved it for an island with no slot when the ledger had void=1. Only tests have islands without a slot; old saves get their slot at server start.
- **Gametest server joins.** The gametest server's JOIN event now does nothing at all while `joinKitEnabled` is false. Before, `BloodlineHandler.onJoin` still ran there.

## Removed normal-world code
- **`StarterKitHandler`:**
  - removed: `findSite`, `surfaceY`, `replaceable`, `LAVA_SEARCH_RADIUS` (16), `isVoidWorld(ServerLevel)`, and the terrain-friendly fill and break-on-solid in `buildIsland`
  - the `voidWorld` parameter is gone from `build`, `buildWorld`, `startIsland` and `fixRespawn`; `fixVoidRespawn` is gone too, use `fixRespawn(level, player)`
  - `build(level, player, layout, setWorldSpawn)`; `buildWorld(level, layout, owner, resets, yaw, setWorldSpawn)`
  - `buildIsland` now fills `grassCells()` and `dirtBodyCells(depth)`
- **`StarterLayout`:** removed `firstLavaFreeOffset` (the prefix-sum lava search), `spiralOffsets` and `isVoidWorld`, which moved to `SkyblockRules`. The class doc now says void only.
- **`IslandSlots`:** removed `MAX_SITE_SHIFT` (8) and `clampShift`. `pitchSeparatesBoxes` is now `ISLAND_SPACING > ISLAND_WIDTH - 1`.
- **`IslandRespawn.moveToOwnIsland`:** the `voidWorld` parameter is gone (4 arguments).
- **`BloodlineHandler.registerIsland`:** the `voidWorld` parameter is gone. The ledger keeps its `void` field so the save format is unchanged.
- **Client gametest:** `ScreenshotClientGameTest` was updated to the new `startIsland` signature. It compiles; it was not run.

## Tests removed or changed
Unit tests (156 to 159):
- **Removed** `StarterLayoutGeometryTest.lavaSiteSearchChecksWholeIslandFootprint`: it only tested the removed lava search.
- **Removed** `StarterLayoutVoidTest.voidOnlyForFlatGeneratorWithNoSolidLayers`: the rule moved and is covered by the new `SkyblockRulesTest`.
- **`IslandSlotsTest`:**
  - `constants`: dropped the moved-islands gap line (MAX_SITE_SHIFT)
  - `minimumDistanceIsThePitchAndBoxesNeverOverlap`: dropped the site-shift assertions
  - `overlapAndClamp` renamed to `overlap`: dropped the `clampShift` assertions
  - `respawnDecision`: the new 4-argument signature
- **`IslandSlotBookTest.overlapIsRejected`:** the `setOrigin` call with MAX_SITE_SHIFT became a check that the void layout's fixed height is stored.
- **New `SkyblockRulesTest` (5 tests):**
  - the decision matrix (overworld, flat, solid layers; noise; other dimensions)
  - air-only layers count
  - the mod's own preset JSON (overworld true; Nether, End and a misplaced generator false)
  - normal noise and classic superflat JSON false, all-air "The Void" true
  - the lang file text equals the plain constant

Gametests (65 to 72):
- **Removed** `StarterGameTest.surfaceBuildGrowsRealSpruce`: surface mode only. The spruce is still checked in the void build test.
- **Moved to `thecat:forced_skyblock`** because they use Skyblock-only features (11 tests):
  - `BloodlineGameTest`: `specialCatDeathLeavesTwo...`, `lastBloodlineDeathResets...`, `extinctionCalls...`
  - `BloodlineRecoveryGameTest`: `resetRetries...`, `discardCountsAsDeath...`, `resetDiscardsDoNotRefire`, `pendingDeathAppliesOnceOnNextJoin`
  - `IslandGameTest.twoPlayersGetSeparateIslandsAndResetsStayOnTheirOwn`: it now also asserts that slot 0 moves the world spawn, and restores it
  - `StarterGameTest.voidRespawnFixMovesUnsafeLandingsToStandingCell`
  - `CatGameTest.rescueAnchorIsTheWorldSpawn`
  - `DogGameTest.catKilledByDogLeavesTwoBloodlineCatsThatTheDogHunts`: it now also discards its free-willed dog and kittens at the end
- **Signature updates** in Bloodline, BloodlineRecovery, Island and StarterGameTest.
- **Isolation fixes**, found because batch order now varies between runs:
  - `DogGameTest.rescueWithoutCatUsesOwnLevelSpawn`: it now loads the spawn chunk first. `Level.getHeight` returns minY for an unloaded chunk, and the spawn chunk is unloaded once the default batch runs last.
  - `CatDayGameTest.regenerationRules`: moved to a platform at relative y 60. With the new batch layout, a neighbouring test's unlinked awake dog came within 16 blocks.
- **New `SkyblockGateGameTest` (8 tests).** Default environment (not Skyblock):
  - `testWorldIsNotSkyblockAndTheGateIsNotForced`: the override is null, the test world is a superflat with solid layers, and the gate and detection are false, also for the Nether and End
  - `detectionMatchesRealWorldPresets`: as above, using the registry presets
  - `joinOutsideSkyblockOnlySendsOneMessage`:
    - exactly 1 message, with the text checked
    - no build, slot, ledger or STARTED flag
    - no world spawn move, no respawn point, no player move
    - a pending-death ledger is not applied
    - `joinIsland`, `startIsland` and `registerIsland` are each gated on their own
    - still 1 message 5 ticks later
  - `sleepPrizeEventGivesNothingOutsideSkyblock`: an owned, calm cat within 32 blocks; `onWake` gives EMPTY and drops nothing, while the ungated rule as a control does give a prize
  - `extinctionRespawnAndRescueDoNothingOutsideSkyblock`:
    - the real island with an extinct-ready ledger survives every trigger, the retry tick and the cat's real death, with no bloodline cats
    - 0 kills, the owner player is alive, the blocks are unchanged and the dog is not discarded
    - no adoption; `standingCell`, `rescueAnchor` and `rescueLanding` are null
    - `onRespawn` does not move the player
- **New forced tests:**
  - `forcedGateRunsTheRespawnHookAndJoinHandler`: the respawn hook moves a void landing, the join handler accepts a player who already has a slot (no message, no rebuild), and the rescue anchor is the island
  - `forcedGateSleepPrizeEventGivesAPrize`
  - `thecat:forced_skyblock_solo`, alone in its batch: `forcedFirstJoinBuildsTheIslandThroughTheJoinHandler`
    - the real first join through `onJoin`, with the world book's base set 128 blocks away and the book restored afterwards
    - checks slot 0 at y 64, the ledger, the world spawn, the personal respawn point, the player position, the STARTED flag, the floating island, 1 cat and 1 dog for the player, the guide book, and that a second join builds nothing
    - it generates its chunks synchronously, then waits for entity-ticking (maxTicks 20000; it took 50 to 3332 ticks). When the solo batch ran first after server start, 600 ticks was too short.

## Results
| | Runs after the final code | Counts per run | Flakes |
|---|---|---|---|
| 26.3 | 3 `build --rerun-tasks` + 10 `runGameTest --rerun-tasks` | 159 unit, 72/72 gametests | 0 |
| 26.2 | 5 `build --rerun-tasks` + 5 `runGameTest --rerun-tasks` | 159 unit, 72/72 gametests | 0 |

The final runs covered all 6 batch orders.

Earlier failures, all fixed above:
- the solo test whenever its batch ran first: 9 runs before the fix
- `DogGameTest.rescueWithoutCatUsesOwnLevelSpawn`: 1 run
- `CatDayGameTest.regenerationRules`: 1 run

None of these was a gate failure.

## Release (release/)
- `thecat-0.1.0-alpha.1.jar` and the `-sources` jar come from the final default (26.3) build. The version is still 0.1.0-alpha.1.
- The jar's `fabric.mod.json` has `"minecraft": ">=26.2 <=26.3"`. Its description now starts "Skyblock worlds only ...".
- The jars built on 26.3 and on 26.2 have byte-identical classes (72) and resources. Only the manifest line `Fabric-Minecraft-Version` differs.
- Copied in: the updated description, changelog and checklist, plus LICENSE and the logos. `shasum -a 256 -c SHA256SUMS.txt` gives all OK.

```
4341acdf9ed1115155495655836b6029d683c9b3252e5a9b023cdcb9bdbcc246  CHANGELOG.md
600e4ba5e5b1a5690e85648eec6e096a53f29b10443a5148620f1913cfa76e87  LICENSE
e4f818da62aa5f240baa3d5777bf4f3699df3f4cc65983d4e034ebf179213110  curseforge-description.md
b6edb247ad5b04f5e0f54806ed96cf9027500dbafa0945592c2a1504d3ce0353  icon-128.png
4298dd119312c001f9833ab888a8ea3fe13d23a79f05b5640f2c1a5648c5b144  logo-512.png
eb33dded7e1b271b56463605550e2b331dd837df8ad6d9a480abfb911fee0ab2  release-checklist.md
c2c49850bef96eddca5234dfef75887fe08706b6560fe532e9721ba5aa18c710  thecat-0.1.0-alpha.1-sources.jar
9f59977352b7fd5f9613ffbd059fdca27f1430d5c4ad6828ed56359d22eb0a70  thecat-0.1.0-alpha.1.jar
```

## Docs
- **Spec:** a new "Skyblock worlds only" section. The first-spawn section is Skyblock only; the surface placement and the site-shift overlap argument were removed. The reset section says the reset is Skyblock only. The sleep prize section says the event entry is gated. Components and Testing were updated.
- **Plan:** the Global Constraints have a Skyblock-only bullet, and the surface wording was removed.
- **CurseForge description:** a "Skyblock worlds only" paragraph near the top. "In a normal world the same island is built on the surface" and the natural-terrain warning were removed. The alpha notice is kept, with the counts updated to 159 and 72.
- **CHANGELOG:** a Skyblock-only feature line. The normal-world reset limitation was removed, and the unverified Create World flow was added.
- **Checklist:** play-test and description items were added.
- **Guide book:** it had no text about normal worlds, so it is unchanged.

## Not verified
- **A real client:** not run. That includes the Create World screen offering "Skyblock", creating a real world with the preset and joining it, and seeing the chat line in a client.
- **A real dedicated server:** no player joined a real Skyblock or normal-world server. The join and respawn flows were exercised only through the handlers with mock players on the gametest server. The real `AFTER_RESPAWN` and `STOP_SLEEPING` event wiring was not exercised end to end. The handlers they call were.
- **Detection in a real Skyblock world:** the real `detect()` was never true at runtime in a created world. It was checked on the preset's generator built from the registry, which is the same object type that world creation uses.
- **Cross-version gametests:** not re-run with the jar from one version on the other version. Byte-identical classes were verified instead.
