# Dog sleep report

API (read from the 26.3 merged deobf jar with javap): `TamableAnimal.setInSittingPose(boolean)`, `isInSittingPose()`, `isOrderedToSit()`; `LivingEntity.isImmobile()` (protected, overridden); `ServerLevel.sendParticles(type,x,y,z,0,dx,dy,dz,speed)`.
Particle: `ParticleTypes.CLOUD` (gentle white puff). No Zzz-like particle exists. Count 0 with dy=1, speed 0.03 gives a slow upward drift; 1 or 2 per 20 ticks, spawned above the head.

Behaviour: `sleep(int)` clears target, navigation, chew, sets the sitting pose. tick() each sleeping tick: stop navigation, re-assert the pose, particles, wake at 0 (pose cleared unless `isOrderedToSit()`). `isImmobile()` returns true while asleep so no goal can move or jump him. Vanilla sit/follow goals are not registered in this dog (registerGoals is replaced), so nothing fights the pose. Immortality, rescue and leash code untouched.

Renames: `BONE_CALM_TICKS` -> `SLEEP_TICKS` (also in GuideBook), `isCalmed/isCalm` -> `isAsleep`, `getCalmTicks` -> `getSleepTicks`, `calm` -> `sleep`. NBT: writes `sleepTicks`, reads `sleepTicks` else old `calmTicks`. No pure helper under logic described only the dog state, so none renamed (CatAura/CatHostilityRules/DamageRules calm = cat mood, left alone).

Files: entity/HostileDogEntity.java, goal/ChewBlockGoal.java, entity/SpecialCatEntity.java, logic/GuideBook.java, test GuideBookTest.java, gametest DogGameTest.java and StarterGameTest.java, spec and plan docs.
Guide page: "A bone puts him to sleep for 60 s, then he wakes and hunts the cat again. ..." built from SLEEP_TICKS; limits and real-constants test kept (new asserts added to it).

Tests: boneCalmsDogThenItRevertsToAttacking replaced (renamed) by boneSendsDogToSleepThenHeWakesAndAttacks (stronger: pose, refresh, consumption, pose cleared). Added sleepingDogDoesNotChew and sleepingLeashedDogDoesNotHurtHolder. No tests removed. No new pure helper, so no new unit test files (GuideBookTest got 3 extra asserts).
Results: `./gradlew build --rerun-tasks` (JDK 25): BUILD SUCCESSFUL, 75 unit tests pass, 25 gametests pass (23 + 2 new).

Not verifiable without a client: how the sitting pose looks, whether particles are visible/readable, the sleeping dog being pushed by entities or the leash (physics may still nudge him; only walking is blocked).
