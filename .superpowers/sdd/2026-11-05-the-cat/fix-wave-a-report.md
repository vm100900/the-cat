# Fix wave A report

Status: DONE_WITH_CONCERNS. The build is green: 137 unit tests and 60 gametests pass. Nothing was checked with a client; see the last section. The concerns are listed under "Concerns".

## The 7 bugs

### 1. A prize on the morning the cat turns hostile
- **Root cause:** `STOP_SLEEPING` fires before the cat's tick on the new day. `isHostileToday()` therefore read the old day's state, so the prize dropped, and the 55% roll made the cat hostile later in the same tick.
- **Change:** `SpecialCatEntity.syncDay()` is now the only code path for the once-per-day roll.
  - It is idempotent within a day.
  - It never rolls on a new cat's first check.
  - It never rolls after a reload in the middle of a day, because `lastSeenDay` is saved.
  - It is called by `tick()` and at the start of `isHostileToday()`, so every hostility check (prize, damage filter, aura, sitting, goals) sees the current day.
  - Test hooks: `setDayForTest`, `setDayRollForTest`, `getDayRolls`.
  - `SleepPrizeHandler` was split into `handleWake(level, player, bed, fullSleep)`, which the gametests call; `dropPos` is now public.
- **Tests:** `CatDayGameTest`:
  - `noPrizeOnTheMorningTheCatTurnsHostile`: after an unfed day, roll 0.3 gives no prize and a hostile cat; roll 0.55 drops a prize at the bed.
  - `dailyRollRunsOncePerDayChange`.

### 2. Reset recovery
- **Root cause:** the trigger was saved as fired before any world work, and nothing caught exceptions. A throw in `clearIsland`/`buildWorld` left a half-deleted island and a ledger saying "special cat alive" with no cat, and the exception escaped `die()`/tick.
- **Change:** `BloodlineLedger` has a persisted `ResetStage` (NONE, PENDING, KILLED, CLEARED) and a failed-attempt count. Both are serialised only while a reset is pending, and old ledgers still parse.
  - `BloodlineHandler.runReset` resumes from the stored stage and persists each stage when it is reached:
    1. kill the owner, then KILLED
    2. discard entities and clear the island, then CLEARED
    3. rebuild, then `resetAfterRemake`, which re-arms the trigger, sets `specialAlive`, empties the bloodline and adds 1 to `resets`
  - A retry from CLEARED deletes the island again first, so a half-built island never leaves a second cat or dog.
  - All work is inside try/catch, so nothing propagates out of `die()` or the tick. The death callbacks are also wrapped.
  - On failure: an error is logged with the owner, origin, stage and attempt. The retry runs on a later server tick (`END_SERVER_TICK`, backoff 10 ticks x attempt). After 5 attempts it stops and logs a "GIVING UP" error.
  - Pending resets resume at `SERVER_STARTED`.
  - Test hooks: `injectResetFailureForTest(owner, "clear"|"build")` (scoped per owner, because parallel gametests share the server), `setKillerForTest`, `forget`.
- **Tests:**
  - `BloodlineRecoveryGameTest.resetRetriesFailedStagesAndKillsOnce`, through the real `die()` path. Clearing throws half-way through the island, then the rebuild throws once. The test checks:
    - no exception escapes
    - the state is pending at KILLED, the island is half-deleted, and CLEARED is observed
    - it ends consistent: `specialAlive` true, empty bloodline, trigger re-armed, `resets` 1
    - exactly 1 cat and 1 dog, generation 1
    - the owner is killed exactly once
  - Unit test `BloodlineResetStageTest` (4 tests).

### 3. Removed cats stayed alive in the ledger
- **Root cause:** the ledger was only updated in `die()`.
- **Change:** `remove(RemovalReason)` is overridden in `SpecialCatEntity` and `BloodlineCatEntity`.
  - A removal with `reason.shouldDestroy()` (KILLED or DISCARDED) and no death already handled counts as a death. A special cat then also spawns its two bloodline cats.
  - UNLOADED_TO_CHUNK, UNLOADED_WITH_PLAYER and CHANGED_DIMENSION do not count.
  - Nothing is reported when the owner has no ledger, or while that owner's reset is running (`BloodlineHandler.tracksDeaths`). This is the guard that stops the reset's own discards from re-firing.
  - Updates are idempotent per UUID: a per-entity flag, a set-based ledger, and `onBloodlineCatDied` ignoring unknown ids.
- **Tests:**
  - `discardCountsAsDeathButUnloadDoesNot`: a discard drops the cat from the ledger, the two unload reasons keep it, a repeat report does nothing, and a discarded special cat is recorded dead with 2 bloodline cats.
  - `resetDiscardsDoNotRefire`: the reset discards a live, desynchronised old cat and a stray bloodline cat; no kittens appear, there is 1 kill and 1 reset, and the ledger ends consistent.

