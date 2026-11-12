package com.thecat;

import com.thecat.entity.BloodlineCatEntity;
import com.thecat.entity.HostileDogEntity;
import com.thecat.entity.SpecialCatEntity;
import com.thecat.event.BloodlineHandler;
import com.thecat.event.StarterKitHandler;
import com.thecat.logic.BloodlineLedger;
import com.thecat.logic.StarterLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Bloodline robustness: a reset that fails part-way is retried from the stage it reached, removals without a death
 * count for the ledger (unloads do not; the reset's own discards are ignored), the pending death on the next join,
 * the once-per-player starter flag, and bloodline cats that walk after their owner but never teleport.
 * Islands are built at relative heights no other test uses (230, 270) and removed again at the end. The ledger tests
 * run in the forced-Skyblock test environment (the bloodline is a Skyblock-only feature).
 */
public class BloodlineRecoveryGameTest {
	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 8; x++)
			for (int z = 0; z < 8; z++) helper.setBlock(x, 0, z, Blocks.STONE);
	}

	static AABB box(StarterLayout l) {
		int h = StarterLayout.ISLAND_HALF;
		return new AABB(l.sx - h, l.clearMinY(), l.sz - h, l.sx + h + 1, l.clearMaxY() + 1, l.sz + h + 1);
	}

	/** Test cleanup: forget the ledger first (so discards are not deaths), then remove entities and blocks of the island. */
	static void cleanupIsland(ServerLevel level, StarterLayout l, UUID owner) {
		BloodlineHandler.forget(level.getServer(), owner);
		level.getEntities((Entity) null, box(l).inflate(2), e -> !(e instanceof Player)).forEach(Entity::discard);
		level.getEntities(TheCatMod.HOSTILE_DOG, d -> owner.equals(d.getIslandOwner())).forEach(Entity::discard);
		int h = StarterLayout.ISLAND_HALF;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int x = l.sx - h; x <= l.sx + h; x++)
			for (int z = l.sz - h; z <= l.sz + h; z++)
				for (int y = l.clearMinY(); y <= l.clearMaxY(); y++) {
					p.set(x, y, z);
					if (level.getBlockState(p).isAir()) continue;
					level.removeBlockEntity(p);
					level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
				}
	}

	private static int grassCount(ServerLevel level, StarterLayout l) {
		int n = 0;
		for (StarterLayout.Cell c : l.grassCells())
			if (level.getBlockState(new BlockPos(c.x(), c.y(), c.z())).is(Blocks.GRASS_BLOCK)) n++;
		return n;
	}

	/**
	 * Bug fix: the reset survives failures. The last bloodline cat dies through the real die() path; clearing the island
	 * throws half-way and, on the retry, the rebuild throws once. Nothing escapes the death call, the ledger stays
	 * pending at the stage reached (KILLED, then CLEARED), the retries on later server ticks finish the island, the
	 * ledger ends consistent and the owner is killed exactly once.
	 */
	@GameTest(environment = SkyblockGateGameTest.FORCED, maxTicks = 300)
	public void resetRetriesFailedStagesAndKillsOnce(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		BlockPos o = helper.absolutePos(new BlockPos(2, 230, 2));
		StarterLayout l = new StarterLayout(o.getX(), o.getY(), o.getZ());
		UUID owner = UUID.randomUUID();
		StarterKitHandler.buildWorld(level, l, owner, 0, 0F, false);
		BloodlineHandler.registerIsland(server, owner, l);
		AtomicInteger kills = new AtomicInteger();
		BloodlineHandler.setKillerForTest(owner, u -> kills.incrementAndGet());
		BloodlineCatEntity kitten = TheCatMod.BLOODLINE_CAT.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
		kitten.snapTo(l.sx + 2.5, l.sy + 1, l.sz + 2.5, 0F, 0F);
		kitten.bindToOwner(owner);
		level.addFreshEntity(kitten);
		BloodlineLedger led = BloodlineHandler.get(server, owner);
		led.markSpecialDied();
		led.addBloodline(kitten.getStringUUID());
		BloodlineHandler.put(server, owner, led);
		int grassBefore = grassCount(level, l);
		BloodlineHandler.injectResetFailureForTest(owner, "clear");
		BloodlineHandler.injectResetFailureForTest(owner, "build");
		boolean[] sawCleared = {false};
		try {
			kitten.kill(level);
		} catch (Throwable t) {
			cleanupIsland(level, l, owner);
			throw new AssertionError("exception escaped the bloodline cat's death: " + t, t);
		}
		BloodlineLedger p = BloodlineHandler.get(server, owner);
		helper.assertTrue(p.resetPending() && p.resetStage() == BloodlineLedger.ResetStage.KILLED, "not pending at KILLED: " + p);
		helper.assertTrue(!p.specialAlive() && p.extinctionFired() && p.resetAttempts() == 1, "ledger after the failed clear: " + p);
		helper.assertValueEqual(kills.get(), 1, "kills after the first attempt");
		int half = grassCount(level, l);
		helper.assertTrue(half > 0 && half < grassBefore, "island not half-deleted by the injected failure: " + half + "/" + grassBefore);
		helper.onEachTick(() -> {
			BloodlineLedger now = BloodlineHandler.get(server, owner);
			if (now != null && now.resetStage() == BloodlineLedger.ResetStage.CLEARED) sawCleared[0] = true;
		});
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertFalse(BloodlineHandler.get(server, owner).resetPending(), "reset still pending"))
			.thenExecute(() -> {
				try {
					BloodlineLedger r = BloodlineHandler.get(server, owner);
					helper.assertTrue(sawCleared[0], "the failed rebuild was never recorded at stage CLEARED");
					helper.assertTrue(r.specialAlive() && r.bloodline().isEmpty() && !r.extinctionFired(), "ledger not consistent: " + r);
					helper.assertValueEqual(r.resets(), 1, "resets");
					helper.assertValueEqual(r.resetAttempts(), 0, "attempts after success");
					helper.assertValueEqual(kills.get(), 1, "owner killed more than once");
					helper.assertValueEqual(grassCount(level, l), l.grassCells().size(), "island grass after the retry");
					helper.assertValueEqual(level.getEntities(TheCatMod.SPECIAL_CAT, box(l), c -> c.isAlive()).size(), 1, "special cats");
					helper.assertValueEqual(level.getEntities(TheCatMod.HOSTILE_DOG, box(l), d -> !d.isRemoved()).size(), 1, "dogs");
					helper.assertValueEqual(level.getEntities(TheCatMod.BLOODLINE_CAT, box(l), c -> !c.isRemoved()).size(), 0, "bloodline cats");
					helper.assertValueEqual(level.getEntities(TheCatMod.HOSTILE_DOG, box(l), d -> true).get(0).getIslandGeneration(), 1, "dog generation");
				} finally {
					cleanupIsland(level, l, owner);
				}
			})
			.thenSucceed();
	}

	/**
	 * Bug fix: a bloodline cat discarded without dying leaves the ledger; unload-style removals do not; a repeated
	 * report of the same UUID changes nothing. A discarded special cat counts as its death (two bloodline cats appear).
	 */
	@GameTest(environment = SkyblockGateGameTest.FORCED, maxTicks = 20)
	public void discardCountsAsDeathButUnloadDoesNot(GameTestHelper helper) {
		floor(helper);
		MinecraftServer server = helper.getLevel().getServer();
		UUID owner = UUID.randomUUID();
		BloodlineLedger led = BloodlineLedger.forIsland(0, -10000, 0, true); // no island: extinction is never reached here
		led.markSpecialDied();
		List<BloodlineCatEntity> cats = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			BloodlineCatEntity c = helper.spawnWithNoFreeWill(TheCatMod.BLOODLINE_CAT, new BlockPos(1 + 2 * i, 1, 1));
			c.bindToOwner(owner);
			led.addBloodline(c.getStringUUID());
			cats.add(c);
		}
		BloodlineHandler.put(server, owner, led);
		try {
			cats.get(0).discard();
			BloodlineLedger a = BloodlineHandler.get(server, owner);
			helper.assertFalse(a.bloodline().contains(cats.get(0).getStringUUID()), "discarded cat still in the ledger");
			helper.assertValueEqual(a.bloodline().size(), 2, "ledger size after a discard");
			cats.get(1).remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
			cats.get(2).remove(Entity.RemovalReason.UNLOADED_WITH_PLAYER);
			helper.assertValueEqual(BloodlineHandler.get(server, owner).bloodline().size(), 2, "unloaded cats dropped from the ledger");
			BloodlineHandler.onBloodlineCatDied(server, owner, cats.get(0).getStringUUID(), u -> { throw new AssertionError("killed"); });
			helper.assertValueEqual(BloodlineHandler.get(server, owner).bloodline().size(), 2, "repeat report changed the ledger");
			helper.assertFalse(BloodlineHandler.get(server, owner).extinctionFired(), "trigger fired");

			// Special cat removed without dying: treated as its death.
			UUID owner2 = UUID.randomUUID();
			BloodlineHandler.put(server, owner2, BloodlineLedger.forIsland(0, -10000, 0, true));
			try {
				SpecialCatEntity sc = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(4, 1, 5));
				sc.setTame(true, true);
				sc.setOwnerReference(net.minecraft.world.entity.EntityReference.of(owner2));
				sc.discard();
				BloodlineLedger b = BloodlineHandler.get(server, owner2);
				helper.assertFalse(b.specialAlive(), "discarded special cat still alive in the ledger");
				helper.assertValueEqual(b.bloodline().size(), 2, "bloodline cats after the special cat's discard");
				List<BloodlineCatEntity> kits = helper.getLevel().getEntities(TheCatMod.BLOODLINE_CAT,
					new AABB(sc.blockPosition()).inflate(2), k -> owner2.equals(k.getIslandOwner()));
				helper.assertValueEqual(kits.size(), 2, "kittens spawned for the discarded special cat");
				BloodlineHandler.forget(server, owner2);
				kits.forEach(Entity::discard);
			} finally {
				BloodlineHandler.forget(server, owner2);
			}
		} finally {
			BloodlineHandler.forget(server, owner);
			cats.forEach(Entity::discard);
		}
		helper.succeed();
	}

	/**
	 * The reset's own discards are not deaths: the old (desynchronised, still alive) special cat and a bloodline cat
	 * of this owner on the island are discarded by the reset; no kittens appear, the owner is killed once, the ledger
	 * is re-armed once and nothing re-fires on later ticks.
	 */
	@GameTest(environment = SkyblockGateGameTest.FORCED, maxTicks = 80)
	public void resetDiscardsDoNotRefire(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		BlockPos o = helper.absolutePos(new BlockPos(2, 270, 2));
		StarterLayout l = new StarterLayout(o.getX(), o.getY(), o.getZ());
		UUID owner = UUID.randomUUID();
		StarterKitHandler.buildWorld(level, l, owner, 0, 0F, false);
		BloodlineHandler.registerIsland(server, owner, l);
		BloodlineCatEntity stray = TheCatMod.BLOODLINE_CAT.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
		stray.snapTo(l.sx - 3.5, l.sy + 1, l.sz + 2.5, 0F, 0F);
		stray.bindToOwner(owner);
		level.addFreshEntity(stray);
		BloodlineLedger led = BloodlineHandler.get(server, owner);
		led.markSpecialDied();
		BloodlineHandler.put(server, owner, led);
		SpecialCatEntity old = level.getEntities(TheCatMod.SPECIAL_CAT, box(l), c -> true).get(0);
		AtomicInteger kills = new AtomicInteger();
		helper.assertTrue(BloodlineHandler.checkExtinction(server, owner, u -> kills.incrementAndGet()), "reset did not start");
		helper.assertTrue(old.isRemoved() && stray.isRemoved(), "old cats not discarded");
		helper.runAfterDelay(40, () -> {
			try {
				BloodlineLedger r = BloodlineHandler.get(server, owner);
				helper.assertValueEqual(kills.get(), 1, "kills");
				helper.assertTrue(!r.resetPending() && r.specialAlive() && r.bloodline().isEmpty() && !r.extinctionFired(), "ledger " + r);
				helper.assertValueEqual(r.resets(), 1, "resets");
				helper.assertValueEqual(level.getEntities(TheCatMod.BLOODLINE_CAT, box(l), k -> !k.isRemoved()).size(), 0,
					"kittens spawned by the reset's own discard");
				helper.assertValueEqual(level.getEntities(TheCatMod.SPECIAL_CAT, box(l), c -> !c.isRemoved()).size(), 1, "special cats");
			} finally {
				cleanupIsland(level, l, owner);
			}
			helper.succeed();
		});
	}

	/** A death left pending for an offline owner is applied once on the next join. */
	@GameTest(environment = SkyblockGateGameTest.FORCED, maxTicks = 5)
	public void pendingDeathAppliesOnceOnNextJoin(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		BloodlineLedger led = BloodlineLedger.forIsland(0, -10000, 0, true);
		led.setPendingDeath(true);
		BloodlineHandler.put(server, player.getUUID(), led);
		AtomicInteger kills = new AtomicInteger();
		try {
			helper.assertTrue(BloodlineHandler.onJoin(player, p -> kills.incrementAndGet()), "pending death not applied");
			helper.assertFalse(BloodlineHandler.get(server, player.getUUID()).pendingDeath(), "pending flag not cleared");
			helper.assertFalse(BloodlineHandler.onJoin(player, p -> kills.incrementAndGet()), "applied twice");
			helper.assertValueEqual(kills.get(), 1, "kills");
		} finally {
			BloodlineHandler.forget(server, player.getUUID());
		}
		helper.succeed();
	}

	/** The starter kit runs once per player: the persistent STARTED flag is set the first time and stops later joins. */
	@GameTest(maxTicks = 5)
	public void starterFlagOncePerPlayer(GameTestHelper helper) {
		// Not makeMockServerPlayerInLevel: that one goes through the join event, which already runs the starter kit.
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(net.minecraft.world.level.GameType.SURVIVAL);
		helper.assertFalse(Boolean.TRUE.equals(player.getAttached(StarterKitHandler.STARTED)), "fresh player already started");
		helper.assertTrue(StarterKitHandler.markStarted(player), "first join not treated as first");
		helper.assertTrue(Boolean.TRUE.equals(player.getAttached(StarterKitHandler.STARTED)), "flag not set");
		helper.assertFalse(StarterKitHandler.markStarted(player), "second join started again");
		helper.succeed();
	}

	/**
	 * A tamed cat whose owner stands on a platform 40 blocks away and 19 up, with no way to walk there. Control: a
	 * vanilla cat with the same owner teleports next to the owner (so the owner resolves and vanilla would teleport).
	 * Returns the platform centre (absolute) after building it.
	 */
	static Vec3 farOwnerPlatform(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos c = helper.absolutePos(new BlockPos(44, 20, 4));
		for (int dx = -3; dx <= 3; dx++)
			for (int dz = -3; dz <= 3; dz++) level.setBlock(c.offset(dx, 0, dz), Blocks.STONE.defaultBlockState(), 3);
		return Vec3.atBottomCenterOf(c.above());
	}

	static void removePlatform(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos c = helper.absolutePos(new BlockPos(44, 20, 4));
		for (int dx = -3; dx <= 3; dx++)
			for (int dz = -3; dz <= 3; dz++) level.setBlock(c.offset(dx, 0, dz), Blocks.AIR.defaultBlockState(), 3);
		level.getEntities((Entity) null, new AABB(c).inflate(5), e -> e instanceof Cat).forEach(Entity::discard);
	}

	/**
	 * Bloodline cats never teleport to their owner: 40 blocks from it (out of walking reach) a bloodline cat with free
	 * will never moves more than 2 blocks in one tick and never gets near the owner in 200 ticks, while the vanilla
	 * control cat teleports there; an ordered-to-sit bloodline cat stays seated in place. The follow goal is the
	 * walking replacement.
	 */
	@GameTest(maxTicks = 260)
	public void bloodlineCatsWalkButNeverTeleport(GameTestHelper helper) {
		floor(helper);
		Vec3 spot = farOwnerPlatform(helper);
		ServerPlayer owner = helper.makeMockServerPlayerInLevel();
		owner.snapTo(spot.x, spot.y, spot.z, 0F, 0F);
		BloodlineCatEntity walker = helper.spawn(TheCatMod.BLOODLINE_CAT, new BlockPos(4, 1, 4));
		walker.bindToOwner(owner.getUUID());
		BloodlineCatEntity sitter = helper.spawn(TheCatMod.BLOODLINE_CAT, new BlockPos(6, 1, 6));
		sitter.bindToOwner(owner.getUUID());
		sitter.setOrderedToSit(true);
		sitter.setInSittingPose(true);
		Cat control = helper.spawn(EntityTypes.CAT, new BlockPos(1, 1, 1));
		control.tame(owner);
		helper.assertTrue(walker.followsOnFootOnly() && sitter.followsOnFootOnly(), "vanilla follow-owner goal still registered");
		helper.assertTrue(walker.getOwner() == owner, "owner does not resolve: " + walker.getOwner());
		Vec3 sitStart = sitter.position();
		Vec3[] last = {walker.position()};
		double[] maxStep = {0};
		helper.onEachTick(() -> {
			maxStep[0] = Math.max(maxStep[0], walker.position().distanceTo(last[0]));
			last[0] = walker.position();
		});
		helper.runAfterDelay(200, () -> {
			try {
				helper.assertTrue(control.distanceTo(owner) < 6, "control vanilla cat did not teleport (scenario not meaningful): " + control.distanceTo(owner));
				helper.assertTrue(maxStep[0] < 2.0, "bloodline cat jumped " + maxStep[0] + " blocks in one tick");
				helper.assertTrue(walker.distanceTo(owner) > 30, "bloodline cat reached the owner: " + walker.distanceTo(owner));
				helper.assertTrue(sitter.isOrderedToSit() && sitter.isInSittingPose(), "sitting cat stood up");
				helper.assertTrue(sitter.position().distanceTo(sitStart) < 0.5, "sitting cat moved " + sitter.position().distanceTo(sitStart));
			} finally {
				removePlatform(helper);
				walker.discard();
				sitter.discard();
				control.discard();
			}
			helper.succeed();
		});
	}
}
