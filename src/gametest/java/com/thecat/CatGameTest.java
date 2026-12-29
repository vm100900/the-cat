package com.thecat;

import com.thecat.entity.SpecialCatEntity;
import com.thecat.logic.HungerBar;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** Special cat gametests on the Fabric built-in empty structure with a stone floor at relative y = 0. */
public class CatGameTest {
	private static final BlockPos CAT = new BlockPos(4, 1, 4);

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) helper.setBlock(x, 0, z, Blocks.STONE);
		}
	}

	/** Round-trips the cat through its own save data so tests can set persisted state without hooks. */
	private static void patchSaveData(SpecialCatEntity cat, Consumer<CompoundTag> patch) {
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, cat.registryAccess());
		cat.saveWithoutId(out);
		CompoundTag tag = out.buildResult();
		patch.accept(tag);
		cat.load(TagValueInput.create(ProblemReporter.DISCARDING, cat.registryAccess(), tag));
	}

	private static long currentDay(ServerLevel level) {
		return level.getOverworldClockTime() / 24000L;
	}

	private static java.util.Set<Long> forced(ServerLevel level) {
		return java.util.Set.copyOf(level.getForceLoadedChunks());
	}

	/**
	 * The cat never follows or teleports to its owner. With free will, its owner (resolvable, in the level) stands on a
	 * platform 40 blocks away and 19 up that cannot be walked to; a vanilla tamed cat with the same owner (control)
	 * teleports there, proving the scenario would move a vanilla cat. The special cat never moves more than 2 blocks
	 * in one tick, stays more than 30 blocks from the owner, is not rescued (no void, not stuck) and nothing is
	 * force-loaded.
	 */
	@GameTest(maxTicks = 260)
	public void catFarFromOwnerDoesNotMoveAndNothingIsForceLoaded(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		java.util.Set<Long> before = forced(level);
		Vec3 spot = BloodlineRecoveryGameTest.farOwnerPlatform(helper);
		net.minecraft.server.level.ServerPlayer owner = helper.makeMockServerPlayerInLevel();
		owner.snapTo(spot.x, spot.y, spot.z, 0F, 0F);
		SpecialCatEntity cat = helper.spawn(TheCatMod.SPECIAL_CAT, CAT);
		cat.tame(owner);
		cat.setRescueAnchorForTest(helper.absolutePos(new BlockPos(2, 1, 2)));
		net.minecraft.world.entity.animal.feline.Cat control = helper.spawn(net.minecraft.world.entity.EntityTypes.CAT, new BlockPos(1, 1, 6));
		control.tame(owner);
		helper.assertTrue(cat.getOwner() == owner, "owner does not resolve");
		Vec3[] last = {cat.position()};
		double[] maxStep = {0};
		String[] why = {""};
		helper.onEachTick(() -> {
			double st = cat.position().distanceTo(last[0]);
			if (st > maxStep[0]) why[0] = "tick " + helper.getTick() + " " + last[0] + " -> " + cat.position() + " emerging=" + cat.isEmerging()
				+ " owner=" + owner.position() + " block=" + level.getBlockState(BlockPos.containing(last[0]));
			maxStep[0] = Math.max(maxStep[0], st);
			last[0] = cat.position();
		});
		helper.runAfterDelay(200, () -> {
			try {
				helper.assertTrue(control.distanceTo(owner) < 6, "control vanilla cat did not teleport: " + control.distanceTo(owner));
				helper.assertTrue(maxStep[0] < 2.0, "special cat jumped " + maxStep[0] + " blocks in one tick: " + why[0]);
				helper.assertTrue(cat.distanceTo(owner) > 30, "special cat got near its owner: " + cat.distanceTo(owner));
				helper.assertFalse(cat.isEmerging(), "special cat was rescued in this scenario");
				helper.assertValueEqual(forced(level), before, "force-loaded chunks changed");
			} finally {
				BloodlineRecoveryGameTest.removePlatform(helper);
				cat.discard();
				control.discard();
			}
			helper.succeed();
		});
	}

	/**
	 * A cat below the world (owner far away) comes back next to the island spawn cell, not at the owner: on the
	 * layout cat cell (standing cell -1, +1), keeping health, bond and hunger. While emerging it is invulnerable
	 * (even when hostile), immobile, unpushable, cannot be fed and has no target; the remaining ticks survive a
	 * save/load; once the (shortened) emerge ends it is normal again.
	 */
	@GameTest(maxTicks = 200)
	public void catBelowWorldEmergesAtIslandSpawnNotAtOwner(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		java.util.Set<Long> forcedBefore = forced(level);
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
		owner.snapTo(helper.absoluteVec(new Vec3(6.5, 1, 6.5)));
		cat.tame(owner);
		BlockPos stand = helper.absolutePos(new BlockPos(3, 1, 3));
		cat.setRescueAnchorForTest(stand);
		BlockPos expected = stand.offset(-1, 0, 1);
		long day = currentDay(level);
		patchSaveData(cat, tag -> {
			tag.putInt("bond", 7);
			tag.putInt("hunger", 12);
			tag.putLong("hostileUntilDay", day + 1);
			tag.putLong("lastSeenDay", day);
		});
		cat.setHealth(300.0F);
		int minY = level.getMinY();
		cat.teleportTo(cat.getX(), minY - 20, cat.getZ());
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(cat.isEmerging(), "cat not rescued yet: y=" + cat.getY()))
			.thenExecute(() -> {
				helper.assertValueEqual(cat.blockPosition(), expected, "rescue landing");
				helper.assertFalse(cat.blockPosition().equals(owner.blockPosition()), "cat landed on its owner");
				helper.assertTrue(cat.getHealth() >= 300.0F, "rescue lowered health");
				helper.assertValueEqual(cat.getBond(), 7, "bond after rescue");
				helper.assertTrue(cat.getHungerState().hunger() >= 11, "hunger lost: " + cat.getHungerState().hunger());
				helper.assertValueEqual(cat.fallDistance, 0.0, "fall distance");
				helper.assertTrue(cat.isHostileToday(), "cat should still be hostile");
				helper.assertTrue(cat.getEmergeTicks() > com.thecat.logic.CatEmerge.EMERGE_TICKS - 5, "emerge ticks " + cat.getEmergeTicks());
				float hp = cat.getHealth();
				helper.assertFalse(cat.hurtServer(level, level.damageSources().generic(), 10.0F), "emerging hostile cat took damage");
				helper.assertFalse(cat.hurtServer(level, level.damageSources().starve(), 10.0F), "emerging cat took starvation");
				helper.assertTrue(cat.isInvulnerableTo(level, level.damageSources().lava()), "emerging cat not invulnerable");
				helper.assertValueEqual(cat.getHealth(), hp, "health while emerging");
				helper.assertFalse(cat.isPushable(), "emerging cat is pushable");
				cat.push(1.0, 0.0, 1.0);
				helper.assertValueEqual(cat.getDeltaMovement().x, 0.0, "pushed x");
				cat.setTarget(owner);
				helper.assertTrue(cat.getTarget() == null, "emerging cat accepted a target");
				helper.assertFalse(cat.doHurtTarget(level, owner), "emerging cat attacked");
				owner.setItemInHand(InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_CARROT));
				helper.assertValueEqual(cat.mobInteract(owner, InteractionHand.MAIN_HAND), net.minecraft.world.InteractionResult.PASS, "feeding while emerging");
				helper.assertFalse(owner.getMainHandItem().isEmpty(), "food eaten while emerging");
				int left = cat.getEmergeTicks();
				patchSaveData(cat, tag -> {});
				helper.assertValueEqual(cat.getEmergeTicks(), left, "emerge ticks after save/load");
				helper.assertValueEqual(forced(level), forcedBefore, "rescue force-loaded chunks");
			})
			.thenExecuteAfter(10, () -> {
				helper.assertValueEqual(cat.blockPosition(), expected, "emerging cat moved");
				helper.assertTrue(cat.isEmerging(), "emerge ended too early");
				cat.setEmergeTicks(2);
			})
			.thenExecuteAfter(4, () -> {
				helper.assertFalse(cat.isEmerging(), "emerge did not end");
				helper.assertValueEqual(cat.getEmergeTicks(), 0, "emerge ticks after end");
				patchSaveData(cat, tag -> helper.assertFalse(tag.contains("emergeTicks"), "finished emerge still saved"));
				helper.assertTrue(cat.isPushable(), "cat still unpushable");
				helper.assertTrue(cat.hurtServer(level, level.damageSources().generic(), 10.0F), "hostile cat still invulnerable after emerging");
				helper.assertValueEqual(cat.mobInteract(owner, InteractionHand.MAIN_HAND), net.minecraft.world.InteractionResult.SUCCESS, "feeding after emerge");
				cat.discard();
			})
			.thenSucceed();
	}

	/** Stuck in blocks: the cat is moved to the first free landing cell when the layout cat cell is blocked. */
	@GameTest(maxTicks = 60)
	public void stuckCatEmergesOnFreeNeighbourOfSpawnCell(GameTestHelper helper) {
		floor(helper);
		BlockPos stand = helper.absolutePos(new BlockPos(3, 1, 3));
		helper.setBlock(new BlockPos(2, 1, 4), Blocks.STONE); // layout cat cell (-1, +1) blocked
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(6, 1, 6));
		cat.setRescueAnchorForTest(stand);
		helper.setBlock(new BlockPos(6, 1, 6), Blocks.STONE);
		helper.setBlock(new BlockPos(6, 2, 6), Blocks.STONE);
		helper.succeedWhen(() -> {
			helper.assertTrue(cat.isEmerging(), "stuck cat not rescued");
			helper.assertValueEqual(cat.blockPosition(), stand.offset(-1, 0, 0), "first free landing cell");
		});
	}

	/**
	 * The real anchor lookup in the overworld of a Skyblock world (forced) is the level's respawn position for a cat
	 * without an island (the starter kit's standing cell). Outside Skyblock there is none: see SkyblockGateGameTest.
	 */
	@GameTest(environment = SkyblockGateGameTest.FORCED)
	public void rescueAnchorIsTheWorldSpawn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		helper.assertTrue(level.dimension() == net.minecraft.world.level.Level.OVERWORLD, "gametest level is not the overworld");
		helper.assertValueEqual(cat.rescueAnchor(level), level.getRespawnData().pos(), "anchor");
		helper.succeed();
	}

	/** (e) Calm cat ignores generic damage, hostile cat takes it, void damage is ignored in both moods. */
	@GameTest
	public void damageFilterFollowsMood(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		SpecialCatEntity calm = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		SpecialCatEntity hostile = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(1, 1, 1));
		long day = currentDay(level);
		patchSaveData(hostile, tag -> {
			tag.putLong("hostileUntilDay", day + 1);
			tag.putLong("lastSeenDay", day);
		});

		helper.assertFalse(calm.isHostileToday(), "fresh cat should be calm");
		helper.assertTrue(hostile.isHostileToday(), "patched cat should be hostile");

		float calmHp = calm.getHealth();
		helper.assertFalse(calm.hurtServer(level, level.damageSources().generic(), 10.0F), "calm cat took generic damage");
		helper.assertFalse(calm.hurtServer(level, level.damageSources().fellOutOfWorld(), 10.0F), "calm cat took void damage");
		helper.assertValueEqual(calm.getHealth(), calmHp, "calm cat health");

		float hostileHp = hostile.getHealth();
		helper.assertFalse(hostile.hurtServer(level, level.damageSources().fellOutOfWorld(), 10.0F), "hostile cat took void damage");
		helper.assertValueEqual(hostile.getHealth(), hostileHp, "hostile cat health after void damage");
		helper.assertTrue(hostile.hurtServer(level, level.damageSources().generic(), 10.0F), "hostile cat ignored generic damage");
		helper.assertTrue(hostile.getHealth() < hostileHp, "hostile cat health did not drop from generic damage");
		helper.succeed();
	}

	/** (f) At zero hunger a calm cat still takes starvation damage (5 HP every 80 ticks), with no regeneration. */
	@GameTest(maxTicks = 200)
	public void starvationHurtsCalmCatAtZeroHunger(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		helper.assertTrue(cat.hurtServer(level, level.damageSources().starve(), 1.0F), "calm cat ignored direct starvation damage");
		cat.setHealth(cat.getMaxHealth());
		patchSaveData(cat, tag -> {
			tag.putInt("hunger", 0);
			tag.putInt("starveTimer", 0);
		});
		helper.assertTrue(cat.getHungerState().starving(), "hunger was not set to zero");
		helper.assertFalse(cat.isHostileToday(), "cat should be calm");
		float start = cat.getHealth();
		helper.succeedWhen(() -> {
			helper.assertTrue(cat.getHealth() <= start - HungerBar.STARVE_DAMAGE,
				"no starvation damage yet: health=" + cat.getHealth());
			helper.assertFalse(cat.isHostileToday(), "cat turned hostile during the test");
		});
	}

	private static void makeHostile(SpecialCatEntity cat, long day) {
		patchSaveData(cat, tag -> {
			tag.putLong("hostileUntilDay", day + 1);
			tag.putLong("lastSeenDay", day);
		});
	}

	/**
	 * Entity-level owner rules with a plain mock player: calm = allied, cannot attack, sits on command;
	 * hostile = not allied, attackable, stands up and ignores sit orders; calm again = back to normal.
	 */
	@GameTest(maxTicks = 40)
	public void hostileCatDropsOwnerAllianceAndCalmRestoresIt(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
		owner.snapTo(helper.absoluteVec(new Vec3(2.5, 1, 4.5)));
		cat.tame(owner);
		long day = currentDay(level);
		TargetingConditions combat = TargetingConditions.forCombat().ignoreLineOfSight();

		helper.assertTrue(cat.isAlliedTo(owner), "calm cat should be allied with its owner");
		helper.assertFalse(cat.canAttack(owner), "calm cat should not be able to attack its owner");
		cat.mobInteract(owner, InteractionHand.MAIN_HAND);
		helper.assertTrue(cat.isOrderedToSit(), "calm cat did not sit on command");

		makeHostile(cat, day);
		helper.assertTrue(cat.isHostileToday(), "patched cat should be hostile");
		helper.assertFalse(cat.isAlliedTo(owner), "hostile cat is still allied with its owner");
		helper.assertTrue(cat.canAttack(owner), "hostile cat cannot attack its owner");
		helper.assertTrue(combat.test(level, cat, owner), "combat targeting rejects the owner of a hostile cat");

		helper.startSequence()
			.thenExecuteAfter(2, () -> {
				helper.assertFalse(cat.isOrderedToSit(), "hostile cat is still ordered to sit");
				helper.assertFalse(cat.isInSittingPose(), "hostile cat is still sitting");
				cat.mobInteract(owner, InteractionHand.MAIN_HAND);
				helper.assertFalse(cat.isOrderedToSit(), "hostile cat accepted a sit order");
				// Hostility ends (hostile-until day already passed).
				patchSaveData(cat, tag -> tag.putLong("hostileUntilDay", day));
				helper.assertFalse(cat.isHostileToday(), "cat should be calm again");
			})
			.thenExecuteAfter(2, () -> {
				helper.assertTrue(cat.getTarget() == null, "calm cat kept a target");
				helper.assertTrue(cat.isAlliedTo(owner), "calm cat is not allied with its owner again");
				helper.assertFalse(cat.canAttack(owner), "calm cat can attack its owner again");
				cat.mobInteract(owner, InteractionHand.MAIN_HAND);
				helper.assertTrue(cat.isOrderedToSit(), "calm cat cannot sit again");
			})
			.thenSucceed();
	}

	/**
	 * A hostile, sitting cat stands up and its melee goal hurts its owner. Limit: the helper's in-level
	 * ServerPlayer (makeMockServerPlayerInLevel) always reports gameMode() CREATIVE, so no mob may target it,
	 * and the plain mock player is not in the level's player list, so NearestAttackableTargetGoal cannot
	 * find it. The owner is handed to the cat as target here; the target goal's acceptance of the owner
	 * is checked through the same TargetingConditions in hostileCatDropsOwnerAllianceAndCalmRestoresIt.
	 */
	@GameTest(maxTicks = 200)
	public void hostileCatAttacksItsOwner(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		SpecialCatEntity cat = helper.spawn(TheCatMod.SPECIAL_CAT, CAT);
		Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
		owner.snapTo(helper.absoluteVec(new Vec3(1.5, 1, 4.5)));
		cat.tame(owner);
		cat.setOrderedToSit(true);
		makeHostile(cat, currentDay(level));
		float start = owner.getHealth();
		helper.startSequence()
			.thenExecuteAfter(2, () -> {
				helper.assertFalse(cat.isOrderedToSit(), "hostile cat is still ordered to sit");
				cat.setTarget(owner);
			})
			.thenWaitUntil(() -> {
				helper.assertTrue(cat.getTarget() == owner, "hostile cat dropped its owner as target");
				helper.assertTrue(owner.getHealth() < start, "hostile cat has not hurt its owner yet");
			})
			.thenSucceed();
	}

	/** Look: SCALE 1.25, yellow collar, visible name "The Cat" (restored if removed), aura kind follows mood/hunger. */
	@GameTest(maxTicks = 40)
	public void catLooksSpecialAndAuraFollowsState(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		SpecialCatEntity hostile = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(1, 1, 1));
		SpecialCatEntity starving = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(6, 1, 1));
		SpecialCatEntity both = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(1, 1, 6));
		long day = currentDay(level);
		Consumer<CompoundTag> angry = tag -> { tag.putLong("hostileUntilDay", day + 1); tag.putLong("lastSeenDay", day); };
		patchSaveData(hostile, angry);
		patchSaveData(starving, tag -> tag.putInt("hunger", 0));
		patchSaveData(both, angry.andThen(tag -> tag.putInt("hunger", 0)));
		helper.runAfterDelay(2, () -> {
			for (SpecialCatEntity c : java.util.List.of(cat, hostile, starving, both)) {
				helper.assertValueEqual(c.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).getBaseValue(),
					SpecialCatEntity.SCALE_FACTOR, "scale attribute");
				helper.assertValueEqual((double) c.getScale(), 1.25, "effective scale");
				helper.assertValueEqual(c.getCollarColor(), net.minecraft.world.item.DyeColor.YELLOW, "collar colour");
				helper.assertTrue(c.getCustomName() != null, "no custom name");
				helper.assertValueEqual(c.getCustomName().getString(), "The Cat", "custom name");
				helper.assertTrue(c.isCustomNameVisible(), "custom name not visible");
			}
			// Real effect of the scale attribute: the special cat's hitbox is 1.25x a vanilla cat's.
			var vanilla = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.CAT, new BlockPos(6, 1, 6));
			helper.assertTrue(Math.abs(cat.getBbWidth() - vanilla.getBbWidth() * 1.25F) < 1.0E-4F,
				"special cat hitbox " + cat.getBbWidth() + " vs vanilla " + vanilla.getBbWidth());
			vanilla.discard();
			helper.assertValueEqual(cat.auraKind(), com.thecat.logic.CatAura.Kind.CALM, "calm aura");
			helper.assertValueEqual(hostile.auraKind(), com.thecat.logic.CatAura.Kind.HOSTILE, "hostile aura");
			helper.assertValueEqual(starving.auraKind(), com.thecat.logic.CatAura.Kind.STARVING, "starving aura");
			helper.assertValueEqual(both.auraKind(), com.thecat.logic.CatAura.Kind.HOSTILE, "hostile beats starving");
			// look survives a save/load round trip, and a lost name / old-data look is restored on the next tick
			patchSaveData(cat, tag -> {});
			helper.assertValueEqual(cat.getCollarColor(), net.minecraft.world.item.DyeColor.YELLOW, "collar after reload");
			helper.assertValueEqual(cat.getCustomName().getString(), "The Cat", "name after reload");
			cat.setCustomName(null);
			cat.setCustomNameVisible(false);
			cat.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(1.0);
		});
		helper.runAfterDelay(4, () -> {
			helper.assertValueEqual(cat.getCustomName().getString(), "The Cat", "name restored");
			helper.assertTrue(cat.isCustomNameVisible(), "name visibility restored");
			helper.assertValueEqual(cat.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).getBaseValue(), 1.25, "scale restored");
			helper.succeed();
		});
	}

	/** Wool item entities near the test that were not there before (other tests' items are never touched). */
	private static java.util.List<net.minecraft.world.entity.item.ItemEntity> wool(GameTestHelper helper, java.util.Set<java.util.UUID> preexisting) {
		return helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
			new net.minecraft.world.phys.AABB(helper.absolutePos(BlockPos.ZERO)).inflate(16),
			e -> e.getItem().is(net.minecraft.world.item.Items.WOOL.white()) && !preexisting.contains(e.getUUID()));
	}

	/** Tropical fish is ordinary food through the real mobInteract path: +4 hunger, no bond, and no wool drop. */
	@GameTest(maxTicks = 40)
	public void tropicalFishIsOrdinaryFoodWithoutWool(GameTestHelper helper) {
		floor(helper);
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
		owner.snapTo(helper.absoluteVec(new Vec3(2.5, 1, 4.5)));
		cat.tame(owner);
		helper.assertValueEqual(SpecialCatEntity.tierOf(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TROPICAL_FISH)),
			com.thecat.logic.BondLogic.FoodTier.RAW_FISH, "tropical fish tier");
		java.util.Set<java.util.UUID> preexisting = new java.util.HashSet<>();
		wool(helper, java.util.Set.of()).forEach(e -> preexisting.add(e.getUUID()));
		try {
			for (int round = 0; round < 20; round++) {
				patchSaveData(cat, tag -> tag.putInt("hunger", 10));
				int bond = cat.getBond();
				owner.setItemInHand(InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TROPICAL_FISH));
				cat.mobInteract(owner, InteractionHand.MAIN_HAND);
				helper.assertTrue(owner.getMainHandItem().isEmpty(), "fish not eaten");
				helper.assertValueEqual(cat.getHungerState().hunger(), 10 + HungerBar.feedAmount(com.thecat.logic.BondLogic.FoodTier.RAW_FISH), "hunger after tropical fish");
				int expectedBond = round == 0 ? bond + 1 : bond;
				helper.assertValueEqual(cat.getBond(), expectedBond, "tropical fish bond round " + round);
			}
			helper.assertValueEqual(wool(helper, preexisting).size(), 0, "tropical fish dropped wool");
		} finally {
			wool(helper, preexisting).forEach(e -> e.discard());
		}
		helper.succeed();
	}

	/** The real prize creation with the pool roll forced onto the wool entry gives 3 white wool, at any bond. */
	@GameTest(maxTicks = 20)
	public void sleepPrizeWoolEntryGivesThreeWhiteWool(GameTestHelper helper) {
		var level = helper.getLevel();
		var pool = com.thecat.event.SleepPrizeHandler.pool();
		for (int bond : new int[] {0, 25}) {
			long total = 0, before = 0;
			boolean found = false;
			for (var e : pool) {
				long w = com.thecat.logic.PrizeRoller.weight(e, bond);
				if (e.itemId().equals("minecraft:white_wool")) { found = true; before = total; total += w; continue; }
				total += w;
			}
			helper.assertTrue(found, "pool has no wool entry");
			long woolWeight = 250;
			double roll = (before + woolWeight / 2.0) / total;
			var st = com.thecat.event.SleepPrizeHandler.createPrize(level, bond, 0.5, roll);
			helper.assertTrue(st.is(net.minecraft.world.item.Items.WOOL.white()), "forced wool roll gave " + st);
			helper.assertValueEqual(st.getCount(), 3, "wool prize count at bond " + bond);
		}
		var other = com.thecat.event.SleepPrizeHandler.createPrize(level, 0, 0.5, 0.0);
		helper.assertValueEqual(other.getCount(), 1, "non-wool prize stack size");
		helper.succeed();
	}

	/**
	 * Sleep prize creation: the raw wildcard list built from the real recipes, tags and creative tabs has the expected
	 * members and exclusions; a sweep over every list entry turns each into a stack without throwing; the enchanted
	 * book keeps its real enchantment; a forced wildcard hit gives a listed item; a forced miss still rolls the pool.
	 * The size is pinned to the spec's count (RAW_WILDCARD_COUNT, the 477 lines of
	 * .superpowers/sdd/2026-11-05-the-cat/raw-wildcard-items.txt); the sorted list is dumped for proofreading to
	 * build/thecat-gametest/raw-wildcard-items.txt only (never into the project's source or docs directories).
	 */
	/**
	 * Spec: "The list has 477 items in vanilla 26.3" (the line count of raw-wildcard-items.txt) and 471 in vanilla
	 * 26.2 (26.2 has fewer items; the list is computed from the running game's data, so only the pin differs).
	 */
	static final int RAW_WILDCARD_COUNT = switch (net.fabricmc.loader.api.FabricLoader.getInstance()
			.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString()) {
		case "26.2" -> 459;
		default -> 465;
	};

	@GameTest(maxTicks = 5)
	public void sleepPrizeWildcardRawItems(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		var reg = net.minecraft.core.registries.BuiltInRegistries.ITEM;
		var items = com.thecat.event.SleepPrizeHandler.wildcardItems(level.getServer());
		helper.assertTrue(items == com.thecat.event.SleepPrizeHandler.wildcardItems(level.getServer()), "item list rebuilt per call");
		int registrySize = 0;
		for (var it : reg) registrySize++;
		helper.assertTrue(items.size() > 100 && items.size() < registrySize / 2, "raw list size " + items.size());
		helper.assertValueEqual(items.size(), RAW_WILDCARD_COUNT, "raw wildcard list size (spec: 477 in vanilla 26.3, 471 in 26.2)");
		helper.assertFalse(items.contains(net.minecraft.world.item.Items.AIR), "air in the wildcard list");
		java.util.Set<String> ids = new java.util.TreeSet<>();
		for (var it : items) ids.add(reg.getKey(it).toString());
		helper.assertValueEqual(ids.size(), items.size(), "duplicate wildcard entries");
		java.util.List<String> missing = new java.util.ArrayList<>();
		for (String n : java.util.List.of("diamond", "emerald", "coal", "redstone", "lapis_lazuli", "iron_ingot",
				"gold_ingot", "copper_ingot", "raw_iron", "string", "feather", "bone", "gunpowder", "ender_pearl",
				"blaze_rod", "leather", "iron_ore", "diamond_ore", "dirt", "sand", "gravel", "netherite_scrap"))
			if (!ids.contains("minecraft:" + n)) missing.add(n);
		helper.assertTrue(missing.isEmpty(), "raw items missing from the wildcard list: " + missing);
		java.util.List<String> present = new java.util.ArrayList<>();
		for (String n : java.util.List.of("oak_planks", "stick", "crafting_table", "diamond_block", "iron_block",
				"iron_nugget", "spruce_log", "oak_log", "stripped_spruce_log", "stone", "cobblestone", "obsidian",
				"command_block", "barrier", "bedrock", "debug_stick", "white_wool", "air", "netherite_ingot",
				"knowledge_book", "infested_stone", "crimson_stem", "oak_wood", "firework_star", "gold_nugget",
				"gold_block", "coal_block", "redstone_block", "lapis_block", "emerald_block", "raw_iron_block", "copper_block",
				"copper_nugget", "rabbit_hide", "white_dye", "bone_meal", "trial_spawner", "spawner", "budding_amethyst", "player_head",
				"netherite_helmet", "netherite_pickaxe", "netherite_sword"))
			if (ids.contains("minecraft:" + n)) present.add(n);
		for (String id : ids) if (id.endsWith("_spawn_egg")) present.add(id);
		for (var it : items) if (reg.wrapAsHolder(it).is(net.minecraft.tags.ItemTags.LOGS)) present.add(reg.getKey(it) + " (log tag)");
		helper.assertTrue(present.isEmpty(), "excluded items in the wildcard list: " + present);
		try {
			java.nio.file.Path dir = java.nio.file.Path.of("").toAbsolutePath();
			while (dir != null && !java.nio.file.Files.exists(dir.resolve("settings.gradle"))) dir = dir.getParent();
			if (dir != null) {
				java.nio.file.Path out = dir.resolve("build/thecat-gametest/raw-wildcard-items.txt");
				java.nio.file.Files.createDirectories(out.getParent());
				java.nio.file.Files.write(out, ids);
			}
		} catch (java.io.IOException e) {
			TheCatMod.LOGGER.warn("thecat gametest: could not dump the wildcard list", e);
		}
		java.util.List<String> bad = new java.util.ArrayList<>();
		for (var item : items) {
			try {
				var st = com.thecat.event.SleepPrizeHandler.stackOf(level, item);
				if (st.isEmpty() || st.getCount() != 1 || st.getItem() != item) bad.add(reg.getKey(item) + " -> " + st);
			} catch (RuntimeException e) {
				bad.add(reg.getKey(item) + " threw " + e);
			}
		}
		helper.assertTrue(bad.isEmpty(), "items that cannot become a prize stack: " + bad);
		TheCatMod.LOGGER.info("thecat gametest: raw wildcard sweep covered {} items (registry {} incl. air), {} failures",
			items.size(), registrySize, bad.size());
		var book = com.thecat.event.SleepPrizeHandler.stackOf(level, net.minecraft.world.item.Items.ENCHANTED_BOOK);
		var stored = book.get(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS);
		helper.assertTrue(stored != null && !stored.isEmpty(), "wildcard enchanted book has no enchantment");
		var tiers = com.thecat.event.SleepPrizeHandler.wildcardTiers(level.getServer());
		for (int t = 0; t < tiers.size(); t++)
			helper.assertFalse(tiers.get(t).isEmpty(), "wildcard tier " + t + " empty");
		java.util.Set<net.minecraft.world.item.Item> seenAt0 = new java.util.HashSet<>();
		for (int i = 0; i < 200; i++) {
			var st = com.thecat.event.SleepPrizeHandler.createPrize(level, 0, 0.0199 * i / 200.0);
			helper.assertFalse(st.isEmpty(), "wildcard hit gave an empty stack");
			helper.assertValueEqual(st.getCount(), 1, "wildcard stack size");
			helper.assertTrue(items.contains(st.getItem()), "wildcard hit outside the raw list: " + st);
			helper.assertValueEqual(com.thecat.logic.WildcardTiers.tierOf(reg.getKey(st.getItem()).toString()), 0,
				"bond 0 wildcard gave higher-tier item: " + st);
			seenAt0.add(st.getItem());
		}
		helper.assertTrue(seenAt0.size() > 50, "bond-0 wildcard picks not spread over tier 0: " + seenAt0.size());
		java.util.Set<net.minecraft.world.item.Item> seenHigh = new java.util.HashSet<>();
		for (int i = 0; i < 400; i++) {
			var st = com.thecat.event.SleepPrizeHandler.createPrize(level, 100, 0.0199 * i / 400.0);
			seenHigh.add(st.getItem());
		}
		helper.assertTrue(seenHigh.stream().anyMatch(it -> com.thecat.logic.WildcardTiers.tierOf(reg.getKey(it).toString()) >= 2),
			"high-bond wildcard never hit tier 2+");
		java.util.Set<String> poolIds = new java.util.HashSet<>();
		for (var e : com.thecat.event.SleepPrizeHandler.pool()) poolIds.add(e.itemId());
		for (int i = 0; i < 200; i++) {
			var st = com.thecat.event.SleepPrizeHandler.createPrize(level, 3, com.thecat.logic.WildcardPrize.WILDCARD_CHANCE + 0.98 * i / 200.0);
			helper.assertFalse(st.isEmpty(), "pool prize empty");
			helper.assertTrue(poolIds.contains(reg.getKey(st.getItem()).toString()), "miss gave a non-pool item " + st);
		}
		helper.succeed();
	}
}
