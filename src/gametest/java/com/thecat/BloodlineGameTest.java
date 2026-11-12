package com.thecat;

import com.thecat.block.ModBlocks;
import com.thecat.entity.BloodlineCatEntity;
import com.thecat.entity.HostileDogEntity;
import com.thecat.entity.SpecialCatEntity;
import com.thecat.event.BloodlineHandler;
import com.thecat.event.StarterKitHandler;
import com.thecat.logic.BloodlineLedger;
import com.thecat.logic.StarterLayout;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Bloodline rule: bloodline cats after the special cat's death, and the island reset when the bloodline ends. These are
 * Skyblock-only features, so the tests that use them run in the forced-Skyblock test environment.
 */
public class BloodlineGameTest {
	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 8; x++)
			for (int z = 0; z < 8; z++) helper.setBlock(x, 0, z, Blocks.STONE);
	}

	/** Special cat death: exactly two bloodline cats, tamed to the owner, persistent, never breeding, no gift goal. */
	@GameTest(environment = SkyblockGateGameTest.FORCED, maxTicks = 40)
	public void specialCatDeathLeavesTwoTamedPersistentNonBreedingBloodlineCats(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(4, 1, 4));
		Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
		owner.snapTo(helper.absoluteVec(new Vec3(2.5, 1, 2.5)));
		cat.tame(owner);
		cat.hurtServer(level, cat.damageSources().starve(), 10000F);
		helper.assertTrue(!cat.isAlive(), "special cat survived");
		List<BloodlineCatEntity> kittens = helper.getEntities(TheCatMod.BLOODLINE_CAT);
		helper.assertValueEqual(kittens.size(), 2, "bloodline cats");
		helper.assertValueEqual(helper.getEntities(EntityTypes.CAT).size(), 0, "vanilla cats");
		for (BloodlineCatEntity k : kittens) {
			helper.assertTrue(k.isTame() && owner.getUUID().equals(k.getOwnerReference().getUUID()), "bloodline cat not tamed to the owner");
			helper.assertValueEqual(k.getIslandOwner(), owner.getUUID(), "island owner marker");
			helper.assertTrue(k.isPersistenceRequired() && !k.removeWhenFarAway(100000), "bloodline cat may despawn");
			helper.assertFalse(k.hasMorningGiftGoal(), "morning gift goal still registered");
			helper.assertFalse(k.canFallInLove(), "can fall in love");
			helper.assertFalse(k.canMate(kittens.get(0) == k ? kittens.get(1) : kittens.get(0)), "can mate");
			helper.assertValueEqual((double) k.getMaxHealth(), 10.0, "normal cat health");
			owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COD, 4));
			k.mobInteract(owner, InteractionHand.MAIN_HAND);
			k.setInLove(owner);
			helper.assertFalse(k.isInLove(), "feeding cat food put a bloodline cat in love");
		}
		kittens.forEach(net.minecraft.world.entity.Entity::discard);
		helper.succeed();
	}

	/** The dog targets a bloodline cat (ignoring line of sight) and never a plain vanilla cat, even a nearer one. */
	@GameTest(maxTicks = 100)
	public void dogTargetsBloodlineCatNotVanillaCat(GameTestHelper helper) {
		floor(helper);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, new BlockPos(1, 1, 1));
		helper.spawnWithNoFreeWill(EntityTypes.CAT, new BlockPos(2, 1, 1));
		BloodlineCatEntity kitten = helper.spawnWithNoFreeWill(TheCatMod.BLOODLINE_CAT, new BlockPos(6, 1, 6));
		helper.setBlock(4, 1, 4, Blocks.STONE);
		helper.succeedWhen(() -> {
			helper.assertTrue(dog.getTarget() == kitten, "dog target " + dog.getTarget());
			dog.discard();
			kitten.discard();
		});
	}

	private static BloodlineLedger ledger(MinecraftServer server, UUID owner) {
		return BloodlineHandler.get(server, owner);
	}

	private static AABB box(StarterLayout l) {
		int h = StarterLayout.ISLAND_HALF;
		return new AABB(l.sx - h, l.clearMinY(), l.sz - h, l.sx + h + 1, l.clearMaxY() + 1, l.sz + h + 1);
	}

	/**
	 * The full death chain on a real island: special cat dies (ledger: dead + 2 ids), first bloodline cat dies (no
	 * reset), last one dies: the island is cleared and rebuilt once, old dog and items gone, one new cat and dog,
	 * ledger reset. The mock owner is not online, so the death is left pending for their next join.
	 */
	@GameTest(environment = SkyblockGateGameTest.FORCED, maxTicks = 40)
	public void lastBloodlineDeathResetsTheIslandExactlyOnce(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		BlockPos o = helper.absolutePos(new BlockPos(2, 140, 2));
		StarterLayout l = new StarterLayout(o.getX(), o.getY(), o.getZ());
		UUID owner = UUID.randomUUID();
		StarterKitHandler.buildWorld(level, l, owner, 0, 0F, false);
		BloodlineHandler.registerIsland(server, owner, l);
		try {
			AABB box = box(l);

			List<HostileDogEntity> oldDogs = level.getEntities(TheCatMod.HOSTILE_DOG, box, d -> true);
			helper.assertValueEqual(oldDogs.size(), 1, "dogs before");
			List<SpecialCatEntity> oldCats = level.getEntities(TheCatMod.SPECIAL_CAT, box, c -> true);
			helper.assertValueEqual(oldCats.size(), 1, "special cats before");
			ItemEntity junk = new ItemEntity(level, l.sx + 2.5, l.sy + 1, l.sz + 2.5, new ItemStack(Items.DIAMOND));
			level.addFreshEntity(junk);
			BlockPos extra = new BlockPos(l.sx - 2, l.sy + 1, l.sz + 3);
			level.setBlock(extra, Blocks.COBBLESTONE.defaultBlockState(), 3);

			oldCats.get(0).hurtServer(level, level.damageSources().starve(), 10000F);
			BloodlineLedger after = ledger(server, owner);
			helper.assertFalse(after.specialAlive(), "ledger: special alive after death");
			helper.assertValueEqual(after.bloodline().size(), 2, "ledger bloodline ids");
			List<BloodlineCatEntity> kittens = level.getEntities(TheCatMod.BLOODLINE_CAT, box, k -> true);
			helper.assertValueEqual(kittens.size(), 2, "bloodline cats");
			for (BloodlineCatEntity k : kittens) helper.assertTrue(after.bloodline().contains(k.getStringUUID()), "id not in ledger");

			kittens.get(0).kill(level);
			helper.assertValueEqual(ledger(server, owner).bloodline().size(), 1, "ledger after first kitten");
			helper.assertValueEqual(ledger(server, owner).resets(), 0, "reset ran too early");
			helper.assertTrue(level.getBlockState(extra).is(Blocks.COBBLESTONE), "island touched too early");

			kittens.get(1).kill(level);
			BloodlineLedger reset = ledger(server, owner);
			helper.assertValueEqual(reset.resets(), 1, "resets");
			helper.assertTrue(reset.specialAlive() && reset.bloodline().isEmpty() && !reset.extinctionFired(), "ledger not reset: " + reset);
			helper.assertTrue(reset.pendingDeath(), "offline owner death not left pending");
			helper.assertTrue(oldDogs.get(0).isRemoved(), "old dog still exists");
			helper.assertTrue(junk.isRemoved(), "item in the old island not discarded");
			helper.assertTrue(level.getBlockState(extra).isAir(), "player-placed block survived the reset");

			// rebuilt island
			for (StarterLayout.Cell c : l.grassCells())
				helper.assertTrue(level.getBlockState(new BlockPos(c.x(), c.y(), c.z())).is(Blocks.GRASS_BLOCK), "grass at " + c);
			for (StarterLayout.Cell c : l.dirtBodyCells())
				helper.assertTrue(level.getBlockState(new BlockPos(c.x(), c.y(), c.z())).is(Blocks.DIRT), "dirt at " + c);
			for (StarterLayout.Cell c : l.dogPenCells())
				helper.assertTrue(level.getBlockState(new BlockPos(c.x(), c.y(), c.z())).is(ModBlocks.DOG_PEN_DIRT), "pen at " + c);
			StarterLayout.Cell d = l.dog();
			helper.assertTrue(level.getBlockState(new BlockPos(d.x(), d.y(), d.z())).isAir(), "dog hollow");
			StarterLayout.Cell ch = l.chest();
			helper.assertTrue(level.getBlockEntity(new BlockPos(ch.x(), ch.y(), ch.z())) instanceof ChestBlockEntity, "no chest");
			ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(new BlockPos(ch.x(), ch.y(), ch.z()));
			StarterGameTest.assertGuideBook(helper, chest.getItem(0), "reset chest");
			List<ItemStack> want = StarterKitHandler.starterItems();
			for (int i = 1; i < want.size(); i++)
				helper.assertTrue(ItemStack.matches(chest.getItem(i), want.get(i)), "chest slot " + i);
			int logs = 0;
			for (int x = l.sx - 12; x <= l.sx + 12; x++)
				for (int z = l.sz - 12; z <= l.sz + 12; z++)
					for (int y = l.sy + 1; y <= l.clearMaxY(); y++)
						if (level.getBlockState(new BlockPos(x, y, z)).is(Blocks.SPRUCE_LOG)) logs++;
			helper.assertTrue(logs >= 4, "no tree after reset: " + logs + " logs");

			List<SpecialCatEntity> newCats = level.getEntities(TheCatMod.SPECIAL_CAT, box, c -> c.isAlive());
			helper.assertValueEqual(newCats.size(), 1, "new special cats");
			helper.assertTrue(newCats.get(0).isTame() && owner.equals(newCats.get(0).getOwnerReference().getUUID()), "new cat owner");
			List<HostileDogEntity> newDogs = level.getEntities(TheCatMod.HOSTILE_DOG, box, x -> true);
			helper.assertValueEqual(newDogs.size(), 1, "new dogs");
			helper.assertValueEqual(newDogs.get(0).getIslandGeneration(), 1, "new dog generation");
			helper.assertTrue(BloodlineHandler.isStaleIslandDog(server, owner, 0), "generation-0 dog not stale");
			helper.assertValueEqual(level.getEntities(TheCatMod.BLOODLINE_CAT, box, k -> !k.isRemoved()).size(), 0, "bloodline left");

			// duplicate death callback does nothing
			AtomicInteger kills = new AtomicInteger();
			helper.assertFalse(BloodlineHandler.onBloodlineCatDied(server, owner, kittens.get(1).getStringUUID(), u -> kills.incrementAndGet()),
				"duplicate death callback reset again");
			helper.assertFalse(BloodlineHandler.checkExtinction(server, owner, u -> kills.incrementAndGet()), "re-fired");
			helper.assertValueEqual(kills.get(), 0, "player killed again");
			helper.assertValueEqual(ledger(server, owner).resets(), 1, "resets after duplicate");
		} finally {
			BloodlineRecoveryGameTest.cleanupIsland(level, l, owner);
		}
		helper.succeed();
	}

	/** Test-visible reset with a kill callback: special cat dies with no bloodline => extinct immediately, killer called once. */
	@GameTest(environment = SkyblockGateGameTest.FORCED, maxTicks = 40)
	public void extinctionCallsThePlayerKillerOnceAndRearms(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		BlockPos o = helper.absolutePos(new BlockPos(2, 190, 2));
		StarterLayout l = new StarterLayout(o.getX(), o.getY(), o.getZ());
		UUID owner = UUID.randomUUID();
		StarterKitHandler.buildWorld(level, l, owner, 0, 0F, false);
		BloodlineHandler.registerIsland(server, owner, l);
		try {
			var types = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE);
			var type = types.get(BloodlineHandler.BLOODLINE_ENDED);
			helper.assertTrue(type.isPresent(), "thecat:bloodline_ended damage type not loaded");
			helper.assertValueEqual(type.get().value().msgId(), "thecat.bloodline", "death message id");
			helper.assertTrue(type.get().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY), "bloodline death blocked by invulnerability");
			BloodlineLedger led = ledger(server, owner);
			led.markSpecialDied();
			BloodlineHandler.put(server, owner, led);
			AtomicInteger kills = new AtomicInteger();
			helper.assertTrue(BloodlineHandler.checkExtinction(server, owner, u -> {
				helper.assertValueEqual(u, owner, "killed uuid");
				kills.incrementAndGet();
			}), "reset did not run");
			helper.assertFalse(BloodlineHandler.checkExtinction(server, owner, u -> kills.incrementAndGet()), "ran twice");
			helper.assertValueEqual(kills.get(), 1, "kill callback count");
			BloodlineLedger r = ledger(server, owner);
			helper.assertTrue(r.specialAlive() && !r.extinctionFired() && !r.pendingDeath() && r.resets() == 1, "ledger " + r);
			// the old special cat is discarded; only the new one remains
			helper.assertValueEqual(level.getEntities(TheCatMod.SPECIAL_CAT, box(l), c -> !c.isRemoved()).size(), 1, "special cats");
			helper.assertValueEqual(level.getEntities(TheCatMod.HOSTILE_DOG, box(l), c -> !c.isRemoved()).size(), 1, "dogs");
		} finally {
			BloodlineRecoveryGameTest.cleanupIsland(level, l, owner);
		}
		helper.succeed();
	}
}
