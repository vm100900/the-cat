# Task 5 report: Special cat entity

Status: DONE_WITH_CONCERNS

## Real 26.3 API names (checked with javap against the Loom merged jar .gradle/loom-cache/minecraftMaven/.../minecraft-merged-1b0498e74c-26.3.jar)
- Cat: `net.minecraft.world.entity.animal.feline.Cat(EntityType<? extends Cat>, Level)`, `Cat.createAttributes()`
- Wolf: `net.minecraft.world.entity.animal.wolf.Wolf(EntityType<? extends Wolf>, Level)`
- Damage hook: `LivingEntity#hurtServer(ServerLevel, DamageSource, float)`; `DamageSource#getEntity/getDirectEntity/is(ResourceKey)`; `DamageTypes.FELL_OUT_OF_WORLD`, `DamageTypes.STARVE`; `damageSources().starve()`
- Save/load: `addAdditionalSaveData(ValueOutput)` / `readAdditionalSaveData(ValueInput)`; `putInt/putLong`, `getIntOr/getLongOr`
- Interaction: `mobInteract(Player, InteractionHand)` returning `InteractionResult.SUCCESS`
- Death: `LivingEntity#die(DamageSource)`
- Day time: `Level#getDayTime` no longer exists. 26.3 uses world clocks; used `Level#getOverworldClockTime() / 24000`.
- Vanilla entity type constants moved: `EntityTypes.CAT` (not `EntityType.CAT`). `EntityType#create(Level, EntitySpawnReason)`, `Entity#snapTo(x,y,z,yRot,xRot)`.
- Teleport: `Entity#teleportTo(double,double,double)` (same dimension), `Entity#teleport(TeleportTransition)` with `new TeleportTransition(ServerLevel, Vec3 pos, Vec3 vel, float, float, TeleportTransition.DO_NOTHING)` (cross dimension), `resetFallDistance()`, `isInWall()`, `getMinY()`.
- Owner: `OwnableEntity#getOwner()` (default), `TamableAnimal#isOwnedBy`, `tame(Player)`.
- Goals: `GoalSelector#addGoal/removeGoal`, `NearestAttackableTargetGoal(Mob, Class, boolean, TargetingConditions.Selector)` (selector is `(LivingEntity, ServerLevel) -> boolean`), `MeleeAttackGoal(PathfinderMob, double, boolean)`.
- Registration: `EntityType.Builder.of(factory, MobCategory).sized().noLootTable().build(ResourceKey)`, `Registry.register(BuiltInRegistries.ENTITY_TYPE, ResourceKey, T)`, `ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(...))`, `FabricDefaultAttributeRegistry.register(type, AttributeSupplier.Builder)`.
- Client: `EntityRendererRegistry.register(type, CatRenderer::new)` (Fabric, marked deprecated but present and working at compile time).

## Files
Created:
- src/main/java/com/thecat/entity/SpecialCatEntity.java
- src/main/java/com/thecat/entity/HostileDogEntity.java (STUB: extends Wolf, constructor + `isCalmed()` returning false; not registered. Task 6 fills it in.)
- src/main/java/com/thecat/client/TheCatClient.java (reuses vanilla CatRenderer; without a renderer clients crash when the entity is visible)
- run/eula.txt, run/server.properties (dev run directory for smoke test; rcon enabled with password "test", dev only)
Modified:
- src/main/java/com/thecat/TheCatMod.java (SPECIAL_CAT `thecat:special_cat`, sized 0.6x0.7, noLootTable, attributes = Cat.createAttributes() + MAX_HEALTH 500)
- src/main/resources/fabric.mod.json (added `client` entrypoint)

## Behavior implemented
- Damage filter: DOG if attacker/direct entity is HostileDogEntity, VOID for FELL_OUT_OF_WORLD, STARVATION for STARVE, else OTHER; hit dropped when `!DamageRules.allows(kind, isHostileToday())`.
- Hunger bar: HungerBar.State persisted (hunger, drainTimer, starveTimer), ticked every server tick; damage applied via `damageSources().starve()` through the filter.
- Day roll: `HungerLogic.onDayStart` only when day number changes (guard field `lastSeenDay`, persisted so a reload does not re-roll the same day; the very first tick after spawn only records the day, no roll). Hostile goals added/removed on `HungerLogic.isHostile` transitions; target selector only matches the owner.
- Regen: 1 HP per 20 ticks when not starving and no uncalmed HostileDogEntity within 16 blocks.
- Teleport-back: below minY-8, in wall, owner in other dimension, or owner >64 blocks; 100-tick cooldown; resets fall distance.
- Feeding: items from data/thecat/food_tiers.json (loaded from classpath with Gson); bond += BondLogic.gain, hunger feed(HungerBar.feedAmount), lastFedDay = day, shrink 1.
- Death: super.die then two vanilla cats spawned at the spot; no loot table.