### 4. The dog chewed unbreakable blocks, and chew progress was lost
- **Root cause:** only four ids were immune. Separately, `resetChew()` cleared the progress whenever the goal stopped, the dog slept, the dog was rescued or the target changed.
- **Change:**
  - `ChewRules.IMMUNE` (Minecraft-free) now holds: obsidian, crying obsidian, bedrock, reinforced deepslate, end portal, end portal frame, end gateway, nether portal, barrier, light, structure void, the 3 command blocks, structure block, jigsaw, test_block, test_instance_block, spawner, trial spawner, vault, beacon and respawn anchor.
  - `HostileDogEntity.isChewable` also rejects any block with a negative destroy speed, as well as non-solid blocks.
  - My judgement: containers, signs and banners stay chewable at 4000 ticks. They are normal breakable blocks, and their contents still drop.
  - New pure `ChewMemory`: per-position progress tied to the block id, at most 16 positions, least recently chewed evicted. It is persisted as `thecatChewMemory`, and the old `chewPos`/`chewProgress` keys are still read.
  - `HostileDogEntity.chewStep(pos)` is the single per-tick chew step that `ChewBlockGoal` calls.
  - `resetChew()` now only clears the crack overlay.
  - An entry is forgotten when its block breaks or a different block is found there: on the next chew, plus a prune every 20 ticks.
- **Tests:**
  - Unit: `ChewRulesTest.immuneListCoversTechnicalAndProtectionBlocks`; `ChewMemoryTest` (6 tests).
  - Gametests:
    - `dogCannotChewBarrierOrEndPortalFrame`
    - `chewProgressSurvivesAnInterruption`: a bone mid-chew; progress is kept while asleep, never goes down, and the block breaks at a total of `SOFT_TICKS`
    - `chewMemorySurvivesSaveAndLoad`, including the old keys
    - `penDirtBreaksExactlyAtItsChewTime`

### 5. Time running backwards
- **Change:** in `syncDay`, when the day moves backwards, nothing is rolled, `hostileUntilDay` becomes `min(·, today+1)` and `lastFedDay` becomes `min(·, today)`.
- **Test:** `timeBackwardsClampsHostilityAndFeeding`. A cat hostile until day 11, rewound from day 10 to day 0, gets until-day 1 and `lastFedDay` 0, and is calm on day 1.

### 6. Dog rescue outside the overworld
- **Root cause:** the no-cat branch used `getRespawnData().pos()` (overworld coordinates) in any dimension.
- **Change:** `spawnFallback(level)` returns the top of the spawn column only when the respawn data belongs to this dimension and the column is not empty. Otherwise it returns null, and `rescue` leaves the dog alone, logs once and starts the cooldown.
- **Test:** `rescueWithoutCatUsesOwnLevelSpawn`. The overworld gives the expected column. The Nether returns null, and a dog there is not moved.

### 7. Bloodline cats teleported to their owner
- **Change:**
  - Vanilla `FollowOwnerGoal` is replaced at its own priority by `BloodlineCatEntity.WalkToOwnerGoal`, a FollowOwnerGoal subclass with the vanilla Cat parameters 1.0/10/5.
  - `shouldTryTeleportToOwner()` returns false and `tryToTeleportToOwner()` is a no-op. These are the only teleport paths in 26.3: FollowOwnerGoal and the tamable panic goal.
  - Sitting still works through the vanilla `SitWhenOrderedToGoal` and `unableToMoveToOwner`.
- **Test:** `bloodlineCatsWalkButNeverTeleport`. The owner stands on a platform 40 blocks away and 19 blocks up.
  - A vanilla control cat teleports there.
  - The bloodline cat never moves more than 2 blocks in one tick and stays more than 30 blocks away.
  - An ordered-to-sit cat stays seated in place.
- **Mutation check:** restoring the teleport makes the bloodline cat jump 46 blocks, and the test fails.

### Extra bug found: the special cat teleported to its owner
- The spec says it never follows or teleports, but it kept vanilla's FollowOwnerGoal. The old test only passed because the cat had no free will and the owner was in the air.
- **Fix:** the goal is removed and the teleport methods are disabled.
- **Test:** the rewritten `catFarFromOwnerDoesNotMoveAndNothingIsForceLoaded`. Without the fix, the cat jumped 42 blocks and the test failed.

