# Dog immortal + 10x slower chewing: report

## Files changed
- src/main/java/com/thecat/entity/HostileDogEntity.java: immortality overrides, rescue, rescue cooldown.
- src/main/java/com/thecat/logic/DogRescueRules.java (new): pure rules (allowsDamage=false, belowWorld(y,minY) = y < minY-8, shouldRescue(cooldown,y,minY,stuck), RESCUE_COOLDOWN=100).
- src/test/java/com/thecat/logic/DogRescueRulesTest.java (new, 3 tests).
- src/main/java/com/thecat/logic/ChewRules.java: CHEW_SLOWDOWN=10, BASE_SOFT_TICKS=40, BASE_DEFAULT_TICKS=400, SOFT_TICKS=400, DEFAULT_TICKS=4000.
- src/test/java/com/thecat/logic/ChewRulesTest.java: exact values for soft/default, all four immune blocks, starter arithmetic (2 x 400 = 800).
- src/gametest/java/com/thecat/DogGameTest.java: dirt test budget 520 + "not faster than SOFT_TICKS" check; obsidian test also asserts dog targets the cat and never accepts an obsidian chew block; new dogIsImmortal and dogBelowWorldIsRescuedToCat.
- docs/superpowers/specs/2026-11-05-the-cat-design.md: starter breakout time, chew numbers, dog immortality/rescue, components, gametest list.

## Damage hook and other death paths
- `hurtServer(ServerLevel, DamageSource, float)` (the 26.3 hook SpecialCatEntity filters in) returns false via DogRescueRules.allowsDamage(); `isInvulnerableTo` returns true.
- `kill(ServerLevel)` no-op (/kill); `setHealth(h)` clamps to max health; `remove(KILLED)` ignored (other reasons, e.g. unload, dimension change, discard used by gametest cleanup, still work); `onBelowWorld()` no-op (vanilla void discard); `removeWhenFarAway` false, `requiresCustomPersistence` true, `checkDespawn` no-op, plus setPersistenceRequired() as before.
- Rescue (server tick): cooldown counts down; when DogRescueRules.shouldRescue(cooldown, y, level.getMinY(), isInWall()) the dog teleports (same dimension, teleportTo) to the nearest live special cat in its level, else to the level's respawn position + 1; fall distance and velocity cleared, chew reset, cooldown 100. Cooldown is not persisted (restarts at 0 after reload).
- Leash, bone calm, targeting and chewing code is untouched; leash/bone gametests still pass.

## Chewing
- Soft (dirt, gravel, sand, *_wool) 400 ticks; default 4000 ticks; obsidian, crying_obsidian, bedrock, reinforced_deepslate Integer.MAX_VALUE.
- ChewBlockGoal checked: idleTicks is set to 0 every tick a block is targeted/chewed, so MAX_IDLE_TICKS (40) and STUCK_COOLDOWN (100) only apply to ticks with nothing to chew; no change needed. Stair logic has no chew-time constants. Progress uses progress*10/needed, which scales.
- Starter layout: dog at sx+4, hollow wall dirt at sx+3, cube wall dirt at sx+2, interior at sx+1 on the same Y. Two soft blocks = 800 chew ticks; with ~20 ticks to start and a few ticks of walking between blocks, about 820-850 ticks (~42 s) to reach the interior. Not a full gametest (one-block timing is gametested, the arithmetic unit-tested).

## Measured gametest ticks (dogChewsDirtTowardCat)
Six runs: chew start 21, 21, 21, 21, 20, and one outlier 41; dirt broke at 420, 420, 420, 420, 419, outlier 440. Budget maxTicks=520 (worst 440 + 80 slack). Test also asserts break-tick minus start-tick + 1 >= 400.
Obsidian test: 600 ticks = 1.5x soft chew time, cell intact, dog alive, targeting the cat, no chew block.

## Test results
`cd <repo> && JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks`
BUILD SUCCESSFUL; 37 unit tests pass (32 + 5 new: 3 DogRescueRules, 2 ChewRules), 15 gametests pass (13 + 2 new). Ran 7 times, all green.

## Not verifiable without a client
- Visual crack overlay pacing over 400/4000 ticks; feel of the slower breakout in a real world.
- Rescue in a real skyblock world when the dog chews off the island (gametest covers teleport below minY in a test level only); stuck rescue via isInWall not gametested.
- Real /kill command and real lava/explosions in-world (damage sources are tested directly through hurtServer, kill, setHealth).