## Commands and output
- `JAVA_HOME=...openjdk@25... ./gradlew build` -> BUILD SUCCESSFUL; 7 test classes, 22 tests, 0 failures/errors.
- `./gradlew runServer` (flat world, rcon) -> "Loading 44 mods: thecat 0.1.0", "Done", no exceptions in log. Commands over rcon:
  - `summon thecat:special_cat` -> summoned; Health 500.0f.
  - Calm cat: `damage ... minecraft:lava`, `minecraft:out_of_world`, `minecraft:generic` -> "Target is invulnerable"; `/kill` printed "Killed" but the cat stayed alive at 500 HP.
  - `data merge {hunger:0}`, wait 5 s -> Health 495 (one 5 HP starvation hit), hunger 0.
  - `data merge {hostileUntilDay:999999L}` then generic 50 -> Health 450. At 1 HP a further hit killed it: special cat gone, `@e[type=minecraft:cat]` count 2.
  - Day roll with lastFedDay=-100 and `time add 24000` repeatedly: hostileUntilDay became day+1 on some days and stayed unchanged on others (one roll per day change observed; first run 6/6 hostile, second run mixed).

## NOT verified at runtime
- Anything needing a player (no client available): feeding via interaction, taming, hostile targeting/attacking of the owner, teleport-back to owner (including /tp ~ -200 ~), rendering with CatRenderer, regen pausing near a dog (dog not implemented yet).
- runClient (no display).

## Deviations / concerns
- Day number uses `getOverworldClockTime()/24000` (getDayTime removed in 26.3). In the second smoke run the day stopped advancing at 13 despite more `time add 24000`; looks like clock/command behavior, not investigated.
- Starvation uses vanilla `DamageTypes.STARVE` instead of a new custom damage type (would need a damage_type datapack JSON). Classification is still STARVATION.
- Feeding an untamed special cat with a food_tiers item also tames it to that player (so it has an owner for teleport/hostility); vanilla fish taming is bypassed for those items.
- No "one feeding per day" cap on feeding itself (brief Step 5 did not ask for one); feeding does not clear hostility (per spec).
- `/kill` reports success while the cat survives (filtered as out_of_world kill damage); cosmetic.
- Fabric EntityRendererRegistry is deprecated in this Fabric API version.
- Teleport-back on a missing/offline owner does nothing (falls in the void forever without dying, since VOID damage is ignored).

---

# Fix round 1

