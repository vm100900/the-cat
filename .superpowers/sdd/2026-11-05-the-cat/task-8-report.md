# Task 8 report: Gametests

Status: DONE_WITH_CONCERNS (compiled only; per user rule no gametest was run)

## Files
- Modified `build.gradle`: added `fabricApi { configureTests { createSourceSet = true; modId = "thecat-gametest"; enableGameTests = true; enableClientGameTests = false; eula = true } }`.
- Created `src/gametest/resources/fabric.mod.json` (mod `thecat-gametest`, entrypoint `fabric-gametest`: `com.thecat.CatGameTest`, `com.thecat.DogGameTest`; literal version 1.0.0 because the main processResources expansion does not apply to this source set).
- Created `src/gametest/java/com/thecat/DogGameTest.java`, `src/gametest/java/com/thecat/CatGameTest.java`.
- No production code changed, no test hooks added.

## Gametest setup found (verified in jars, not guessed)
- Loom 1.20.0-alpha.4 `FabricApiExtension#configureTests(GameTestSettings)` (javap): properties createSourceSet, modId, enableGameTests, enableClientGameTests, eula, clearRunDirectory, username. Creates source set `gametest`, run config `gameTest` (run dir build/run/gameTest). `./gradlew tasks --all` lists `compileGametestJava`, `processGametestResources`, `gametestClasses`, `runGameTest`.
- fabric-gametest-api-v1 4.0.36: annotation `net.fabricmc.fabric.api.gametest.v1.GameTest` (defaults: structure `fabric-gametest-api-v1:empty` (8x8x8 air SNBT shipped in the jar), environment `minecraft:default`, maxTicks, setupTicks, required, ...). Methods must be public, non-static, void, one `net.minecraft.gametest.framework.GameTestHelper` parameter; classes listed under the `fabric-gametest` entrypoint. Tests succeed via `helper.succeed()/succeedWhen/startSequence().thenSucceed()` and fail on any thrown `GameTestAssertException` (helper.assertTrue etc.) or on timeout.
- `GameTestHelper#makeMockPlayer(GameType)` returns a plain `Player`, not a `ServerPlayer` registered in the PlayerList.

## Run later
`JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew runGameTest`

## Compile result
`./gradlew compileJava compileGametestJava` with JDK 25: success, no errors or warnings printed.

## Tests
- DogGameTest.dogChewsDirtTowardCat (maxTicks 100): dog sealed in a 1x2 dirt cell, no-AI special cat 4 blocks east; succeeds once the dirt block directly east (feet or head row) is air.
- DogGameTest.dogCannotChewObsidian (maxTicks 620): same with obsidian; at tick 600 asserts every cell wall/roof block still obsidian.
- DogGameTest.boneCalmsDogThenItRevertsToAttacking: waits for the dog to hurt the cat, uses the real `mobInteract` with a mock survival player holding 2 bones (asserts consumed, calm ticks = 1200, 1 bone left, not tamed); for 200 ticks asserts calm, no target, cat health never below value at calm; then shortens the calm with the public `calm(20)` and waits until the dog is not calm, targets the cat and the cat's health drops again.
- DogGameTest.catKilledByDogSplitsIntoTwoVanillaCats: cat at 1 HP next to the dog; succeeds when the cat is dead, 0 `SPECIAL_CAT` and exactly 2 `EntityTypes.CAT` remain in the test area.
- CatGameTest.catBelowWorldReturnsAboveMinY: cat teleported to minY-20; succeeds when y > minY, not dying, health kept; then discards it.
- CatGameTest.damageFilterFollowsMood: calm cat rejects generic and void; hostile cat rejects void, accepts generic and loses health.
- CatGameTest.starvationHurtsCalmCatAtZeroHunger: direct starve damage accepted while calm; then hunger set to 0 and waits for >= 5 HP loss from the real tick (80 ticks), still calm.

## Deviations / limitations
- (c) covers only the offline/no-owner fallback (overworld respawn point). The mock player is not in the server PlayerList, so `findOnlineOwner` cannot see it; the online-owner teleport and the other-dimension/trapped/too-far rules are not covered. The rescued cat may land in an unloaded chunk at world spawn; the test only checks its y, health and that it is not dying.
- (b) the revert phase uses `calm(20)` (public API) rather than waiting the full 1200-tick bone calm.
- (e)/(f) set persisted state (hostileUntilDay, lastSeenDay, hunger, starveTimer) by saving the cat with `TagValueOutput`, editing the NBT and `Entity#load(TagValueInput)`; this depends on the save keys in SpecialCatEntity. Hostility via the real day-start roll (55%) is not exercised.
- (d) relies on the dog's real melee hit; it does not separately verify the starvation-kill or hostile-kill paths.
- (a) timing is tight: target acquisition (random interval) + chew goal search + 40 chew ticks must fit in 100 ticks; if flaky, it is the timing budget from the brief, not necessarily a bug.
- Nothing was run (user rule).
