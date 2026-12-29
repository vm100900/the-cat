package com.thecat;

import com.thecat.entity.HostileDogEntity;
import com.thecat.entity.SpecialCatEntity;
import com.thecat.event.SleepPrizeHandler;
import com.thecat.logic.BondLogic;
import com.thecat.logic.HungerBar;
import com.thecat.logic.PrizeRoller;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Entity-level tests of the special cat's daily state (the single syncDay path), the sleep prize conditions, feeding,
 * the damage filter against real damage sources, regeneration and the hostile target goal. Days are driven through
 * the cat's own test hooks (setDayForTest / setDayRollForTest), never the shared world clock.
 */
public class CatDayGameTest {
	private static final BlockPos CAT = new BlockPos(4, 1, 4);

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 8; x++)
			for (int z = 0; z < 8; z++) helper.setBlock(x, 0, z, Blocks.STONE);
	}

	private static void patch(SpecialCatEntity cat, Consumer<CompoundTag> patch) {
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, cat.registryAccess());
		cat.saveWithoutId(out);
		CompoundTag tag = out.buildResult();
		patch.accept(tag);
		cat.load(TagValueInput.create(ProblemReporter.DISCARDING, cat.registryAccess(), tag));
	}

	private static CompoundTag save(SpecialCatEntity cat) {
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, cat.registryAccess());
		cat.saveWithoutId(out);
		return out.buildResult();
	}

	/** A cat owned by {@code owner} on day {@code day}, last fed on {@code fedDay}, already seen on {@code seenDay}. */
	private static SpecialCatEntity catOnDay(GameTestHelper helper, BlockPos pos, Player owner, long day, long fedDay, long seenDay) {
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, pos);
		cat.tame(owner);
		cat.setDayForTest(day);
		patch(cat, tag -> {
			tag.putLong("lastFedDay", fedDay);
			tag.putLong("lastSeenDay", seenDay);
			tag.putLong("hostileUntilDay", 0L);
		});
		return cat;
	}

	/** A red bed whose head is at {@code head} (relative), foot one block north; returns the absolute head position. */
	private static BlockPos bed(GameTestHelper helper, BlockPos head) {
		BlockState base = BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:red_bed")).defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
		helper.setBlock(head.north(), base.setValue(BedBlock.PART, BedPart.FOOT));
		helper.setBlock(head, base.setValue(BedBlock.PART, BedPart.HEAD));
		return helper.absolutePos(head);
	}

	private static List<ItemEntity> itemsNear(ServerLevel level, BlockPos pos) {
		return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.0));
	}

	/**
	 * Bug fix: on the morning the cat turns hostile the prize handler runs before the cat's own tick. The handler now
	 * brings the day up to date first, so with a roll under 0.55 after a missed day there is no prize and the cat is
	 * hostile; with a roll at or above 0.55 the prize drops by the bed. Both checks run in one server tick, before
	 * either cat ticks on the new day.
	 */
	@GameTest(maxTicks = 20)
	public void noPrizeOnTheMorningTheCatTurnsHostile(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
		owner.snapTo(helper.absoluteVec(new Vec3(2.5, 1, 2.5)));
		long d = 1000;
		// unfed on day 998 -> 999 (the cat saw day 999) -> day 1000: a whole day (999) was missed
		SpecialCatEntity cat = catOnDay(helper, CAT, owner, d - 1, d - 2, d - 1);
		helper.assertFalse(cat.isHostileToday(), "cat hostile before the new day");
		cat.setDayRollForTest(0.3);
		cat.setDayForTest(d);
		BlockPos head = bed(helper, new BlockPos(2, 1, 6));
		BlockPos drop = SleepPrizeHandler.dropPos(level, head);
		helper.assertValueEqual(drop, head.north(2), "drop cell one past the foot of the bed");
		helper.assertValueEqual(cat.getDayRolls(), 0, "day rolled before the wake-up");
		ItemStack got = SleepPrizeHandler.handleWake(level, owner, head, true);
		helper.assertTrue(got.isEmpty(), "prize given on the morning the cat turned hostile: " + got);
		helper.assertTrue(cat.isHostileToday(), "roll 0.3 after a missed day did not make the cat hostile");
		helper.assertValueEqual(cat.getHostileUntilDay(), d + 1, "hostile until the following day");
		helper.assertValueEqual(cat.getDayRolls(), 1, "day rolls");
		helper.assertValueEqual(itemsNear(level, drop).size(), 0, "items dropped by a hostile cat");

		cat.setDayRollForTest(0.55);
		cat.setDayForTest(d - 1);
		patch(cat, tag -> { tag.putLong("lastSeenDay", d - 1); tag.putLong("hostileUntilDay", 0L); });
		cat.setDayForTest(d);
		ItemStack prize = SleepPrizeHandler.handleWake(level, owner, head, true);
		helper.assertFalse(prize.isEmpty(), "roll 0.55 (calm) gave no prize");
		helper.assertFalse(cat.isHostileToday(), "roll 0.55 made the cat hostile");
		List<ItemEntity> dropped = itemsNear(level, drop);
		helper.assertTrue(dropped.stream().anyMatch(e -> ItemStack.isSameItem(e.getItem(), prize)), "prize not dropped at the bed");
		dropped.forEach(ItemEntity::discard);
		helper.succeed();
	}

	/**
	 * Sleep prize conditions: no prize without a full sleep, for a sleeper who does not own the cat, for a cat more
	 * than 32 blocks away, or for a hostile cat; a calm owned cat within 32 blocks drops it at the bed.
	 */
	@GameTest(maxTicks = 20)
	public void sleepPrizeConditions(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
		owner.snapTo(helper.absoluteVec(new Vec3(2.5, 1, 2.5)));
		Player stranger = helper.makeMockPlayer(GameType.SURVIVAL);
		stranger.snapTo(helper.absoluteVec(new Vec3(3.5, 1, 2.5)));
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		cat.tame(owner);
		cat.setNoGravity(true);
		BlockPos head = bed(helper, new BlockPos(2, 1, 6));
		BlockPos drop = SleepPrizeHandler.dropPos(level, head);
		try {
			helper.assertTrue(SleepPrizeHandler.handleWake(level, owner, head, false).isEmpty(), "prize without a full sleep");
			helper.assertTrue(SleepPrizeHandler.handleWake(level, stranger, head, true).isEmpty(), "prize for a sleeper who does not own the cat");
			Vec3 o = owner.position();
			cat.snapTo(o.x + 33.0, o.y, o.z, 0F, 0F);
			helper.assertTrue(SleepPrizeHandler.handleWake(level, owner, head, true).isEmpty(), "prize from a cat 33 blocks away");
			cat.snapTo(o.x + 31.0, o.y, o.z, 0F, 0F);
			ItemStack far = SleepPrizeHandler.handleWake(level, owner, head, true);
			helper.assertFalse(far.isEmpty(), "no prize from a cat 31 blocks away");
			helper.assertTrue(itemsNear(level, drop).stream().anyMatch(e -> ItemStack.isSameItem(e.getItem(), far)), "prize not at the bed");
			itemsNear(level, drop).forEach(ItemEntity::discard);
			long day = cat.currentDay();
			patch(cat, tag -> { tag.putLong("hostileUntilDay", day + 1); tag.putLong("lastSeenDay", day); });
			helper.assertTrue(cat.isHostileToday(), "patched cat not hostile");
			helper.assertTrue(SleepPrizeHandler.handleWake(level, owner, head, true).isEmpty(), "hostile cat gave a prize");
			helper.assertValueEqual(itemsNear(level, drop).size(), 0, "items from a hostile cat");
		} finally {
			itemsNear(level, drop).forEach(ItemEntity::discard);
			cat.discard();
		}
		helper.succeed();
	}

	/**
	 * The daily roll inside SpecialCatEntity.tick: never on the first tick of a new cat, exactly once per day change
	 * (not every tick), and never again after a reload in the middle of the same day (lastSeenDay is saved).
	 */
	@GameTest(maxTicks = 60)
	public void dailyRollRunsOncePerDayChange(GameTestHelper helper) {
		floor(helper);
		Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		cat.tame(owner);
		cat.setDayForTest(50L);
		cat.setDayRollForTest(0.0); // would always turn hostile after a missed day
		long[] savedLastSeen = new long[1];
		helper.startSequence()
			.thenExecuteAfter(3, () -> {
				helper.assertValueEqual(cat.getDayRolls(), 0, "rolled on the first ticks of a new cat");
				helper.assertValueEqual(cat.getLastFedDay(), 50L, "new cat not counted as fed on its first day");
				helper.assertFalse(cat.isHostileToday(), "new cat hostile");
				patch(cat, tag -> tag.putLong("lastFedDay", 48L)); // day 49 will have been missed
				cat.setDayForTest(51L);
			})
			.thenExecuteAfter(5, () -> {
				helper.assertValueEqual(cat.getDayRolls(), 1, "rolls after one day change over 5 ticks");
				helper.assertTrue(cat.isHostileToday(), "missed day with roll 0.0 not hostile");
				helper.assertValueEqual(cat.getHostileUntilDay(), 52L, "hostile until");
				// Reload mid-day into a fresh entity: calm state but a missed day; a re-roll would make it hostile.
				CompoundTag tag = save(cat);
				tag.putLong("hostileUntilDay", 0L);
				tag.remove("UUID");
				tag.remove("Pos");
				savedLastSeen[0] = tag.getLongOr("lastSeenDay", -1L);
				SpecialCatEntity loaded = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(1, 1, 1));
				loaded.setDayForTest(51L);
				loaded.setDayRollForTest(0.0);
				// Keep it where it was spawned: a load without Pos puts it at (0, 0, 0), outside every test, where it
				// becomes the rescue destination of other tests' dogs.
				Vec3 at = loaded.position();
				loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, loaded.registryAccess(), tag));
				loaded.snapTo(at.x, at.y, at.z, loaded.getYRot(), loaded.getXRot());
				helper.runAfterDelay(5, () -> {
					helper.assertValueEqual(savedLastSeen[0], 51L, "lastSeenDay saved");
					helper.assertValueEqual(loaded.getDayRolls(), 0, "re-rolled after a reload mid-day");
					helper.assertFalse(loaded.isHostileToday(), "reloaded cat turned hostile mid-day");
					loaded.discard();
				});
			})
			.thenExecuteAfter(8, () -> helper.assertValueEqual(cat.getDayRolls(), 1, "rolled again on the same day"))
			.thenSucceed();
	}

	/** /time set backwards: a cat hostile until day 11 rewound to day 0 is hostile only until day 1; lastFedDay clamped. */
	@GameTest(maxTicks = 20)
	public void timeBackwardsClampsHostilityAndFeeding(GameTestHelper helper) {
		floor(helper);
		Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
		SpecialCatEntity cat = catOnDay(helper, CAT, owner, 10L, 10L, 10L);
		patch(cat, tag -> tag.putLong("hostileUntilDay", 11L));
		helper.assertTrue(cat.isHostileToday(), "patched cat not hostile on day 10");
		cat.setDayRollForTest(0.99); // calm whenever a forward day change rolls
		cat.setDayForTest(0L);
		helper.assertTrue(cat.isHostileToday(), "still hostile for the rest of day 0 (today + 1 bound)");
		helper.assertValueEqual(cat.getHostileUntilDay(), 1L, "hostileUntilDay clamped to today + 1");
		helper.assertValueEqual(cat.getLastFedDay(), 0L, "lastFedDay clamped to today");
		helper.assertValueEqual(cat.getDayRolls(), 0, "a backwards change rolled");
		cat.setDayForTest(1L);
		helper.assertFalse(cat.isHostileToday(), "rewound cat still hostile on day 1 (would have lasted 11 days)");
		helper.assertValueEqual(cat.getDayRolls(), 1, "forward change after the rewind");
		helper.succeed();
	}

	/**
	 * Feeding through the real mobInteract path: any listed food sets lastFedDay to today and adds hunger; only premium
	 * food adds bond, and bond raises the weight of rare pool entries. Replaces HungerLogicTest.feedingDoesNotEndHostilityEarly
	 * (a constant check): a hostile cat fed premium food stays hostile for the rest of the day.
	 */
	@GameTest(maxTicks = 20)
	public void feedingRaisesLastFedDayAndBondOnlyForPremium(GameTestHelper helper) {
		floor(helper);
		Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
		owner.snapTo(helper.absoluteVec(new Vec3(2.5, 1, 4.5)));
		SpecialCatEntity cat = catOnDay(helper, CAT, owner, 20L, 17L, 20L);
		patch(cat, tag -> tag.putInt("hunger", 4));
		owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COD));
		cat.mobInteract(owner, InteractionHand.MAIN_HAND);
		helper.assertValueEqual(cat.getLastFedDay(), 20L, "raw fish did not count as today's feeding");
		helper.assertValueEqual(cat.getBond(), 1, "raw fish bond on first feeding");
		helper.assertValueEqual(cat.getHungerState().hunger(), 4 + HungerBar.feedAmount(BondLogic.FoodTier.RAW_FISH), "hunger after cod");
		// Spamming raw fish on the same day grants no further bond, while upgrading to golden carrot pushes today's cap to 4.
		owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COD));
		cat.mobInteract(owner, InteractionHand.MAIN_HAND);
		helper.assertValueEqual(cat.getBond(), 1, "second raw fish on same day gave bond");
		owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_CARROT, 2));
		cat.mobInteract(owner, InteractionHand.MAIN_HAND);
		cat.mobInteract(owner, InteractionHand.MAIN_HAND);
		helper.assertValueEqual(cat.getBond(), 4, "bond after golden carrots on same day");
		helper.assertTrue(owner.getMainHandItem().isEmpty(), "golden carrots not eaten");
		owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
		cat.mobInteract(owner, InteractionHand.MAIN_HAND);
		helper.assertValueEqual(owner.getMainHandItem().getCount(), 1, "bread is not cat food");
		helper.assertValueEqual(cat.getBond(), 4, "bread changed the bond");

		// Next day resets the daily cap; golden apple adds +8 -> 12 (unlocking tier 1 at minBond 10).
		cat.setDayForTest(21L);
		owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_APPLE));
		cat.mobInteract(owner, InteractionHand.MAIN_HAND);
		helper.assertValueEqual(cat.getBond(), 12, "bond after golden apple on next day");

		PrizeRoller.PrizeEntry uncommon = SleepPrizeHandler.pool().stream().filter(e -> e.tier() == 1).findFirst().orElseThrow();
		PrizeRoller.PrizeEntry wool = SleepPrizeHandler.pool().stream().filter(e -> e.tier() == 0).findFirst().orElseThrow();
		helper.assertValueEqual(PrizeRoller.weight(uncommon, 0), 0L, "tier-1 item unlocked at bond 0");
		helper.assertTrue(PrizeRoller.weight(uncommon, cat.getBond()) > 0L, "bond did not unlock tier-1 weight");
		helper.assertValueEqual(PrizeRoller.weight(wool, cat.getBond()), PrizeRoller.weight(wool, 0), "tier-0 weight changed with bond");

		long day = cat.currentDay();
		patch(cat, tag -> tag.putLong("hostileUntilDay", day + 1));
		owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_CARROT));
		cat.mobInteract(owner, InteractionHand.MAIN_HAND);
		helper.assertTrue(owner.getMainHandItem().isEmpty(), "hostile cat refused food");
		helper.assertTrue(cat.isHostileToday(), "feeding ended hostility early");
		helper.succeed();
	}

	/**
	 * Damage filter against the real sources: /kill (Entity#kill and the generic-kill source), a player attack, lava,
	 * fire, burning and an explosion are ignored by a calm cat and taken by a hostile one; void is ignored by both.
	 */
	@GameTest(maxTicks = 20)
	public void damageFilterAgainstRealSources(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		SpecialCatEntity calm = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		var src = level.damageSources();
		List<DamageSource> sources = List.of(src.playerAttack(player), src.genericKill(), src.lava(), src.inFire(),
			src.onFire(), src.explosion(null, null));
		// One fresh hostile cat per source: vanilla refuses a second hit in the same tick (damage cooldown).
		SpecialCatEntity hostile = null;
		int i = 0;
		for (DamageSource s : sources) {
			float hp = calm.getHealth();
			helper.assertFalse(calm.hurtServer(level, s, 10F), "calm cat took " + s.getMsgId());
			helper.assertValueEqual(calm.getHealth(), hp, "calm health after " + s.getMsgId());
			hostile = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(1 + i++, 1, 1));
			SpecialCatEntity h = hostile;
			long day = h.currentDay();
			patch(h, tag -> { tag.putLong("hostileUntilDay", day + 1); tag.putLong("lastSeenDay", day); });
			helper.assertTrue(h.isHostileToday() && !calm.isHostileToday(), "moods not set up");
			float hh = h.getHealth();
			helper.assertTrue(h.hurtServer(level, s, 10F), "hostile cat ignored " + s.getMsgId());
			helper.assertTrue(h.getHealth() < hh, "hostile health after " + s.getMsgId());
		}
		helper.assertFalse(calm.hurtServer(level, src.fellOutOfWorld(), 10F), "calm cat took void");
		helper.assertFalse(hostile.hurtServer(level, src.fellOutOfWorld(), 10F), "hostile cat took void");
		calm.kill(level);
		helper.assertTrue(calm.isAlive() && !calm.isRemoved(), "Entity#kill (/kill) killed a calm cat");
		helper.succeed();
	}

	/**
	 * Regeneration (1 HP per 20 ticks): on for a fed cat with no dog near, off at hunger 0, off while an awake dog is
	 * within 16 blocks, on again while that dog sleeps.
	 */
	static String diag(GameTestHelper helper, SpecialCatEntity cat) {
		return " test tick " + helper.getTick() + " cat ticks " + cat.tickCount + " entity ticking "
			+ helper.getLevel().isPositionEntityTicking(cat.blockPosition()) + " forced "
			+ helper.getLevel().getForceLoadedChunks().contains(net.minecraft.world.level.ChunkPos.pack(cat.blockPosition()))
			+ " hurt " + cat.getLastHurtByMob() + " lastDamage " + cat.getLastDamageSource() + dogsNear(helper, cat);
	}

	static String dogsNear(GameTestHelper helper, SpecialCatEntity cat) {
		StringBuilder b = new StringBuilder(" dogs within 16:");
		for (HostileDogEntity d : helper.getLevel().getEntitiesOfClass(HostileDogEntity.class, cat.getBoundingBox().inflate(SpecialCatEntity.DOG_RANGE), x -> true))
			b.append(" [").append(d.getUUID()).append(" at ").append(d.blockPosition()).append(" asleep ").append(d.isAsleep())
				.append(" ticks ").append(d.tickCount).append(" owner ").append(d.getIslandOwner()).append(']');
		return b.toString();
	}

	/**
	 * Runs on a platform at relative y 60: an unlinked awake dog hunts any cat, and with the test batches split by test
	 * environment the floor-level neighbours of this test change from run to run (a neighbour's free-willed dog came
	 * within 16 blocks). 60 is more than 16 above every floor-level test and the y-40 starter island's dog, and no
	 * other test in the default environment builds near it.
	 */
	static final int REGEN_Y = 60;

	@GameTest(maxTicks = 300)
	public void regenerationRules(GameTestHelper helper) {
		for (int x = 0; x < 8; x++)
			for (int z = 0; z < 8; z++) helper.setBlock(x, REGEN_Y - 1, z, Blocks.STONE);
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(4, REGEN_Y, 4));
		cat.setHealth(400F);
		float[] mark = new float[1];
		HostileDogEntity[] dog = new HostileDogEntity[1];
		java.util.List<String> seen = new java.util.ArrayList<>();
		helper.onEachTick(() -> {
			if (seen.size() < 4 && !helper.getLevel().getEntitiesOfClass(HostileDogEntity.class,
					cat.getBoundingBox().inflate(SpecialCatEntity.DOG_RANGE), d -> d != dog[0] && !d.isAsleep()).isEmpty())
				seen.add("tick " + helper.getTick() + ":" + dogsNear(helper, cat));
		});
		helper.startSequence()
			.thenExecute(() -> mark[0] = cat.getHealth())
			.thenExecuteAfter(45, () -> {
				helper.assertTrue(cat.getHealth() >= mark[0] + 2F, "no regeneration: " + mark[0] + " -> " + cat.getHealth() + diag(helper, cat) + " foreign awake dogs seen: " + seen);
				patch(cat, tag -> { tag.putInt("hunger", 0); tag.putInt("starveTimer", 0); });
				helper.assertFalse(cat.canRegenerate(), "starving cat may regenerate");
				mark[0] = cat.getHealth();
			})
			.thenExecuteAfter(45, () -> {
				helper.assertTrue(cat.getHealth() <= mark[0], "starving cat regenerated");
				patch(cat, tag -> tag.putInt("hunger", HungerBar.MAX));
				dog[0] = helper.spawnWithNoFreeWill(TheCatMod.HOSTILE_DOG, new BlockPos(1, REGEN_Y, 4));
				helper.assertFalse(cat.canRegenerate(), "awake dog 3 blocks away does not stop regeneration");
				mark[0] = cat.getHealth();
			})
			.thenExecuteAfter(45, () -> {
				helper.assertTrue(cat.getHealth() <= mark[0], "cat regenerated next to an awake dog");
				dog[0].sleep(10000);
				helper.assertTrue(cat.canRegenerate(), "sleeping dog stops regeneration" + dogsNear(helper, cat));
				mark[0] = cat.getHealth();
			})
			.thenExecuteAfter(45, () -> {
				helper.assertTrue(cat.getHealth() >= mark[0] + 2F, "no regeneration while the dog sleeps: " + mark[0] + " -> " + cat.getHealth() + diag(helper, cat) + " foreign awake dogs seen: " + seen);
				dog[0].discard();
				cat.discard();
				for (int x = 0; x < 8; x++)
					for (int z = 0; z < 8; z++) helper.setBlock(x, REGEN_Y - 1, z, Blocks.AIR);
			})
			.thenSucceed();
	}

	/**
	 * The hostile cat's own target goal accepts its owner. The helper's in-level mock player (makeMockServerPlayerInLevel)
	 * always reports CREATIVE and the plain mock player is not in the level's player list, so the goal's nearest-player
	 * search cannot pick either up by itself; this checks the goal's real targeting conditions instead (registered only
	 * while hostile; owner accepted, a stranger rejected).
	 */
	@GameTest(maxTicks = 20)
	public void hostileCatTargetGoalAcceptsOnlyItsOwner(GameTestHelper helper) {
		floor(helper);
		Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
		owner.snapTo(helper.absoluteVec(new Vec3(2.5, 1, 4.5)));
		Player stranger = helper.makeMockPlayer(GameType.SURVIVAL);
		stranger.snapTo(helper.absoluteVec(new Vec3(6.5, 1, 4.5)));
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		cat.tame(owner);
		helper.startSequence()
			.thenExecuteAfter(2, () -> {
				helper.assertFalse(cat.ownerTargetGoalAccepts(owner), "calm cat has an owner target goal");
				long day = cat.currentDay();
				patch(cat, tag -> { tag.putLong("hostileUntilDay", day + 1); tag.putLong("lastSeenDay", day); });
			})
			.thenExecuteAfter(2, () -> {
				helper.assertTrue(cat.ownerTargetGoalAccepts(owner), "hostile cat's target goal rejects its owner");
				helper.assertFalse(cat.ownerTargetGoalAccepts(stranger), "hostile cat's target goal accepts a stranger");
			})
			.thenSucceed();
	}

	/** Every food in data/thecat/food_tiers.json is a real registered item and maps to its tier; 8 foods in total. */
	@GameTest(maxTicks = 1)
	public void foodTiersAreRealItems(GameTestHelper helper) {
		com.google.gson.JsonObject o;
		try (var in = CatDayGameTest.class.getResourceAsStream("/data/thecat/food_tiers.json")) {
			o = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (java.io.IOException e) {
			throw new IllegalStateException(e);
		}
		int n = 0;
		for (var tier : BondLogic.FoodTier.values()) {
			for (var e : o.getAsJsonArray(tier.name().toLowerCase(java.util.Locale.ROOT))) {
				Identifier id = Identifier.parse(e.getAsString());
				helper.assertTrue(BuiltInRegistries.ITEM.containsKey(id), "not a registered item: " + id);
				helper.assertValueEqual(SpecialCatEntity.tierOf(new ItemStack(BuiltInRegistries.ITEM.getValue(id))), tier, "tier of " + id);
				n++;
			}
		}
		helper.assertValueEqual(n, 8, "food count");
		helper.succeed();
	}
}
