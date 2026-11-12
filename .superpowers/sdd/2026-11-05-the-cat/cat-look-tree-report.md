# Cat look and real spruce tree report

## Verified 26.3 APIs (javap on the loom-cache merged 26.3 jar)
- Scale: `net.minecraft.world.entity.ai.attributes.Attributes.SCALE` (Holder<Attribute>); vanilla `LivingEntity#getScale` reads it, so the hitbox grows too and it syncs to clients.
- Collar: `Cat#setCollarColor` is private; set through `Entity#setComponent(DataComponents.CAT_COLLAR, DyeColor.YELLOW)`, read with `Cat#getCollarColor()`. Vanilla Cat save data persists the collar.
- Name: `Entity#setCustomName(Component)`, `Entity#setCustomNameVisible(boolean)` (vanilla-persisted).
- Particles: `ParticleTypes.END_ROD`, `ANGRY_VILLAGER`, `SMOKE`; `ServerLevel#sendParticles(T, x, y, z, count, dx, dy, dz, speed)`.
- Tree: in 26.3 configured features are merged into `Feature` (registry `Registries.FEATURE`, abstract `Feature#place(WorldGenLevel, ChunkGenerator, RandomSource, BlockPos)` returning boolean). Key `net.minecraft.data.worldgen.features.TreeFeatures.SPRUCE` (`minecraft:spruce`; MEGA_SPRUCE is a separate key). Sapling route exists (`SaplingBlock#advanceTree`, `TreeGrower.SPRUCE#growTree`) but was not used: the feature route is single-trunk only and returns a reliable success boolean.

## Change A (cat look)
- `SCALE_FACTOR = 1.25` added to the attribute supplier; `applyLook()` (called by the starter build and every server tick) re-applies scale base, yellow collar, name "The Cat" if missing, and name visibility. This fixes cats from old saves (stored scale 1.0, red collar, no name). Renaming with a name tag is allowed (vanilla); a removed name is restored. Dyeing the collar is undone on the next tick.
- Aura: `com.thecat.logic.CatAura` (Kind CALM/HOSTILE/STARVING, `choose(hostile, starving)`, hostile > starving > calm, every 10 ticks, 3 particles). Entity maps CALM->END_ROD, STARVING->SMOKE, HOSTILE->ANGRY_VILLAGER.
- Teleport-back, damage rules and dog/cat gametests unaffected (all green).
- TheCatClient unchanged (vanilla CatRenderer already renders scale, collar and name).

## Change B (tree)
- Position kept at x -7, z -3 from the origin (trunk base y sy+1): spruce crown radius <= 3 gives x -10..-4, z -6..0, inside the island, far from the dog pen (x 4..6) and >= 3 columns from player/cat/chest. Unit test checks the whole bounded box (trunk +-4, y 1..14).
- `StarterKitHandler.growTree`: up to 8 seeds from `StarterLayout.treeSeeds(worldSeed)` (SplitMix of world seed and origin; deterministic, distinct); logs an error and continues if all fail. Vanilla flags used by the feature. Vanilla growth turns the grass under the trunk to dirt; it is restored to grass. Persistent pass: every spruce leaf in the box is set `PERSISTENT=true` (BULK_FLAGS).
- Gametest results (logs / leaves): run 1 void 6/33, surface 7/58; run 2 void 6/33, surface 5/29; run 3 void 7/103, surface 7/54. All logs/leaves within the island footprint and tree box, off the dog pen and special cells, leaves persistent.

## Files changed
- src/main/java/com/thecat/entity/SpecialCatEntity.java, src/main/java/com/thecat/logic/CatAura.java (new), src/main/java/com/thecat/logic/StarterLayout.java, src/main/java/com/thecat/event/StarterKitHandler.java
- src/test/java/com/thecat/logic/CatAuraTest.java (new), src/test/java/com/thecat/logic/StarterTreeTest.java (rewritten)
- src/gametest/java/com/thecat/CatGameTest.java (+catLooksSpecialAndAuraFollowsState), src/gametest/java/com/thecat/StarterGameTest.java (tree assertions replaced by assertRealSpruce, +surfaceBuildGrowsRealSpruce)
- docs spec first-spawn section, plan global constraints line. GuideBook unchanged (still says "a spruce tree", accurate).

## Removed tests (only for the hand-built tree)
StarterTreeTest: trunkIsContiguousUprightFromYOneWithConstantHeight, leafCountMatchesLayersAndIsDistinct, noLeafOverlapsTrunkDogPlayerCatChestAndAllInsideIsland, keepsClearanceOfTwoFromThingsAndIslandEdge, coneTapersToSingleTopLeafAboveTheTrunk, leafDistancesAreConsistentWithLogs. Replaced by trunkStandsOnIslandGrassAtFixedOffset, treeBoxInsideIslandAndClearOfDogPenPlayerCatChest, treeSeedsAreDeterministicAndDistinct, treeSeedsDependOnWorldSeedAndOrigin. The fixed 7-log/129-leaf gametest assertions were replaced by the real-spruce checks.

## Tests
`JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks`, run 3 times: BUILD SUCCESSFUL, 59 unit tests (0 failures; -6 tree +4 tree +2 aura), 20 gametests passed (18 baseline + 2 new).

## Not verifiable without a client
How big the cat looks, the collar shade (yellow as "gold"), the name tag rendering, how the particles look, and the visual shape of the grown spruce.