### Extra test-environment bug: mock players built islands at the world spawn
- `makeMockServerPlayerInLevel` goes through the join event, so the first-join kit built a full island at the world spawn for each mock player and buried tests placed there. This was the real reason behind the old "StarterGameTest islands can bury this cat" allowance.
- **Fix:** a gametest-only `main` entrypoint, `GameTestSetup`, calls `StarterKitHandler.disableJoinKitForGameTests()`. The kit is still tested through `build`/`buildWorld` and the new `markStarted`.

## Tests added, replaced and removed

### Removed
- `HungerLogicTest.feedingDoesNotEndHostilityEarly`: it only compared constants. It is replaced by the entity feed path in `feedingRaisesLastFedDayAndBondOnlyForPremium`: a hostile cat fed a golden carrot stays hostile.
- `DogRescueRulesTest.dogNeverAcceptsDamage`: a tautology, since it only checked a `return false`. The real `dogIsImmortal` gametest covers this.

### Replaced or strengthened
- **`catLooksSpecial…`:** the constant-vs-constant scale check is replaced by a real check that the special cat's hitbox is 1.25x a vanilla cat's.
- **`sleepPrizeWildcardRawItems`:** now pins the size to 477, and the dump goes only to `build/thecat-gametest/raw-wildcard-items.txt`. That dump is identical to the 477-line file in `.superpowers`, which is no longer written.
- **`tropicalFishIsOrdinaryFoodWithoutWool`:** discards only wool entities it created.
- **`catFarFromOwner…`:** no longer accepts "either this or that". It uses free will and a resolvable owner on reachable ground, plus a vanilla control cat, and asserts no rescue, no jump over 2 blocks, more than 30 blocks from the owner, and no force-loading.
- **`dogCannotChewObsidian`:** replaced by a shared `assertImmuneCell` helper and split into 4 gametests: obsidian, crying obsidian, bedrock and reinforced deepslate. Each asserts, every tick of a `SOFT_TICKS`+100 window:
  - the dog keeps the cat as target
  - it never accepts a chew block
  - the goal's immune hit count grows
  - all blocks survive
- **Timing budgets:**
  - `dogChewsDirtTowardCat`: `SOFT_TICKS` + `CHEW_START_SLACK` (200).
  - `sleepingDogDoesNotChew`: window `SOFT_TICKS`+150, inside the 1200-tick sleep.
  - `sleepingLeashedDogDoesNotHurtHolder`: 300 to 500 ticks, after one flaky failure at tick 302.
- **Cleanup:**
  - `BloodlineGameTest` island tests now forget the ledger and clear their islands and entities in `finally`.
  - Its first two tests discard the cats and dog they spawned.
  - Starter tests already cleaned up.

### Added
- **Unit tests:**
  - `ChewMemoryTest` (6)
  - `BloodlineResetStageTest` (4)
  - `ChewRulesTest.immuneList…`
  - `GameTestEntrypointsTest`: fails when a class containing `@GameTest` is missing from `src/gametest/resources/fabric.mod.json`, or a listed class does not exist
  - `GuideBookTest.lineEstimateWrapsWords` and `dogAndBloodlineTextMatchTheRules`
- **`pageLimits`:** now allows 8 to 16 pages, a maximum of 220 characters, and at most 13 estimated lines at 19 characters per line.
- **New gametest class `CatDayGameTest` (9 tests):**
  - morning prize
  - prize conditions: full sleep, owner, 31 vs 33 blocks, hostile, drop at the bed
  - daily roll
  - time running backwards
  - feeding: `lastFedDay`, bond only for premium, bread ignored, effect of bond on pool weights
  - damage filter against `genericKill`, player attack, lava, `inFire`, `onFire`, explosion and void, on calm and hostile cats, plus `Entity#kill` on a calm cat
  - regeneration: on, off when starving, off with an awake dog near, on with a sleeping dog
  - the hostile target goal accepts the owner and rejects a stranger
  - `foodTiersAreRealItems`: all 8 foods are registered items with the right tier. This lives in a gametest rather than `DataFilesTest` because the registries need a bootstrapped game.
- **New gametest class `BloodlineRecoveryGameTest` (7 tests):** the reset-retry, discard/unload and reset-discard tests above, plus `pendingDeathAppliesOnceOnNextJoin`, `starterFlagOncePerPlayer` and `bloodlineCatsWalkButNeverTeleport`.
- **`DogGameTest` additions:**
  - crying obsidian, bedrock, reinforced deepslate, barrier/end portal frame
  - `penDirtBreaksExactlyAtItsChewTime`: intact at 5999, broken at 6000, no drops; obsidian gets 0 progress
  - `chewProgressSurvivesAnInterruption`
  - `chewMemorySurvivesSaveAndLoad`
  - `chewGoalIdleTimeout`: gives up after exactly 40 idle ticks with a 100-tick back-off; ticks with a block to chew are never idle
  - `stuckDogIsRescuedToCat`
  - `rescueWithoutCatUsesOwnLevelSpawn`
