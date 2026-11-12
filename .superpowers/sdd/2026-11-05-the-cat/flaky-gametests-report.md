# Flaky gametests: investigation and fix

Status: DONE. I found and fixed two root causes. One is in the tests (isolation) and one is a small production bug.

## Baseline: 15 runs before any change

`./gradlew runGameTest` was run 15 times. The logs are `/tmp/gt-1..15.log`. 4 of the 15 runs failed:

| test | failures | message |
|---|---|---|
| `dog_game_test_dog_below_world_is_rescued_to_cat` | 2/15 | dog was not rescued to the cat on tick 6 |
| `cat_day_game_test_regeneration_rules` | 2/15 | no regeneration: 400.0 -> 396.0 / 392.0 on tick 45 (this flake was not reported before) |
| `dog_game_test_bone_sends_dog_to_sleep_then_he_wakes_and_attacks` | 2/15 | cat health dropped while the dog slept on tick 39 / 59 |

I then added temporary logging and ran another 12 + 17 runs (`/tmp/gi-*`, `/tmp/gb-*`) to collect evidence. The logging covered:
- every hit on a special cat, with the damage, the source entity, its position and its UUID;
- every dog rescue, with the start position, the destination and every live special cat with its distance;
- the UUIDs of the cat and dog in the two Dog tests.

All of this logging has been removed (`grep -rn INSTR src` finds nothing).

## Root cause 1 (test isolation): dogs loaded at (0, 0, 0)

**Evidence.** In every instrumented run, 3 hostile dogs were rescued `from (0.0, 0.0, 0.0)`. Each time they went to whichever special cat of a parallel test was nearest the world origin, and then bit it:
- in 8 of 12 runs, the origin dogs dealt between 1 and 30 hits;
- in `gi-8` they landed on the cat of `regenerationRules`, which then failed with 400 -> 392 (two bites of 4);
- in `gb-13` they landed on the cat of `boneSendsDogToSleep...`, which failed with "cat health dropped while the dog slept".

No cat was ever hit by a second dog other than these origin dogs. That rules out normal neighbour-test hunting and any production sleep or attack problem: the sleeping dog itself never hit its cat.

**Cause.** `chewMemorySurvivesSaveAndLoad`, `syncedAsleepFlagFollowsSleepAndReload` and `oldCalmTicksKeyIsRead` save a dog, remove `UUID` and `Pos` from the tag, and `load()` it into a dog spawned in the test. When `Pos` is missing, the load puts the entity at (0, 0, 0). That spot is outside every test. The dog there is stuck or in the void, so its rescue teleports it to the nearest special cat in the whole level, which belongs to another test. `CatDayGameTest.dailyRollRunsOncePerDayChange` did the same with a special cat, which then sat at the origin for 5 ticks as a stray rescue target.

**Fix (tests only).**
- `DogGameTest` has a new helper, `loadKeepingPosition(dog, tag)`. It loads the tag and then puts the dog back where it was spawned with `snapTo(...)`. All 5 dog `load` calls now use it.
- `CatDayGameTest.dailyRollRunsOncePerDayChange` puts the loaded cat back the same way.
- No assertion was changed.

## Root cause 2 (production bug): a dog can be rescued to a cat that is in the void

**Evidence (`gb-17`).** The below-world dog at y = -104 was rescued to `(148446.5, -84.0, ...)`. That is the cat of `CatGameTest.catBelowWorldEmergesAtIslandSpawnNotAtOwner`, which the test deliberately teleports to `minY - 20 = -84`. In 3D that cat was nearer than the test's own cat on the floor (Δy 20 against Δy 111). The dog then fell again, was seen at y = -306, and was rescued a second time. So at tick 6 it was 115 blocks from its cat.

**Cause.** `HostileDogEntity.rescue` picked the nearest live special cat without checking that the cat is in the world. The same thing can happen in a real game: if the dog needs a rescue while the cat is falling through the void, the dog is "rescued" back into the void.

**Fix.**
- New rule `DogRescueRules.isRescueDestination(catY, minY)`, which is `catY >= minY`.
- `rescue()` only considers live cats that pass this rule.
- New deterministic gametest `DogGameTest.dogIsNotRescuedToACatInTheVoid`. It puts a void cat directly under a below-world dog (the setup asserts that this cat is the nearest), puts the dog's own cat on the floor, and calls `rescue()` directly. The dog must land at the cat on the floor.
  - With the filter reverted, it failed: "dog was not rescued to the cat on the floor: (..., -84.0, ...)". The same run also reproduced the original `dog_below_world_is_rescued_to_cat` failure (`/tmp/gt-before.log`).
  - With the fix, it passes.

## Results after the fix

| | before (15 runs) | after (25 runs) |
|---|---|---|
| `boneSendsDogToSleepThenHeWakesAndAttacks` | 2 failed | 0 failed |
| `dogBelowWorldIsRescuedToCat` | 2 failed | 0 failed |
| `regenerationRules` | 2 failed | 0 failed |
| whole suite | 4 of 15 runs failed | 25 of 25 runs passed, "All 61 required tests passed" (logs `/tmp/ga-1..25.log`) |

`./gradlew build --rerun-tasks`: BUILD SUCCESSFUL. 137 unit tests pass, 0 fail, and "All 61 required tests passed". There are now 61 gametests instead of 60 because of the new regression test.

## Files changed
- `src/main/java/com/thecat/logic/DogRescueRules.java`: `isRescueDestination`.
- `src/main/java/com/thecat/entity/HostileDogEntity.java`: the `rescue()` filter.
- `src/gametest/java/com/thecat/DogGameTest.java`: `loadKeepingPosition`, the 5 load sites, and the new test.
- `src/gametest/java/com/thecat/CatDayGameTest.java`: the loaded cat is put back at its spawn position.

## Not resolved / residual risk
- Tests still run in a vanilla grid with about 5 to 6 blocks between them, while the dog's `TRACK_RANGE` is 32. A free dog in a test without its own cat could still, in principle, hunt a neighbour's cat. I saw no such cross-test hit in 29 instrumented runs.
- If this ever shows up, the Fabric `@GameTest(padding = N)` attribute can space the tests further apart. I did not apply it because I had no evidence that it was needed.
- `rescue()` still picks the nearest cat in the whole level, not "its own" cat. That is fine in the game, which has one cat per island, and it is deterministic in the tests now that no strays are left at the origin or in the void.
