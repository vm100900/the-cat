# Gametest fix: dog_game_test_dog_chews_dirt_toward_cat

## Root cause (production bug)
The dog's cat-targeting goal (`NearestAttackableTargetGoal`, mustSee=false) still used
`TargetingConditions.forCombat()`, and that checks line of sight by default. A dog fully walled in
by dirt can never see the cat, so `getTarget()` stayed null for the whole test. Temporary logging
showed `target=null` on every tick from 10 to 120. Because `ChewBlockGoal.canUse` needs a valid
target, it never started. In the real game this means a dog in an enclosure never digs toward the cat.
The test setup was correct. The obsidian test only passed because the dog never had a target there either.

## Change
`src/main/java/com/thecat/entity/HostileDogEntity.java`: the cat-targeting goal is now an anonymous
subclass that overrides `findTarget()`. It uses `TargetingConditions.forCombat().ignoreLineOfSight()`
with the follow range and the same not-calmed selector. A subclass was needed because
`targetConditions` is final and `getTargetConditions()` is private. The test and the tick budget are
unchanged. The temporary logging has been removed.

## Measurements (with the fix)
- Target acquired, and chewing started on the dirt at the dog's feet east of it, by about tick 20
  (progress was 1 at tick 20).
- 40 chew ticks, so the block broke at about tick 59. The test passes within its 100-tick budget.

## Runs
- runGameTest x3: "All 8 required tests passed" each time.
- `./gradlew test --rerun-tasks`: BUILD SUCCESSFUL, 22 tests, 0 failures.
- The obsidian test still passes and now really runs with the dog targeting the cat.
