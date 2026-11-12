# Task 6 report: Hostile dog entity and chewing

Status: DONE_WITH_CONCERNS (compiles; nothing run, per user instruction)

## Review of the cancelled implementer's work
HostileDogEntity.java, ChewBlockGoal.java, the TheCatMod registration and the TheCatClient renderer were all already written and, on review, meet the brief. I found no defects that needed code changes, so this round changed no files. The work is now checked by compiling it.

## Real 26.3 API names used (they compile against the Loom merged jar)
- `net.minecraft.world.entity.animal.wolf.Wolf`, `Wolf.createAttributes()`, `registerGoals()`, `mobInteract(Player, InteractionHand)`, `isFood(ItemStack)`, `setTarget(LivingEntity)`, `getLeashHolder()`, `isLeashed()`
- Goals: `FloatGoal`, `MeleeAttackGoal(PathfinderMob,double,boolean)`, `WaterAvoidingRandomStrollGoal`, `LookAtPlayerGoal`, `RandomLookAroundGoal`, `HurtByTargetGoal`, `NearestAttackableTargetGoal(Mob,Class,boolean,TargetingConditions.Selector)`, `TargetGoal` (field `targetMob`), `Goal.Flag`, `requiresUpdateEveryTick()`
- Chewing: `PathNavigation#createPath(Entity,int)`, `Path#canReach()`, `Level#destroyBlock(BlockPos,boolean)`, `ServerLevel#destroyBlockProgress(int,BlockPos,int)`, `BuiltInRegistries.BLOCK.getKey(block).toString()` passed to `ChewRules.ticksToBreak`
- Items: `ItemStack#is(Items.BONE)`, `ItemStack#consume(int, LivingEntity)`
- Save: `ValueOutput#putInt/putLong`, `ValueInput#getIntOr/getLongOr`, `BlockPos#asLong/of`
- Registration: same pattern as SPECIAL_CAT (`EntityType.Builder.of(...).sized(0.6,0.85).noLootTable().build(key)`), `FabricDefaultAttributeRegistry.register(HOSTILE_DOG, Wolf.createAttributes())`; client `EntityRendererRegistry.register(HOSTILE_DOG, WolfRenderer::new)`

## Files (all already present; checked, not changed)
- src/main/java/com/thecat/entity/HostileDogEntity.java: replaces the wolf goals. Chew goal (priority 1), melee (2, turned off while calmed). Targets: leash holder (1), hurt-by (2), SpecialCatEntity (3, no rule that skips cats). `isCalmed()`/`isCalm()`, `calm(int)` (clears target, stops navigation, resets chew), countdown in `tick()`, `setTarget` forced to null while calmed. Bone intercepted before Wolf#mobInteract (consumed, calm 1200 ticks, never tames). `isFood` returns false. Saved data: `calmTicks`, `chewPos`, `chewProgress`.
- src/main/java/com/thecat/goal/ChewBlockGoal.java: every 10 ticks, if the target (within 32 blocks) cannot be reached, picks the solid block next to the dog facing the target (feet level, or head level if the target is higher). Per-block progress is kept on the dog (`advanceChew` resets when the position changes). Breaks with `destroyBlock(pos,false)` at `ChewRules.ticksToBreak(id)`. Immune (MAX_VALUE) blocks are skipped. Shows crack overlay progress.
- TheCatMod.java: `HOSTILE_DOG` = `thecat:hostile_dog` plus default attributes. TheCatClient.java: WolfRenderer.

## Compile
`JAVA_HOME=.../openjdk@25/... ./gradlew compileJava` -> exit 0, no errors.

## Deviations
- Melee damage uses vanilla Wolf#doHurtTarget (source entity = the dog, which SpecialCatEntity classifies as DOG). Damage is Wolf's attack damage attribute (4); no custom value.
- The chew goal only checks the single block in the main horizontal direction toward the target (plus the block above it). It does not follow the full path.
- The leash-holder target goal works for any LivingEntity leash holder. Creative/spectator players cannot be attacked (vanilla canAttack rules).

## Unverified at runtime (check in the end-of-project test pass)
1. The dog targets and damages the special cat. The cat takes DOG damage while calm, and its regen pauses near an uncalmed dog.
2. Chewing: dirt breaks in about 2 s, stone slowly (400 ticks), obsidian/bedrock never. Progress resets when the block changes. The crack overlay clears.
3. Starter scenario: the dog chews out of the 3x3x3 dirt block. Watch for whether `path.canReach()` and the single-direction block pick get it stuck (for example, the target is diagonal or the blocking block is not in the main axis).
4. A bone calms the dog for about 60 s, is consumed, never tames (no hearts, no owner), and the dog reverts afterwards. Survival mode: the bone count decreases.
5. Leash: the leash attaches, the dog stays with the holder and attacks the holder in survival.
6. calmTicks/chew state survive a save and reload.
7. WolfRenderer renders the subclass without a crash (wolf variant/sound data defaults).
8. Wolf NeutralMob anger logic does not override the calm state (e.g. anger kept after being hit while calmed). `setTarget` blocks targets while calmed, but anger timers were not checked.