## Changes
1. Teleport-back robustness
   - Owner lookup through `server.getServer().getPlayerList().getPlayer(UUID)` using the owner UUID from `getOwnerReference().getUUID()` (new `getOwnerUuid()`, `findOnlineOwner()`), so owners in other dimensions are found. Rescue rule `needsRescue(owner)`: below minY-8, `isInWall()`, other dimension, or >64 blocks. Cross-dimension uses `teleport(TeleportTransition)` (vanilla copies saved data, so health/bond/hunger are kept). 100-tick cooldown, fall distance and velocity reset.
   - New `src/main/java/com/thecat/entity/SpecialCatTracker.java`, registered in TheCatMod via `ServerTickEvents.END_SERVER_TICK`. Every 100 server ticks (covers login, dimension change, and periodic cases with one hook): for each known cat (cat UUID -> owner UUID, dimension, chunk, updated from the cat's tick) whose owner is online: if loaded (`ServerLevel#getEntity(UUID)`), run `cat.rescueIfNeeded`; if not loaded, `ServerLevel#setChunkForced(x, z, true)` on its last chunk (only if not already force-loaded by something else) so the cat loads and is rescued next pass, then the chunk is unforced. If the cat is still missing after a forced pass, the record is dropped as stale. Records are in memory only (rebuilt as cats tick after a restart).
   - Owner offline (or no owner) and cat below the world: teleported to the overworld spawn (`server.overworld().getRespawnData().pos()`, +1 Y). Chose world spawn (simplest; last known owner position would need persistence).
2. lastFedDay starts as an UNSET sentinel; on the cat's first server tick it is set to the current day (`getOverworldClockTime()/24000`). Saved data without the key reads as UNSET then gets initialized; older saves that have the key keep their value. `isHostileToday()` treats UNSET as today.
3. `die()` guarded by a `deathHandled` flag: the two vanilla cats spawn only on the first call; tracker record removed on death.

## Commands and output
- `JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks` -> BUILD SUCCESSFUL; 7 test classes, 22 tests, 0 failures/errors.
- `./gradlew runServer` + rcon (existing flat world), after killing all special cats and vanilla cats:
  - summon new cat -> `lastFedDay` = 18L (overworld clock time / 24000 is 18 in this world, since earlier `time add` runs; note `time query day` reports the "minecraft:day" timeline at 1436 ticks, a different value from the clock source used), Health 500.0f.
  - calm: lava / out_of_world / generic -> "Target is invulnerable"; `/kill` -> cat still at 500.
  - hunger:0, wait 5 s -> Health 495.
  - hostileUntilDay:999999 -> generic 50 applied, Health 446 (495 - 50 = 445, plus 1 HP regen tick).
  - Health 1, generic 50 -> special cat gone; `execute if entity @e[type=minecraft:cat]` -> Count: 2 (exactly two vanilla cats).
  - Offline owner: summoned cat with `Owner:[I;1,2,3,4]` (no such player), `tp` to y -200 -> 6 s later Pos [0.5, -60.0, 0.5] (world spawn), Health 500, owner kept.
  - No exceptions in the server log.

## Still NOT verified (needs a real player/client)
- Rescue to an online owner (same dimension far away, other dimension, trapped), the tracker's force-load path for unloaded chunks, login/dimension-change rescue, feeding, hostile attacks on the owner, rendering.

## Concerns
- Tracker state is in memory only: after a server restart, a cat sitting in an unloaded chunk is unknown until its chunk loads once.
- The die guard was only observes "exactly two cats per death" in a single death; a double `die()` call was not forced directly.
- The day source (`getOverworldClockTime`) differs from what `/time query day` shows; it is consistent internally but worth checking in Task 7/8 with real day cycles.

---

# Fix round 2 (forced-chunk leak)

## Changes
- `SpecialCatTracker.forget(SpecialCatEntity)` (was `forget(UUID)`) now also releases any chunk the tracker forced for that cat (server taken from `cat.level().getServer()`). Called on death and before a cross-dimension teleport, so neither strands a chunk.
- Offline-owner branch and `level == null` branch now call `release(...)` before skipping/removing.
- New `onServerStopping(MinecraftServer)` registered via `ServerLifecycleEvents.SERVER_STOPPING`: releases every chunk in FORCED, then clears FORCED and CATS.
- Release only ever unforces chunks recorded in FORCED, and a chunk is recorded only when the tracker forced it itself (it skips chunks already in `getForceLoadedChunks()`), so chunks forced by anything else are never touched.
- Server-start cleanup of leftovers from a previous run: NOT implemented. FORCED lives only in memory, so after a crash (where SERVER_STOPPING does not run) the tracker cannot tell its own leftover forced chunks apart from ones forced by commands or other mods. Doing this safely would need the tracker's set saved in the level's saved data; I left it out. On a normal stop, nothing is left behind.

## Commands and output
- `JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks` -> BUILD SUCCESSFUL; 22 tests, 0 failures/errors.
- Server run 1 (rcon): `forceload remove all` (cleared the 0,0 chunk I forced manually in earlier smoke tests) -> `forceload query`: "No force loaded chunks were found in minecraft:overworld". Summoned a cat with an offline owner at spawn; with no player and no forced chunk the spawn chunk unloaded and the cat was no longer loaded 6 s later (so the planned "kill right after force" step found no entity). `forceload query` -> none. `stop` -> clean stop, no exceptions.
- Server run 2 (restart): `forceload query` -> "No force loaded chunks were found in minecraft:overworld". No exceptions.

## Honest limits
- The tracker only force-loads for an ONLINE owner, so without a real player the force -> release path (including "cat dies right after the force", "owner logs off after the force" and "stop while forced") was NOT exercised at runtime. The checks above only show that the mod does not leave forced chunks in the no-player case and that stop/restart is clean. The release paths were checked by reading the code, not by running them.
