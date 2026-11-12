# Task 7 report: Sleep prize and starter kit

Status: DONE_WITH_CONCERNS (compiles; nothing run, per user instruction)

## Real 26.3 / Fabric API names used (checked with javap against the Loom merged jar and Fabric API jars)
- Wake event: `EntitySleepEvents.STOP_SLEEPING` -> `onStopSleeping(LivingEntity, BlockPos)` (fabric-entity-events-v1). It fires at the start of `Player#stopSleepInBed`, before `sleepCounter` is reset (bytecode checked), so `Player#isSleepingLongEnough()` is used to tell a full sleep from leaving the bed early.
- Join event: `ServerPlayConnectionEvents.JOIN` -> `onPlayReady(ServerGamePacketListenerImpl, PacketSender, MinecraftServer)`; player via `handler.getPlayer()`.
- Persistent per-player flag: Fabric data attachment `AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).copyOnDeath().buildAndRegister(thecat:thecat_started)`; `getAttached`/`setAttached`.
- Surface: `Level#getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)`, `getMinY()`, `getMaxY()`; spawn from `ServerLevel#getRespawnData().pos()` on `server.overworld()`.
- Blocks: `Level#setBlock(BlockPos, BlockState, 3)`, `Blocks.DIRT/AIR/CHEST`, `getBlockEntity` -> `ChestBlockEntity#setItem(int, ItemStack)`, `setChanged()`.
- Entities: `EntityType#create(Level, EntitySpawnReason.EVENT)`, `snapTo`, `TamableAnimal#tame(Player)`, `addFreshEntity`; player `ServerPlayer#teleportTo(ServerLevel, x, y, z, Set<Relative>, yRot, xRot, boolean)`.
- Prize: `BuiltInRegistries.ITEM.getOptional(Identifier)`, `Block.popResource(Level, BlockPos, ItemStack)`, bed facing via `BlockStateProperties.HORIZONTAL_FACING`.
- `Level#getRandom()` returns `RandomSource`, which is NOT a `java.util.random.RandomGenerator`; a small adapter (`SleepPrizeHandler.asGenerator`) delegates nextLong/nextDouble.
- JSON: Gson (`JsonParser`) bundled with Minecraft.

## Files
- Created `src/main/java/com/thecat/logic/StarterLayout.java`: pure-Java geometry (no MC imports). Surface pos (sx, sy, sz): cube x sx-2..sx+2, y sy..sy+4, z sz-2..sz+2; interior 3x3x3 centred at (sx, sy+2, sz). Player (sx, sy+1, sz), cat (sx-1, sy+1, sz+1), chest (sx+1, sy+1, sz-1), all in the interior floor layer. Dog cell x sx+3..sx+5, y sy..sy+2, z sz-1..sz+1, flush against the +X wall (shares the x=sx+2/sx+3 face, no overlap with the cube); dog at centre (sx+4, sy+1, sz). Methods isCubeInterior/isInCube/isInDogCell are there for later unit tests.
- Created `src/main/java/com/thecat/event/SleepPrizeHandler.java`: pool loaded once at `register()` from classpath `/data/thecat/prize_pool.json`; malformed file, missing file, empty pool, weight <= 0, tier < 0 or unknown item id throws `IllegalStateException("thecat: malformed ...")` during mod init (fails loudly). On full-sleep wake: nearest alive cat owned by the player within 32 blocks (`isOwnedBy`); if `HungerLogic.canGivePrize(cat.isHostileToday())`, one `PrizeRoller.roll(pool, cat.getBond(), rng)`; item popped 2 blocks from the wake pos toward the bed foot (one block past the foot), or above the bed if that spot is not air or the block has no facing.
- Created `src/main/java/com/thecat/event/StarterKitHandler.java`: on join without the flag, builds the cube (overwrites everything in the 5x5x5 volume, interior forced to air), builds the dog cell, teleports player, spawns the tamed cat, places the chest (lava bucket, water bucket, fishing rod; one `nextDouble() < 0.5` roll adds 2 gravel + wooden hoe), spawns the dog, then sets the flag. Always uses the overworld.
- Modified `TheCatMod.java`: calls `SleepPrizeHandler.register()` and `StarterKitHandler.register()`.

