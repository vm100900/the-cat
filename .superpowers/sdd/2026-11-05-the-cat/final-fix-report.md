# Final fix wave: hostile cat vs owner, dog leash

I checked every vanilla API below with `javap -c` on the 26.3 merged jar
(`.gradle/loom-cache/minecraftMaven/net/minecraft/minecraft-merged-1b0498e74c/26.3/...jar`).
The earlier line-of-sight fix in HostileDogEntity is unchanged.

## Finding 1: hostile cat never attacked its owner

Vanilla 26.3 behaviour I verified:
- `Entity.isAlliedTo(Entity)` is final. It calls `considersEntityAsAlly` in both directions.
- `TamableAnimal.considersEntityAsAlly(Entity)` returns true when the cat is tame and the entity is `getRootOwner()`.
- `TargetingConditions.test(ServerLevel, LivingEntity, LivingEntity)` rejects a combat target when `!attacker.canAttack(target) || attacker.isAlliedTo(target)`.
- `TamableAnimal.canAttack(LivingEntity)` is `!isOwnedBy(target) && super.canAttack(target)`. `LivingEntity.canAttack` is: a Player in PEACEFUL is false, otherwise `target.canBeSeenAsEnemy()`.
- `TamableAnimal.wantsToAttack` returns true. Cat does not override it, so it is not a blocker.
- `Cat.registerGoals` adds `SitWhenOrderedToGoal`. Its `canUse` checks `isOrderedToSit()`, and `Cat.mobInteract` toggles `setOrderedToSit` when the owner uses an empty hand.

Root cause: because of the alliance check and the owner check in `canAttack`, the targeting conditions always rejected the owner. A cat that had been ordered to sit also stayed sitting.

Changes:
- New pure helper `src/main/java/com/thecat/logic/CatHostilityRules.java` with `ownerIsEnemy(hostile, isOwner)` and `maySit(hostile)`. It has a unit test, `CatHostilityRulesTest` (2 tests).
- `SpecialCatEntity`:
  - Override `considersEntityAsAlly`. While the cat is hostile, the owner falls back to the plain team check `isAlliedTo(entity.getTeam())`, which is Entity's default.
  - Override `canAttack`. While the cat is hostile, the owner uses LivingEntity's rule (no attack in peaceful, otherwise `canBeSeenAsEnemy`).
  - In `tick`, while the cat is hostile it clears `setOrderedToSit(false)`, `setInSittingPose(false)` and `setLying(false)`.
  - In `mobInteract`, non-food interactions return PASS while the cat is hostile, so sit orders are ignored. Feeding still works.
  - When the cat calms down, `isHostileToday()` turns false, so the alliance and owner protection come back. The existing `updateHostileGoals(false)` removes the goals and clears the target, and sitting works again.

## Finding 2: dog leash

Vanilla 26.3 behaviour I verified:
- `Wolf.canBeLeashed()` is `!isAngry() && super.canBeLeashed()`.
- `Mob.canBeLeashed()` only refuses `Enemy` mobs.
- `Leashable.canHaveALeashAttachedTo` needs `canBeLeashed()`.
- Neither path checks whether the animal is tame.

Root cause: an angry dog (persistent anger from `HurtByTargetGoal`) could not be leashed.

Changes in `HostileDogEntity`:
- `canBeLeashed()` now always returns true.
- `onLeashRemoved()` now clears a Player target. `TargetGoal.stop` also clears it, so this is a second safeguard. After the leash comes off, the dog goes back to hunting the cat.

## Tests

New gametests:
- `CatGameTest.hostileCatDropsOwnerAllianceAndCalmRestoresIt` (calm, then hostile, then calm). It checks: allied with the owner, `canAttack`, `TargetingConditions.forCombat().ignoreLineOfSight().test`, the sit order being cleared and refused, and after calming: no target, allied again, can sit again.
- `CatGameTest.hostileCatAttacksItsOwner`: a sitting, hostile cat stands up, and its melee goal really lowers the owner's health.
- `DogGameTest.leashedDogAttacksHolderAndRecoversWhenLeashBreaks`: an angry dog that is also targeting the cat can still be leashed. While leashed it stays leashed and nearby, targets the holder and hurts them. After `dropLeash` it is unleashed, no longer targets the holder, is alive and untamed, and can be leashed again.

Results:
- `JAVA_HOME=.../openjdk@25 ./gradlew runGameTest`, run 3 times: "All 11 required tests passed" each time (8 existing + 3 new).
- `./gradlew test --rerun-tasks`: BUILD SUCCESSFUL, 24 tests, 0 failures.

## Testing limits (need a client or a real player)

- `GameTestHelper.makeMockServerPlayerInLevel()` returns a ServerPlayer whose `gameMode()` is hard-coded to CREATIVE (see `GameTestHelper$3`). Mobs can never target it. I tried it first and both end-to-end tests failed for exactly this reason.
- The plain `makeMockPlayer` is not in `level.players()`, so the cat's `NearestAttackableTargetGoal<Player>` cannot find it. The gametest therefore hands the owner to the cat as its target. That the goal would accept the owner is shown only indirectly, by testing the same `TargetingConditions` path.
- Leashing through a real lead-item interaction, leash physics or snapping at distance against a real player, and the cat finding its owner on its own still need a manual check in the client.
