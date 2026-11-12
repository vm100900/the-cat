package com.thecat;

import com.thecat.block.ModBlocks;
import com.thecat.entity.HostileDogEntity;
import com.thecat.logic.ChewRules;
import net.minecraft.core.registries.BuiltInRegistries;
import com.thecat.entity.SpecialCatEntity;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.server.level.ServerLevel;

/**
 * Dog gametests. All use the Fabric built-in empty 8x8x8 structure (fabric-gametest-api-v1:empty);
 * each test lays its own stone floor at relative y = 0.
 */
public class DogGameTest {
	private static final BlockPos DOG = new BlockPos(2, 1, 4);
	private static final BlockPos CAT = new BlockPos(6, 1, 4);
	/** Documented slack on top of a chew time: target acquisition, the first search and walking (worst measured start 41). */
	static final int CHEW_START_SLACK = 200;

	/**
	 * Loads saved data into a dog spawned in this test without moving it. The tags have "Pos" removed, and a load with
	 * no Pos puts the entity at (0, 0, 0): far outside every test, where it would be rescued to whatever special cat
	 * of another (parallel) test is nearest the origin and bite it.
	 */
	private static void loadKeepingPosition(HostileDogEntity dog, CompoundTag tag) {
		Vec3 pos = dog.position();
		dog.load(TagValueInput.create(ProblemReporter.DISCARDING, dog.registryAccess(), tag));
		dog.snapTo(pos.x, pos.y, pos.z, dog.getYRot(), dog.getXRot());
		dog.setOldPosAndRot();
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) helper.setBlock(x, 0, z, Blocks.STONE);
		}
	}

	/** Seals the dog's 1x2 cell at DOG with walls and a roof of the given block (floor under it too). */
	private static void encloseDog(GameTestHelper helper, Block block) {
		int x = DOG.getX(), z = DOG.getZ();
		helper.setBlock(x, 0, z, block);
		for (int y = 1; y <= 2; y++) {
			helper.setBlock(x - 1, y, z, block);
			helper.setBlock(x + 1, y, z, block);
			helper.setBlock(x, y, z - 1, block);
			helper.setBlock(x, y, z + 1, block);
		}
		helper.setBlock(x, 3, z, block);
	}

	/**
	 * (a) part 1: a soft dirt wall between dog and cat is chewed through. Chewing dirt takes
	 * ChewRules.SOFT_TICKS (400); measured over 6 runs: chew starts at tick 20-21 (one run 41), the dirt
	 * breaks at tick 419-420 (that run 440). Budget = ChewRules.SOFT_TICKS + CHEW_START_SLACK (200: the worst measured
	 * start of 41 ticks plus about 160 ticks for target acquisition and walking under load), and the block must NOT
	 * be gone before SOFT_TICKS of chewing (proves the slow chew is really in effect).
	 */
	@GameTest(maxTicks = ChewRules.SOFT_TICKS + CHEW_START_SLACK)
	public void dogChewsDirtTowardCat(GameTestHelper helper) {
		floor(helper);
		encloseDog(helper, Blocks.DIRT);
		helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, DOG);
		BlockPos feet = DOG.east();
		BlockPos head = feet.above();
		long[] chewStart = {-1};
		helper.onEachTick(() -> {
			if (chewStart[0] < 0 && dog.getChewPos() != null) chewStart[0] = helper.getTick();
		});
		helper.succeedWhen(() -> {
			boolean open = helper.getBlockState(feet).isAir() || helper.getBlockState(head).isAir();
			helper.assertTrue(open, "dog has not chewed the dirt block between itself and the cat yet");
			long t = helper.getTick();
			TheCatMod.LOGGER.info("thecat-measure: dirt chew started at tick {}, dirt broke at tick {}", chewStart[0], t);
			helper.assertTrue(chewStart[0] >= 0 && t - chewStart[0] + 1 >= com.thecat.logic.ChewRules.SOFT_TICKS,
				"dirt broke faster than ChewRules.SOFT_TICKS");
		});
	}

	/**
	 * Dog pen dirt (ChewRules.PEN_DIRT_TICKS = 6000) is chewable but slow: the dog starts chewing it (a chew
	 * position on a pen block) and at tick 600, 1.5x the 400-tick dirt time plus the measured ~20-tick start
	 * delay of the dirt test, every pen block is still intact. The full 6000 ticks is not waited for.
	 */
	@GameTest(maxTicks = 620)
	public void dogChewsPenDirtSlowly(GameTestHelper helper) {
		helper.assertValueEqual(ChewRules.ticksToBreak(ChewRules.PEN_DIRT_ID), 6000, "pen dirt chew ticks");
		helper.assertValueEqual(ChewRules.ticksToBreak(BuiltInRegistries.BLOCK.getKey(ModBlocks.DOG_PEN_DIRT).toString()),
			ChewRules.PEN_DIRT_TICKS, "registered id maps to the pen dirt chew time");
		helper.assertTrue(600 < ChewRules.PEN_DIRT_TICKS && 600 > ChewRules.SOFT_TICKS + 41, "600 is past the dirt time, well short of pen dirt");
		helper.assertValueEqual(ChewRules.PEN_DIRT_TICKS + ChewRules.SOFT_TICKS, 6400, "starter breakout ticks");
		floor(helper);
		encloseDog(helper, ModBlocks.DOG_PEN_DIRT);
		helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, DOG);
		boolean[] chewedPen = {false};
		helper.onEachTick(() -> {
			BlockPos c = dog.getChewPos();
			if (c != null && helper.getLevel().getBlockState(c).is(ModBlocks.DOG_PEN_DIRT)) chewedPen[0] = true;
		});
		helper.runAtTickTime(600, () -> {
			int x = DOG.getX(), z = DOG.getZ();
			for (int y = 1; y <= 2; y++) {
				helper.assertBlockPresent(ModBlocks.DOG_PEN_DIRT, x - 1, y, z);
				helper.assertBlockPresent(ModBlocks.DOG_PEN_DIRT, x + 1, y, z);
				helper.assertBlockPresent(ModBlocks.DOG_PEN_DIRT, x, y, z - 1);
				helper.assertBlockPresent(ModBlocks.DOG_PEN_DIRT, x, y, z + 1);
			}
			helper.assertBlockPresent(ModBlocks.DOG_PEN_DIRT, x, 3, z);
			helper.assertTrue(chewedPen[0], "dog never started chewing a dog pen dirt block");
			helper.succeed();
		});
	}

	/**
	 * Dog pen dirt never drops an item: not when the dog breaks it (destroyBlock(pos, false), as ChewBlockGoal
	 * does), not via the loot path used for player breaks (Block.getDrops with a pickaxe-free tool and the
	 * dropping destroyBlock(pos, true)), and not via Block.dropResources. Vanilla dirt in the same spot does drop,
	 * proving the item check works.
	 */
	@GameTest(maxTicks = 20)
	public void dogPenDirtNeverDrops(GameTestHelper helper) {
		net.minecraft.server.level.ServerLevel level = helper.getLevel();
		BlockPos a = helper.absolutePos(new BlockPos(1, 1, 1));
		BlockPos b = helper.absolutePos(new BlockPos(3, 1, 1));
		BlockPos c = helper.absolutePos(new BlockPos(5, 1, 1));
		BlockPos d = helper.absolutePos(new BlockPos(5, 1, 5));
		floor(helper);
		helper.assertTrue(ModBlocks.DOG_PEN_DIRT.asItem() == Items.AIR, "dog pen dirt must have no block item");
		helper.assertTrue(BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.fromNamespaceAndPath("thecat", "dog_pen_dirt")).isEmpty(),
			"no item registered as thecat:dog_pen_dirt");
		helper.assertTrue(ModBlocks.DOG_PEN_DIRT.defaultBlockState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_SHOVEL), "not shovel-mineable");
		helper.assertValueEqual(ModBlocks.DOG_PEN_DIRT.defaultDestroyTime(), Blocks.DIRT.defaultDestroyTime(), "hardness like dirt");
		for (BlockPos p : new BlockPos[] {a, b, c}) level.setBlock(p, ModBlocks.DOG_PEN_DIRT.defaultBlockState(), 3);
		var state = ModBlocks.DOG_PEN_DIRT.defaultBlockState();
		helper.assertTrue(Block.getDrops(state, level, a, null).isEmpty(), "loot table gives drops");
		helper.assertTrue(Block.getDrops(state, level, a, null, null, new ItemStack(Items.IRON_SHOVEL)).isEmpty(),
			"loot table gives drops for a shovel");
		helper.assertTrue(level.destroyBlock(a, false), "dog-style break failed");
		helper.assertTrue(level.destroyBlock(b, true), "player-style dropping break failed");
		Block.dropResources(state, level, c);
		level.setBlock(c, Blocks.AIR.defaultBlockState(), 3);
		level.setBlock(d, Blocks.DIRT.defaultBlockState(), 3);
		level.destroyBlock(d, true); // control: vanilla dirt drops
		helper.runAfterDelay(2, () -> {
			net.minecraft.world.phys.AABB pen = net.minecraft.world.phys.AABB.encapsulatingFullBlocks(
				helper.absolutePos(new BlockPos(0, 0, 0)), helper.absolutePos(new BlockPos(7, 3, 3))).inflate(0.5);
			helper.assertValueEqual(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, pen).size(), 0,
				"items dropped by dog pen dirt");
			helper.assertTrue(level.getBlockState(a).isAir() && level.getBlockState(b).isAir(), "pen dirt not broken");
			net.minecraft.world.phys.AABB ctl = new net.minecraft.world.phys.AABB(d).inflate(1.5);
			helper.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, ctl).stream()
				.anyMatch(e -> e.getItem().is(Items.DIRT)), "control vanilla dirt did not drop");
			level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, ctl).forEach(e -> e.discard());
			helper.succeed();
		});
	}

	/**
	 * A dog sealed in a cell of an unchewable block: for the whole window after he first targets the cat he keeps the
	 * cat as target, his chew goal keeps meeting (and skipping) the immune blocks, he never accepts one as a chew
	 * block, and every block survives. Any acceptance would show as a chew position, at any chew speed.
	 */
	private static void assertImmuneCell(GameTestHelper helper, Block walls, Block head) {
		floor(helper);
		encloseDog(helper, walls);
		int x = DOG.getX(), z = DOG.getZ();
		helper.setBlock(x - 1, 2, z, head);
		helper.setBlock(x + 1, 2, z, head);
		helper.setBlock(x, 2, z - 1, head);
		helper.setBlock(x, 2, z + 1, head);
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, DOG);
		long[] targetedAt = {-1};
		int[] hitsAtStart = {0};
		boolean[] done = {false};
		helper.onEachTick(() -> {
			if (done[0]) return; // onEachTick still runs in the tick the test succeeds (its entities are then removed)
			if (targetedAt[0] < 0 && dog.getTarget() == cat) {
				targetedAt[0] = helper.getTick();
				hitsAtStart[0] = dog.getChewGoal().getImmuneHits();
			}
			if (targetedAt[0] >= 0) helper.assertTrue(dog.getTarget() == cat, "dog dropped the cat as target: " + dog.getTarget()
				+ " at " + helper.getTick() + " since " + targetedAt[0] + " cat alive=" + cat.isAlive() + " removed=" + cat.isRemoved()
				+ " dist=" + dog.distanceTo(cat) + " dog=" + dog.position() + " asleep=" + dog.isAsleep());
			helper.assertTrue(dog.getChewPos() == null, "dog accepted an immune block as chew block at " + dog.getChewPos());
		});
		helper.runAtTickTime(IMMUNE_WINDOW, () -> {
			helper.assertTrue(targetedAt[0] >= 0 && targetedAt[0] < IMMUNE_WINDOW / 4, "dog never targeted the cat: " + targetedAt[0]);
			helper.assertTrue(dog.getChewGoal().getImmuneHits() > hitsAtStart[0], "chew goal never tried the immune cell");
			for (int y = 1; y <= 2; y++) {
				Block b = y == 1 ? walls : head;
				helper.assertBlockPresent(b, x - 1, y, z);
				helper.assertBlockPresent(b, x + 1, y, z);
				helper.assertBlockPresent(b, x, y, z - 1);
				helper.assertBlockPresent(b, x, y, z + 1);
			}
			helper.assertBlockPresent(walls, x, 3, z);
			helper.assertTrue(dog.isAlive(), "dog died inside the cell");
			done[0] = true;
			helper.succeed();
		});
	}

	/** Window for the immune-cell tests: past the soft chew time, so even a soft-speed break would have happened. */
	static final int IMMUNE_WINDOW = ChewRules.SOFT_TICKS + 100;

	@GameTest(maxTicks = IMMUNE_WINDOW + 20)
	public void dogCannotChewObsidian(GameTestHelper helper) { assertImmuneCell(helper, Blocks.OBSIDIAN, Blocks.OBSIDIAN); }

	@GameTest(maxTicks = IMMUNE_WINDOW + 20)
	public void dogCannotChewCryingObsidian(GameTestHelper helper) { assertImmuneCell(helper, Blocks.CRYING_OBSIDIAN, Blocks.CRYING_OBSIDIAN); }

	@GameTest(maxTicks = IMMUNE_WINDOW + 20)
	public void dogCannotChewBedrock(GameTestHelper helper) { assertImmuneCell(helper, Blocks.BEDROCK, Blocks.BEDROCK); }

	@GameTest(maxTicks = IMMUNE_WINDOW + 20)
	public void dogCannotChewReinforcedDeepslate(GameTestHelper helper) { assertImmuneCell(helper, Blocks.REINFORCED_DEEPSLATE, Blocks.REINFORCED_DEEPSLATE); }

	/** Barrier (unbreakable, destroy speed -1) at the feet and roof, end portal frames at head height: both survive. */
	@GameTest(maxTicks = IMMUNE_WINDOW + 20)
	public void dogCannotChewBarrierOrEndPortalFrame(GameTestHelper helper) {
		helper.assertTrue(Blocks.BARRIER.defaultBlockState().getDestroySpeed(helper.getLevel(), BlockPos.ZERO) < 0, "barrier is breakable");
		assertImmuneCell(helper, Blocks.BARRIER, Blocks.END_PORTAL_FRAME);
	}

	/**
	 * Pen dirt breaks exactly when its progress reaches ChewRules.PEN_DIRT_TICKS (6000), through the same chew step the
	 * goal calls once per tick: intact with progress 5999, broken at 6000, and it drops nothing. An immune block takes
	 * no progress at all.
	 */
	@GameTest(maxTicks = 20)
	public void penDirtBreaksExactlyAtItsChewTime(GameTestHelper helper) {
		floor(helper);
		BlockPos rel = new BlockPos(4, 1, 4);
		helper.setBlock(rel, ModBlocks.DOG_PEN_DIRT);
		BlockPos pen = helper.absolutePos(rel);
		HostileDogEntity dog = helper.spawnWithNoFreeWill(TheCatMod.HOSTILE_DOG, new BlockPos(2, 1, 4));
		for (int i = 1; i < ChewRules.PEN_DIRT_TICKS; i++)
			helper.assertFalse(dog.chewStep(pen), "pen dirt broke early at " + i);
		helper.assertBlockPresent(ModBlocks.DOG_PEN_DIRT, rel);
		helper.assertValueEqual(dog.getChewProgressAt(pen), ChewRules.PEN_DIRT_TICKS - 1, "progress before the last tick");
		helper.assertTrue(dog.chewStep(pen), "pen dirt did not break at " + ChewRules.PEN_DIRT_TICKS);
		helper.assertTrue(helper.getBlockState(rel).isAir(), "pen dirt still there");
		helper.assertValueEqual(dog.getRememberedChewBlocks(), 0, "broken block still remembered");
		BlockPos obs = helper.absolutePos(new BlockPos(5, 1, 6));
		helper.setBlock(new BlockPos(5, 1, 6), Blocks.OBSIDIAN);
		for (int i = 0; i < 10; i++) helper.assertFalse(dog.chewStep(obs), "obsidian broke");
		helper.assertValueEqual(dog.getChewProgressAt(obs), 0, "progress on obsidian");
		helper.runAfterDelay(2, () -> {
			helper.assertValueEqual(helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
				new net.minecraft.world.phys.AABB(pen).inflate(2)).size(), 0, "pen dirt dropped items");
			helper.succeed();
		});
	}

	/**
	 * Chew progress is kept forever while the block is unchanged: the dog chews a dirt wall, is put to sleep midway
	 * (the goal stops), keeps the progress while asleep, resumes after waking, and the block breaks when the two parts
	 * add up to ChewRules.SOFT_TICKS. Progress on that block never goes down.
	 */
	@GameTest(maxTicks = ChewRules.SOFT_TICKS * 2 + CHEW_START_SLACK + 200)
	public void chewProgressSurvivesAnInterruption(GameTestHelper helper) {
		floor(helper);
		encloseDog(helper, Blocks.DIRT);
		helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, DOG);
		BlockPos[] target = {null};
		int[] kept = {0}, last = {0};
		helper.onEachTick(() -> {
			if (target[0] == null) return;
			int v = dog.getChewProgressAt(target[0]);
			if (helper.getLevel().getBlockState(target[0]).isAir()) return;
			helper.assertTrue(v >= last[0], "progress went down: " + last[0] + " -> " + v);
			last[0] = v;
		});
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(dog.getChewProgress() >= ChewRules.SOFT_TICKS / 3, "not chewing yet"))
			.thenExecute(() -> {
				target[0] = dog.getChewPos();
				kept[0] = dog.getChewProgress();
				last[0] = kept[0];
				dog.sleep(60);
				helper.assertTrue(dog.getChewPos() == null, "sleeping dog still chewing");
				helper.assertValueEqual(dog.getChewProgressAt(target[0]), kept[0], "progress lost when the goal stopped");
			})
			.thenExecuteAfter(40, () -> {
				helper.assertTrue(dog.isAsleep(), "dog woke early");
				helper.assertValueEqual(dog.getChewProgressAt(target[0]), kept[0], "progress changed while asleep");
			})
			.thenWaitUntil(() -> helper.assertTrue(helper.getLevel().getBlockState(target[0]).isAir(), "block not broken yet"))
			.thenExecute(() -> {
				helper.assertTrue(kept[0] > 0 && kept[0] < ChewRules.SOFT_TICKS, "interrupted at " + kept[0]);
				// Progress never went down (checked every tick), so the second part resumed from kept; the last value
				// seen before the break is SOFT_TICKS - 1 (the breaking tick itself removes the block and its entry).
				helper.assertValueEqual(last[0], ChewRules.SOFT_TICKS - 1, "last progress before the break");
			})
			.thenSucceed();
	}

	/** The per-block chew memory survives a save and load (and the old one-position save keys are still read). */
	@GameTest(maxTicks = 20)
	public void chewMemorySurvivesSaveAndLoad(GameTestHelper helper) {
		floor(helper);
		BlockPos a = helper.absolutePos(new BlockPos(4, 1, 4)), b = helper.absolutePos(new BlockPos(5, 1, 6));
		helper.setBlock(new BlockPos(4, 1, 4), Blocks.DIRT);
		helper.setBlock(new BlockPos(5, 1, 6), Blocks.STONE);
		HostileDogEntity dog = helper.spawnWithNoFreeWill(TheCatMod.HOSTILE_DOG, new BlockPos(2, 1, 4));
		for (int i = 0; i < 123; i++) dog.chewStep(a);
		for (int i = 0; i < 45; i++) dog.chewStep(b);
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, dog.registryAccess());
		dog.saveWithoutId(out);
		CompoundTag tag = out.buildResult();
		tag.remove("UUID");
		tag.remove("Pos");
		HostileDogEntity loaded = helper.spawnWithNoFreeWill(TheCatMod.HOSTILE_DOG, new BlockPos(1, 1, 1));
		loadKeepingPosition(loaded, tag);
		helper.assertValueEqual(loaded.getChewProgressAt(a), 123, "dirt progress after reload");
		helper.assertValueEqual(loaded.getChewProgressAt(b), 45, "stone progress after reload");
		loaded.chewStep(a);
		helper.assertValueEqual(loaded.getChewProgressAt(a), 124, "resumed progress");
		CompoundTag old = tag.copy();
		old.remove("thecatChewMemory");
		old.putLong("chewPos", a.asLong());
		old.putInt("chewProgress", 77);
		loadKeepingPosition(loaded, old);
		helper.assertValueEqual(loaded.getChewProgressAt(a), 77, "old chewPos/chewProgress keys");
		helper.succeed();
	}

	/**
	 * ChewBlockGoal's idle timeout: with nothing to chew on the straight line to the cat the goal gives up after
	 * MAX_IDLE_TICKS (40) ticks and backs off for STUCK_COOLDOWN; ticks with a block to chew never count as idle.
	 */
	@GameTest(maxTicks = 20)
	public void chewGoalIdleTimeout(GameTestHelper helper) {
		floor(helper);
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(6, 1, 2));
		HostileDogEntity idle = helper.spawnWithNoFreeWill(TheCatMod.HOSTILE_DOG, new BlockPos(1, 1, 2));
		SpecialCatEntity cat2 = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(6, 1, 6));
		HostileDogEntity busy = helper.spawnWithNoFreeWill(TheCatMod.HOSTILE_DOG, new BlockPos(1, 1, 6));
		for (int y = 1; y <= 2; y++) helper.setBlock(3, y, 6, Blocks.DIRT);
		helper.runAfterDelay(5, () -> {
			idle.setTarget(cat);
			busy.setTarget(cat2);
			var g = idle.getChewGoal();
			g.start();
			for (int i = 1; i < com.thecat.goal.ChewBlockGoal.MAX_IDLE_TICKS; i++) {
				g.tick();
				helper.assertTrue(g.canContinueToUse(), "goal gave up after only " + i + " idle ticks");
			}
			g.tick();
			helper.assertFalse(g.canContinueToUse(), "goal still running after " + com.thecat.goal.ChewBlockGoal.MAX_IDLE_TICKS + " idle ticks");
			g.stop();
			helper.assertValueEqual(g.getCooldown(), com.thecat.goal.ChewBlockGoal.STUCK_COOLDOWN, "back-off after the idle timeout");
			var b = busy.getChewGoal();
			b.start();
			for (int i = 0; i < 100; i++) b.tick();
			helper.assertValueEqual(b.getIdleTicks(), 0, "ticks with a block in the way counted as idle");
			helper.assertTrue(b.canContinueToUse(), "goal with a block to chew timed out");
			b.stop();
			helper.succeed();
		});
	}

	/** Stuck inside blocks (isInWall) the dog is teleported to the special cat, with the rescue cooldown started. */
	@GameTest(maxTicks = 60)
	public void stuckDogIsRescuedToCat(GameTestHelper helper) {
		floor(helper);
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		HostileDogEntity dog = helper.spawnWithNoFreeWill(TheCatMod.HOSTILE_DOG, DOG);
		helper.runAfterDelay(2, () -> {
			helper.setBlock(DOG, Blocks.STONE);
			helper.setBlock(DOG.above(), Blocks.STONE);
		});
		helper.succeedWhen(() -> {
			helper.assertTrue(dog.distanceTo(cat) < 3.0F, "stuck dog not rescued to the cat: " + dog.distanceTo(cat));
			helper.assertTrue(dog.getRescueCooldown() > 0, "rescue cooldown not started");
		});
	}

	/**
	 * Rescue with no special cat in the level: the overworld falls back to the top of its own spawn column; the
	 * Nether has no spawn of its own, so a dog there is left where it is (never moved with overworld coordinates).
	 */
	@GameTest(maxTicks = 5)
	public void rescueWithoutCatUsesOwnLevelSpawn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos spawn = level.getRespawnData().pos();
		// Level.getHeight reads minY for an unloaded chunk; the spawn chunk is only loaded early in the run, and test
		// batches (one per test environment) run in no fixed order, so load the spawn column's chunk for this check
		level.getChunk(spawn.getX() >> 4, spawn.getZ() >> 4);
		int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
		helper.assertValueEqual(HostileDogEntity.spawnFallback(level), new Vec3(spawn.getX() + 0.5, top, spawn.getZ() + 0.5), "overworld fallback");
		ServerLevel nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
		helper.assertTrue(nether != null, "no nether level in the gametest server");
		helper.assertTrue(HostileDogEntity.spawnFallback(nether) == null, "nether fallback uses another dimension's spawn");
		HostileDogEntity dog = TheCatMod.HOSTILE_DOG.create(nether, net.minecraft.world.entity.EntitySpawnReason.EVENT);
		dog.snapTo(12345.5, 40, -12345.5, 0F, 0F);
		helper.assertTrue(nether.getEntities(TheCatMod.SPECIAL_CAT, c -> c.isAlive()).isEmpty(), "a special cat is in the nether");
		dog.rescue(nether);
		helper.assertValueEqual(dog.position(), new Vec3(12345.5, 40, -12345.5), "nether dog moved without a cat or spawn");
		helper.assertTrue(dog.getRescueCooldown() > 0, "cooldown not started (would retry every tick)");
		dog.discard();
		helper.succeed();
	}

	/**
	 * (b) A bone (real mobInteract path, mock player) puts the dog to sleep (sitting pose, no target, bone consumed);
	 * the cat's health stops dropping; a second bone refreshes the timer; with the sleep shortened through the
	 * public sleep(int) he wakes, the pose is cleared and he attacks again.
	 */
	@GameTest(maxTicks = 800)
	public void boneSendsDogToSleepThenHeWakesAndAttacks(GameTestHelper helper) {
		floor(helper);
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(4, 1, 4));
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, new BlockPos(2, 1, 4));
		float[] healthAtSleep = new float[1];
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE, 2));

		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(cat.getHealth() < cat.getMaxHealth(),
				"dog has not hurt the cat yet"))
			.thenExecute(() -> {
				helper.assertFalse(dog.isInSittingPose(), "dog sits before any bone");
				InteractionResult result = dog.mobInteract(player, InteractionHand.MAIN_HAND);
				helper.assertTrue(result.consumesAction(), "bone interaction was not consumed");
				helper.assertTrue(dog.isAsleep(), "bone did not put the dog to sleep");
				helper.assertTrue(dog.isInSittingPose(), "sleeping dog is not in the sitting pose");
				helper.assertValueEqual(dog.getSleepTicks(), HostileDogEntity.SLEEP_TICKS, "sleep ticks after bone");
				helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "bones left after feeding one");
				helper.assertFalse(dog.isTame(), "bone tamed the dog");
				healthAtSleep[0] = cat.getHealth();
			})
			.thenExecuteFor(100, () -> {
				helper.assertTrue(dog.isAsleep(), "dog woke up too early");
				helper.assertTrue(dog.isInSittingPose(), "sleeping dog stood up");
				helper.assertTrue(dog.getTarget() == null, "sleeping dog still has a target");
				helper.assertTrue(cat.getHealth() >= healthAtSleep[0], "cat health dropped while the dog slept");
			})
			.thenExecute(() -> {
				helper.assertTrue(dog.getSleepTicks() < HostileDogEntity.SLEEP_TICKS, "sleep timer is not counting down");
				dog.mobInteract(player, InteractionHand.MAIN_HAND);
				helper.assertValueEqual(dog.getSleepTicks(), HostileDogEntity.SLEEP_TICKS, "second bone did not refresh the sleep");
				helper.assertValueEqual(player.getMainHandItem().getCount(), 0, "second bone was not consumed");
				// Shorten the remaining sleep through the public API instead of waiting 1200 ticks.
				dog.sleep(20);
				healthAtSleep[0] = cat.getHealth();
			})
			.thenWaitUntil(() -> {
				helper.assertFalse(dog.isAsleep(), "sleep has not ended yet");
				helper.assertFalse(dog.isInSittingPose(), "dog is still in the sitting pose after waking");
				helper.assertTrue(dog.getTarget() == cat, "dog did not retarget the cat after waking");
				helper.assertTrue(cat.getHealth() < healthAtSleep[0], "dog has not attacked the cat again yet");
			})
			.thenSucceed();
	}

	/**
	 * A sleeping dog does not chew: a dirt wall between dog and cat stays intact (no chew position, no progress)
	 * for SOFT_TICKS + 150 ticks after a bone (well past the ~420 ticks an awake dog needs for dirt in
	 * dogChewsDirtTowardCat, and still inside the 1200-tick sleep).
	 */
	@GameTest(maxTicks = ChewRules.SOFT_TICKS + 250)
	public void sleepingDogDoesNotChew(GameTestHelper helper) {
		floor(helper);
		for (int z = 0; z < 8; z++) {
			for (int y = 1; y <= 3; y++) helper.setBlock(4, y, z, Blocks.DIRT);
		}
		helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, DOG);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE, 1));
		helper.startSequence()
			.thenExecute(() -> dog.mobInteract(player, InteractionHand.MAIN_HAND))
			.thenExecuteFor(ChewRules.SOFT_TICKS + 150, () -> {
				helper.assertTrue(dog.isAsleep(), "dog woke up");
				helper.assertTrue(dog.getChewPos() == null && dog.getChewProgress() == 0, "sleeping dog is chewing");
				for (int z = 0; z < 8; z++) {
					for (int y = 1; y <= 3; y++) {
						helper.assertTrue(helper.getBlockState(new BlockPos(4, y, z)).is(Blocks.DIRT), "dirt wall was chewed");
					}
				}
			})
			.thenSucceed();
	}

	/** A sleeping leashed dog does not hurt the holder; once awake he attacks the holder again (budget widened: one flaky run hit 302). */
	@GameTest(maxTicks = 500)
	public void sleepingLeashedDogDoesNotHurtHolder(GameTestHelper helper) {
		floor(helper);
		helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, DOG);
		Player holder = helper.makeMockPlayer(GameType.SURVIVAL);
		holder.snapTo(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
		holder.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE, 1));
		dog.setLeashedTo(holder, true);
		float start = holder.getHealth();
		helper.startSequence()
			.thenExecute(() -> dog.mobInteract(holder, InteractionHand.MAIN_HAND))
			.thenExecuteFor(100, () -> {
				helper.assertTrue(dog.isAsleep() && dog.isInSittingPose(), "leashed dog is not sleeping");
				helper.assertTrue(dog.getTarget() == null, "sleeping leashed dog targets someone");
				helper.assertValueEqual(holder.getHealth(), start, "holder health while the dog sleeps");
			})
			.thenExecute(() -> dog.sleep(10))
			.thenWaitUntil(() -> {
				helper.assertFalse(dog.isAsleep(), "dog still asleep");
				helper.assertTrue(holder.getHealth() < start, "awake leashed dog has not hurt the holder again");
			})
			.thenSucceed();
	}

	/**
	 * (d) The dog kills the cat: no special cat and no vanilla cat remain; exactly two bloodline cats appear
	 * (replaces catKilledByDogSplitsIntoTwoVanillaCats, which expected two vanilla cats). The dog then hunts them.
	 */
	@GameTest(environment = SkyblockGateGameTest.FORCED, maxTicks = 400) // bloodline cats are Skyblock-only
	public void catKilledByDogLeavesTwoBloodlineCatsThatTheDogHunts(GameTestHelper helper) {
		floor(helper);
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(4, 1, 4));
		cat.setHealth(1.0F);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, new BlockPos(2, 1, 4));
		helper.startSequence()
			.thenWaitUntil(() -> {
				helper.assertTrue(!cat.isAlive(), "special cat is still alive");
				helper.assertValueEqual(helper.getEntities(TheCatMod.SPECIAL_CAT).size(), 0, "special cats left");
				helper.assertValueEqual(helper.getEntities(net.minecraft.world.entity.EntityTypes.CAT).size(), 0, "vanilla cats spawned");
				helper.assertValueEqual(helper.getEntities(TheCatMod.BLOODLINE_CAT).size(), 2, "bloodline cats spawned");
			})
			.thenWaitUntil(() -> helper.assertTrue(dog.getTarget() instanceof com.thecat.entity.BloodlineCatEntity,
				"dog does not hunt a bloodline cat: " + dog.getTarget()))
			.thenExecute(() -> {
				// a free-willed awake dog left behind could wander next to a test of a later batch
				dog.discard();
				helper.getEntities(TheCatMod.BLOODLINE_CAT).forEach(net.minecraft.world.entity.Entity::discard);
			})
			.thenSucceed();
	}

	/**
	 * Leash: the dog can be leashed even while angry and targeting the cat; leashed, it targets and hurts
	 * the holder (plain mock player; the helper's in-level ServerPlayer always reports CREATIVE and is never a valid target) and stays near; when the leash is removed it drops the holder.
	 */
	@GameTest(maxTicks = 300)
	public void leashedDogAttacksHolderAndRecoversWhenLeashBreaks(GameTestHelper helper) {
		floor(helper);
		helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, DOG);
		Player holder = helper.makeMockPlayer(GameType.SURVIVAL);
		holder.snapTo(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
		dog.startPersistentAngerTimer();
		helper.assertTrue(dog.canBeLeashed(), "angry dog cannot be leashed");
		helper.assertTrue(dog.canHaveALeashAttachedTo(holder), "dog refuses a leash to the player");
		dog.setLeashedTo(holder, true);
		float start = holder.getHealth();

		helper.startSequence()
			.thenWaitUntil(() -> {
				helper.assertTrue(dog.isLeashed() && dog.getLeashHolder() == holder, "dog is no longer leashed to the holder");
				helper.assertTrue(dog.getTarget() == holder, "leashed dog is not targeting its holder");
				helper.assertTrue(holder.getHealth() < start, "leashed dog has not hurt its holder yet");
				helper.assertTrue(dog.distanceTo(holder) < 10.0F, "leashed dog wandered away from the holder");
			})
			.thenExecute(dog::dropLeash)
			.thenExecuteAfter(2, () -> {
				helper.assertFalse(dog.isLeashed(), "dog is still leashed");
				helper.assertTrue(dog.getTarget() != holder, "dog still targets its former holder");
				helper.assertTrue(dog.isAlive() && !dog.isTame(), "dog is not in a sane state after the leash broke");
				helper.assertTrue(dog.canBeLeashed(), "dog cannot be leashed again");
			})
			.thenSucceed();
	}

	/** The dog ignores every damage path: attacks, lava, fire, drowning, explosions, void, /kill, setHealth. */
	@GameTest(maxTicks = 60)
	public void dogIsImmortal(GameTestHelper helper) {
		floor(helper);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, DOG);
		net.minecraft.server.level.ServerLevel level = helper.getLevel();
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		float max = dog.getMaxHealth();
		var src = dog.damageSources();
		helper.assertFalse(dog.hurtServer(level, src.playerAttack(player), 1000F), "player damage accepted");
		helper.assertFalse(dog.hurtServer(level, src.lava(), 1000F), "lava damage accepted");
		helper.assertFalse(dog.hurtServer(level, src.inFire(), 1000F), "fire damage accepted");
		helper.assertFalse(dog.hurtServer(level, src.onFire(), 1000F), "burning damage accepted");
		helper.assertFalse(dog.hurtServer(level, src.drown(), 1000F), "drowning damage accepted");
		helper.assertFalse(dog.hurtServer(level, src.explosion(null, null), 1000F), "explosion damage accepted");
		helper.assertFalse(dog.hurtServer(level, src.fellOutOfWorld(), 1000F), "void damage accepted");
		helper.assertFalse(dog.hurtServer(level, src.genericKill(), Float.MAX_VALUE), "/kill damage accepted");
		dog.kill(level);
		dog.setHealth(0.0F);
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(dog.isAlive() && !dog.isRemoved(), "dog died or was removed");
			helper.assertValueEqual(dog.getHealth(), max, "dog health");
			helper.assertTrue(dog.isPersistenceRequired() && dog.requiresCustomPersistence()
				&& !dog.removeWhenFarAway(1.0E6), "dog can despawn");
			helper.succeed();
		});
	}

	/** Fallen below minY - 8 the dog is teleported back to the special cat and its fall distance cleared. */
	@GameTest(maxTicks = 100)
	public void dogBelowWorldIsRescuedToCat(GameTestHelper helper) {
		floor(helper);
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, DOG);
		helper.runAfterDelay(2, () -> dog.teleportTo(dog.getX(), helper.getLevel().getMinY() - 40, dog.getZ()));
		helper.runAfterDelay(6, () -> {
			helper.assertTrue(dog.isAlive() && !dog.isRemoved(), "dog was removed below the world");
			helper.assertTrue(dog.distanceTo(cat) < 3.0F, "dog was not rescued to the cat");
			helper.assertTrue(dog.fallDistance < 1.0, "fall distance not cleared");
			helper.assertTrue(dog.getRescueCooldown() > 0, "rescue cooldown not started");
			helper.succeed();
		});
	}

	/**
	 * A rescue never goes to a special cat that has itself fallen below the world (it would drop the dog straight back
	 * into the void): with a void cat directly under the dog (nearer in 3D) and the dog's own cat 4 blocks away on
	 * the floor, the rescue lands at the cat on the floor. rescue() is called directly so the void cat cannot be
	 * rescued first.
	 */
	@GameTest(maxTicks = 5)
	public void dogIsNotRescuedToACatInTheVoid(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		SpecialCatEntity voidCat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, DOG);
		HostileDogEntity dog = helper.spawnWithNoFreeWill(TheCatMod.HOSTILE_DOG, DOG);
		try {
			voidCat.teleportTo(voidCat.getX(), level.getMinY() - 20, voidCat.getZ());
			dog.teleportTo(dog.getX(), level.getMinY() - 40, dog.getZ());
			helper.assertTrue(dog.distanceToSqr(voidCat) < dog.distanceToSqr(cat), "setup: the void cat must be the nearest cat");
			dog.rescue(level);
			helper.assertTrue(dog.distanceTo(cat) < 1.0F, "dog was not rescued to the cat on the floor: " + dog.position());
		} finally {
			voidCat.discard();
		}
		helper.succeed();
	}

	/**
	 * The synced asleep flag (what the client renderer reads) follows the sleep: true after a bone through the
	 * real mobInteract path, false after waking; a fresh dog loaded from saved data with remaining sleepTicks
	 * reports it true straight away. (Server-side check of the synced value; the client render is not testable headlessly.)
	 */
	@GameTest(maxTicks = 200)
	public void syncedAsleepFlagFollowsSleepAndReload(GameTestHelper helper) {
		floor(helper);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, DOG);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE, 1));
		helper.assertFalse(dog.isAsleepSynced(), "synced asleep flag set before any bone");
		dog.mobInteract(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(dog.isAsleepSynced(), "synced asleep flag not set by the bone");

		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, dog.registryAccess());
		dog.saveWithoutId(out);
		CompoundTag tag = out.buildResult();
		HostileDogEntity loaded = helper.spawn(TheCatMod.HOSTILE_DOG, CAT);
		helper.assertFalse(loaded.isAsleepSynced(), "fresh dog starts asleep");
		tag.remove("UUID");
		tag.remove("Pos");
		loadKeepingPosition(loaded, tag);
		helper.assertTrue(loaded.getSleepTicks() > 0, "sleepTicks not restored");
		helper.assertTrue(loaded.isAsleepSynced(), "synced asleep flag not restored from saved sleepTicks");

		dog.sleep(5);
		helper.startSequence()
			.thenExecuteFor(2, () -> helper.assertTrue(dog.isAsleepSynced(), "flag cleared while still asleep"))
			.thenWaitUntil(() -> {
				helper.assertFalse(dog.isAsleep(), "dog still asleep");
				helper.assertFalse(dog.isAsleepSynced(), "synced asleep flag still set after waking");
			})
			.thenExecute(() -> {
				dog.sleep(100);
				helper.assertTrue(dog.isAsleepSynced(), "flag not set by sleep(int)");
				dog.sleep(0);
				helper.assertFalse(dog.isAsleepSynced(), "flag not cleared by sleep(0)");
			})
			.thenSucceed();
	}

	/** The sleeping dog's server tick sends the registered thecat:sleep_z particle every 20 ticks; none while awake. */
	@GameTest(maxTicks = 100)
	public void sleepingDogSendsSleepZParticles(GameTestHelper helper) {
		floor(helper);
		helper.assertTrue(BuiltInRegistries.PARTICLE_TYPE.getKey(TheCatMod.SLEEP_Z) != null
			&& "thecat:sleep_z".equals(BuiltInRegistries.PARTICLE_TYPE.getKey(TheCatMod.SLEEP_Z).toString()), "sleep_z not registered");
		HostileDogEntity awake = helper.spawn(TheCatMod.HOSTILE_DOG, CAT);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, DOG);
		dog.sleep(1000);
		helper.runAfterDelay(61, () -> {
			helper.assertTrue(dog.getSleepZSent() >= 3 && dog.getSleepZSent() <= 4, "expected 3-4 Z sends in 61 ticks, got " + dog.getSleepZSent());
			helper.assertValueEqual(awake.getSleepZSent(), 0, "awake dog Z sends");
			helper.succeed();
		});
	}

	/** Saves from before the calm -> sleep rename stored "calmTicks"; loading them still puts the dog to sleep. Only sleepTicks is written. */
	@GameTest(maxTicks = 20)
	public void oldCalmTicksKeyIsRead(GameTestHelper helper) {
		floor(helper);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, DOG);
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, dog.registryAccess());
		dog.saveWithoutId(out);
		CompoundTag tag = out.buildResult();
		tag.remove("sleepTicks");
		tag.remove("UUID");
		tag.remove("Pos");
		tag.putInt("calmTicks", 321);
		HostileDogEntity loaded = helper.spawn(TheCatMod.HOSTILE_DOG, CAT);
		loadKeepingPosition(loaded, tag);
		helper.assertValueEqual(loaded.getSleepTicks(), 321, "sleepTicks from calmTicks");
		helper.assertTrue(loaded.isAsleepSynced(), "asleep flag from calmTicks");
		TagValueOutput out2 = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, loaded.registryAccess());
		loaded.saveWithoutId(out2);
		CompoundTag saved = out2.buildResult();
		helper.assertTrue(saved.contains("sleepTicks") && !saved.contains("calmTicks"), "must write only sleepTicks");
		// sleepTicks wins when both are present.
		tag.putInt("sleepTicks", 7);
		loadKeepingPosition(loaded, tag);
		helper.assertValueEqual(loaded.getSleepTicks(), 7, "sleepTicks preferred over calmTicks");
		helper.succeed();
	}
}