- **`StarterGameTest.guideBookConstantsMatchGame`:** now also checks `PRIZE_RANGE` against `CAT_RANGE`.

### Skipped or limited
- **Hostile cat acquiring the owner by its own search:** the in-level mock player always reports CREATIVE, and the plain mock is not in the player list. The test checks the real goal's own `TargetingConditions` instead (`ownerTargetGoalAccepts`). `hostileCatAttacksItsOwner` is kept as it was.
- **Full sleep:** the real sleep counter is not driven. The `isSleepingLongEnough` result is passed as the `fullSleep` argument.

## Mutation checks
Each of these was reverted after the run, and the targeted gametests failed every time:
- the `syncDay` call in `isHostileToday`
- the teleport overrides on both cats
- the bloodline `remove` hook
- `resetChew` forgetting progress

## Files changed
- **main:**
  - `entity/SpecialCatEntity`, `BloodlineCatEntity`, `HostileDogEntity`
  - `goal/ChewBlockGoal`
  - `event/BloodlineHandler`, `SleepPrizeHandler`, `StarterKitHandler`
  - `logic/ChewRules`, `BloodlineLedger`, `PrizeRoller` (`weight` is now public), `GuideBook`
  - new `logic/ChewMemory`
  - `TheCatMod` (`BloodlineHandler.register()`)
- **tests:** `ChewRulesTest`, `HungerLogicTest`, `DogRescueRulesTest`, `GuideBookTest`; new `ChewMemoryTest`, `BloodlineResetStageTest`, `GameTestEntrypointsTest`.
- **gametests:** `CatGameTest`, `DogGameTest`, `BloodlineGameTest`, `StarterGameTest`; new `CatDayGameTest`, `BloodlineRecoveryGameTest`, `GameTestSetup`; `src/gametest/resources/fabric.mod.json` (new entrypoints and the `main` initializer).

## Docs
- **Spec:**
  - the prize conditions and `syncDay`
  - regeneration
  - the 8 foods: the JSON decides the tier, and the gains are constants in `BondLogic`/`HungerBar`
  - the daily roll and time running backwards
  - the immune rules, including the `_wool` suffix and grass and other blocks at 4000 ticks
  - chew progress kept forever (`ChewMemory`)
  - dog rescue fallback
  - bloodline cats walk and sit but never teleport; the special cat never follows
  - removal-as-death
  - reset recovery
- **Plan:** a note that the Global Constraints match the code and override superseded steps. Added a fix wave A constraint and the `thecat:thecat_started` flag wording. Marked as superseded: the cube/saplings starter step, the client-check step, "dog chews dirt in under 100 ticks" with two vanilla cats, teleport-back, and the old chew times.
- **Guide book:** now 16 pages, each at most 13 estimated lines and at most 220 characters.
  - SLEEP PRIZES is split, with the wildcard and wool text on the next page.
  - THE DOG is split. It now says he remembers his progress per block and stops at unbreakable blocks, obsidian, crying obsidian, bedrock and reinforced deepslate.
  - A new page says the kittens walk after you but never teleport, and stay put when told to sit.
  - The 32-block prize range and the regeneration rule are mentioned.

## Results
`cd <repo> && JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks`: BUILD SUCCESSFUL. 137 unit tests pass, 0 failed (was 125). The log prints "All 60 required tests passed :)" (was 35), which shows that `build` runs the gametests through `runGameTest`. Three consecutive full runs before the last book edit all printed "All 60 required tests passed". The expected "island reset ... failed ... retrying" errors in the log come from the injected-failure test.

## Concerns
- **`dogBelowWorldIsRescuedToCat` failed once** in about 8 runs ("dog was not rescued to the cat" at tick 6) and passed on every rerun. It is an existing test with a 6-tick window that rescues to the nearest special cat in a shared level. It is not changed; widening its window is a candidate fix.
- **A block broken and replaced by the same block type** within 20 ticks keeps its chew progress, because block-change events are not hooked.
- **Removal-as-death is harsh:** if another mod discards the special cat of an owner who has a ledger, the bloodline cats spawn where it was. If the island also has none left, the owner's bloodline can end.
- **Retry backoff is in memory only.** Stage and attempts are persisted, and a restart resumes pending resets that have fewer than 5 attempts.

## Not verified without a client
- the book's real page wrapping (the 19-character, 13-line estimate is a heuristic)
- the crack overlay when chewing resumes
- a real player sleeping, and a real `ServerPlayer` dying and rejoining
- walking-follow behaviour over long, real terrain
- multiplayer behaviour