## Safe spawn choice
World spawn x/z, y = MOTION_BLOCKING_NO_LEAVES heightmap (first free block above the top solid or fluid block, ignoring leaves), clamped into the build range. The cube floor sits on that y, so it rests on the terrain or on the water surface (never inside it); the whole cube volume is overwritten, so trees/plants/water there are cleared and the interior is guaranteed air.

## Compile
`JAVA_HOME=.../openjdk@25/... ./gradlew compileJava` -> success (only the pre-existing deprecation note).

## Deviations
- Prize only on a full sleep (`isSleepingLongEnough`), not when the player leaves the bed early; brief says "every sleep", interpreted as every completed sleep.
- Pool comes from the mod jar's classpath, not reloadable datapack resources (simpler; datapack overrides of this file are ignored).
- Dog cell is always on the +X side. Over water, the cube and dog cell float on the surface; water next to the cube is not removed.
- Starter kit runs in the overworld regardless of which dimension the player joins in.

## Unverified at runtime (check in the end-of-project test pass)
1. STOP_SLEEPING actually fires on morning wake and `isSleepingLongEnough()` is true at that moment (if false, prizes never drop).
2. Prize drop location is sensible (one block past the bed foot) and the item is visible; enchanted_book drops as a plain unenchanted book.
3. Hostile cat gives no prize; cat beyond 32 blocks or owned by someone else gives none.
4. Attachment flag persists across relog and server restart and death; rejoining spawns nothing.
5. JOIN fires after the player is fully placed so the teleport is not overridden by the vanilla spawn placement; teleport `boolean` argument behaviour.
6. Cube geometry in game: player, cat, chest in the interior; dog walled in beside the +X wall and chews out (see Task 6 concerns).
7. Chest contents appear (setItem on a freshly placed chest), ~50% get gravel and hoe.
8. `cat.tame(player)` results in a sitting-or-not tamed cat with owner set; the cat might sit by default.
9. Malformed prize_pool.json fails startup with a clear message.
10. Spawn chunk loaded at join (world spawn near player, should be).

---

# Fix round 1

## Changes
1. Enchanted book: `SleepPrizeHandler.enchantBook` picks one enchantment uniformly from `level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements()`, excluding `EnchantmentTags.CURSE` (treasure enchantments allowed). Level is uniform in `getMinLevel()..getMaxLevel()`, drawn with `level.getRandom()`. Applied with `EnchantmentHelper.updateEnchantments(stack, m -> m.set(holder, lvl))` (`ItemEnchantments.Mutable#set(Holder, int)`). For an enchanted book vanilla routes this to `DataComponents.STORED_ENCHANTMENTS`.
2. Starter flag: the build site is chosen first, then the flag is set before any block or entity work. `build(...)` is wrapped in try/catch(RuntimeException), which logs the position and player via the new `TheCatMod.LOGGER` (SLF4J), and the flag stays set. A null `create(...)`, a false `addFreshEntity` for the cat or dog, or a missing chest block entity each log an error. The chest is now placed before the entities spawn.
3. Water/lava: `StarterLayout.baseFootprint()` (pure Java) returns the cells one below the 5x5 cube floor and the 3x3 dog-cell floor (y = sy-1). Each of those cells is set to dirt if it is air or holds any fluid. Lava: `StarterLayout.spiralOffsets(16)` gives nearest-ring-first column offsets. The first column whose surface block (heightmap y-1) is not lava (`FluidTags.LAVA`) is used. If none is found within 16 blocks it builds at spawn anyway: a warning is logged and the dirt base replaces the lava under the footprint, though lava next to the build stays.
4. Optional: the cat search now also requires `distanceToSqr <= 32^2` (sphere).
- `TheCatMod.java`: added `LOGGER`.

## Compile
`./gradlew compileJava` (JDK 25) -> success, only the pre-existing deprecation note.

## Additional unverified at runtime
- The enchanted book shows a stored enchantment (not an applied one) and can be used in an anvil.
- Dirt base under the footprint over the ocean. The water around the cube and dog cell still flows next to the walls, and the dog may chew out into water.
- The lava spiral picks a sensible column. The surface check only looks at the single column at the cube centre, not the whole footprint.
- Error logging paths (build exception, null entities) were never exercised.