---

# Fix round 1

## Changes
- ChewBlockGoal rewritten:
  - `findBlocking` steps along a straight 3D line (0.25-block steps, `BlockPos.containing`) from the centre of the dog's feet cell to the target's feet cell. It skips the dog's own cell and air, and stops (null) when it reaches the target's cell. It returns the first solid chewable block. If the first solid block is immune, `routeAround` tries the cell above, the cell below, and the two horizontal cells perpendicular to the line. If none is chewable, the same ray is repeated one block higher (head row). Null only if nothing chewable is found.
  - Movement: if the obstruction is out of reach (more than 2 blocks from the dog's centre), the goal walks to it with `getMoveControl().setWantedPosition`. If nothing obstructs the line, it walks straight at the target. It gives up after 40 idle ticks, which hands control back to navigation and the melee goal. canUse still requires `createPath(...).canReach()` to be false, so the goal (MOVE|LOOK flags) never blocks melee while the target can be reached.
  - Progress resets on any block change (`advanceChew`). Immune blocks are never broken. The crack overlay is cleared in `stop()`.
- Range: `HostileDogEntity.TRACK_RANGE = 32`. New `createHostileDogAttributes()` (Wolf attributes plus `Attributes.FOLLOW_RANGE` 32), now registered in TheCatMod. The chew goal uses the same constant. NearestAttackableTargetGoal reads the follow range attribute.
- Minor: the leash-holder target goal ignores creative and spectator holders. `isCalm()` is kept because the brief names it.

## Compile
`JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew compileJava` -> exit 0. The only warning is the known deprecation note for TheCatClient.

## Starter layout, cell by cell
Coordinates: cube interior x 1..3; cube wall at x=4; dog block x 5..7 with the dog's hollow at (6,y,·), which sits against the wall face at x=5 (the dog block touches the wall, so the dog cell is 2 from the wall and the cells between it and the interior are x=5 (dog-block dirt) and x=4 (wall)). Same y-level as the cat unless noted.
- Level target (cat at x=2): pathing fails, so canUse runs. The ray from (6.5) toward (2.5) crosses x=5 (dirt, chewable, distance 1) and returns it. After 40 ticks (soft) it breaks. The next tick, the ray crosses x=5 (now air), then x=4 (wall dirt, centre distance 2, within the 2.0 reach) and chews it in place. If the dog is slightly off-centre, it walks into x=5 first. After the wall breaks, the ray reaches the cat's cell, so it returns null and the goal walks at the cat. Pathing now succeeds, so melee takes over.
- Diagonal target (cat at x=2, z offset ±1): the line passes through x=5 at an adjacent or diagonal z, then x=4 at the neighbouring z. Each solid cell is chewed in the order the line hits it. A corner cell the line clips may also be chewed. The dog walks into each opening as it appears.
- Target below (the cat on a floor lower than the dog): the line slopes down, so the first solid cell is the dog-block dirt in front and below, or the floor under the dog. The dog chews it, drops into the gap by gravity and keeps going.
- Target above: the line slopes up, so it chews the cell in front at head height or the cell above the dog. CAVEAT: the dog can only climb 1-block steps. A vertical shaft straight up leaves it unable to rise, and the goal then idles and yields. A slope works only when the line is shallow enough to make a staircase.
- Immune block in the way (for example obsidian at x=4 on the line): it tries the cells above, below, north and south of it. The first chewable one is chewed and the dog approaches it. The next search hits obsidian again and gets routed around once more. There is no full pathfinding around large immune walls.

## Still unverified at runtime
- Everything in the earlier list. In particular, whether the starter dig actually completes: whether `setWantedPosition` gets the dog into newly opened 1-block cells, whether `createPath().canReach()` flips correctly once the way is open, and whether the 40-tick idle release hands back to melee cleanly.
- Climbing toward a target that is higher (the staircase case). Routing around immune blocks.
- A 32-block follow range when acquiring a target through walls (the target goal uses mustSee=false).

---

# Fix round 2

## Changes (ChewBlockGoal only)
- Stair mode: when the target's feet Y differs from the dog's by more than 1, `stair()` replaces the ray.
  - Direction: the dominant horizontal axis toward the target. If the target is within 1 block horizontally (overhead or underfoot), the direction is `Direction.from2DDataValue(floorMod(feetY, 4))`. That is a spiral: each level turns 90 degrees, so it never digs a straight shaft.
  - Going up: chew `own.above()` (jump room), then `front.above()` (the cell the dog stands on next). `front` must stay solid as the step's support; the direction is skipped if it is air. Once both cells are clear, the dog is moved onto `front.above()` (`setWantedPosition` plus `getJumpControl().jump()`), then it searches again. Result: one block of rise per block of horizontal travel.
  - Going down: chew `front`, then `front.below()`, then step down onto `front.below()`. Each step drops 1 block at most.
  - If a needed cell is immune, the next of the four directions (clockwise) is tried. If all four are blocked, the dog walks at the target and the goal yields after 40 idle ticks.
- Support: in level mode (|dy| <= 1), the ray and the immune-block reroute skip any cell below the dog's feet Y, so the dog never digs a pit under itself. Stair mode never touches `own.below()`.
- Minor: the search result is cached while the goal is idle; it walks the ray again at most every 5 ticks, or straight after a block breaks or a stair step is reached. canUse also accepts an open stair step.
- Not done: continuing the immune-block reroute past the immune block (it still only tries the neighbours).

## Compile
`JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew compileJava` -> exit 0. The only output is the known deprecation note.

## Unverified at runtime
- Whether the wolf move and jump controls actually get it up onto a 1-block stair inside a 1-wide tunnel. The step's headroom is the single cell `front.above()`, which is enough for a 0.85-tall dog in theory. Whether stair mode makes progress at all.
- The spiral when the target is directly overhead or underfoot.
- The handover from stair mode to level mode when |dy| becomes <= 1. Whether pathing (`canReach`) then hands back to melee.
- Whether the 40-tick idle release keeps causing restarts in places the dog cannot climb.
- Everything listed in the earlier rounds.

---

# Fix round 3

## Changes (ChewBlockGoal)
- No re-planning mid-jump:
  - While `stairStep` is set, tick() never runs findBlocking again and never clears the plan.
  - `stairStep` is cleared only when (a) the dog is on the ground in the step's X/Z column with feet Y at or above the step, (b) the dog is on the ground and the target is within 1 block of height (the stair no longer matters), or (c) the goal stops, which includes the 40-tick idle timeout.
  - Searches only run while the dog is on the ground (tick() and canUse()).
- Stuck back-off: if the goal stops because of the idle timeout, canUse is held off for 100 ticks (`STUCK_COOLDOWN`); otherwise the cooldown is 0. stop() always clears the stair plan. The next canUse re-plans from the ground, so a stale step is never kept.
- Floor check: one rule for both directions. A step cell is only chosen if the block under it is solid (`isSolid(step.below())`). Going up, that block is the kept `front` block. Going down, it is `front.below().below()`, which guarantees a drop of 1 block at most. Directions that fail are skipped; if all four fail, it returns null.
- Jump is requested only when the dog is on the ground and the step is above its feet Y.

## Compile
`JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew compileJava` -> exit 0 (only the known deprecation note).

## Unverified at runtime
- Whether the jump plus `setWantedPosition` reliably puts the dog on the step in a 1-wide tunnel, and whether reaching it is detected (on the ground, in the step column).
- The 100-tick back-off and recovery after getting stuck.
- Down-stairs safety when the cell under the step is a non-full block (for example slabs or fluids count as solid or not depending on their collision shape).
- Everything listed in the earlier rounds.

## Round 4 fix: idleTicks reset on stair step

- Change: in `ChewBlockGoal.tick()`, added `if (reached) idleTicks = 0;` before the stairStep-clearing branch, so reaching a stair step counts as progress and no longer feeds the 40-tick idle timeout / 100-tick back-off.
- Other progress paths audited: chewing and approaching a targeted block both pass through the existing `idleTicks = 0` (runs every tick while `current != null`), so chewing and moving toward a new targeted cell are covered. The dy-within-1 stair clear is not treated as progress (on purpose: it fires once and is not movement).
- Compile: `./gradlew compileJava` BUILD SUCCESSFUL.
- Unverified at runtime: staircase climbing over many steps; free walking toward the target with no obstruction and no stair still increments idleTicks (unchanged, by design), so a long open walk ends the goal after 40 ticks, then the 100-tick back-off. Probably harmless since other goals handle chasing, but not tested.
