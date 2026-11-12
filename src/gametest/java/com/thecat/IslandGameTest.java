package com.thecat;

import com.thecat.entity.BloodlineCatEntity;
import com.thecat.entity.HostileDogEntity;
import com.thecat.entity.SpecialCatEntity;
import com.thecat.event.BloodlineHandler;
import com.thecat.event.IslandRegistry;
import com.thecat.event.StarterKitHandler;
import com.thecat.logic.BloodlineLedger;
import com.thecat.logic.IslandSlotBook;
import com.thecat.logic.IslandSlots;
import com.thecat.logic.StarterLayout;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Per-player islands. Two owners (B is an in-level mock ServerPlayer so the respawn lookup can be driven) get slots 0
 * and 1 of a private slot book whose base sits near the top of the world above this test, so both islands (one grid
 * pitch apart) float in open air above every other test's island. The book's entries are also written to the
 * world-level registry, which the rescue, respawn and reset lookups read by UUID. The two-island test uses the gated
 * entry points (slot allocation, ledger, reset, respawn lookup), so it runs in the forced-Skyblock test environment.
 */
public class IslandGameTest {
	private static AABB box(StarterLayout l) {
		int h = StarterLayout.ISLAND_HALF;
		return new AABB(l.sx - h, l.clearMinY(), l.sz - h, l.sx + h + 1, l.clearMaxY() + 1, l.sz + h + 1);
	}

	/** Every non-air block in the island's clear box (position -> state). */
	private static Map<BlockPos, BlockState> blocks(ServerLevel level, StarterLayout l) {
		Map<BlockPos, BlockState> out = new HashMap<>();
		int h = StarterLayout.ISLAND_HALF;
		for (int x = l.sx - h; x <= l.sx + h; x++)
			for (int z = l.sz - h; z <= l.sz + h; z++)
				for (int y = l.clearMinY(); y <= l.clearMaxY(); y++) {
					BlockPos p = new BlockPos(x, y, z);
					BlockState st = level.getBlockState(p);
					if (!st.isAir()) out.put(p, st);
				}
		return out;
	}

	private static ChestBlockEntity chest(ServerLevel level, StarterLayout l) {
		StarterLayout.Cell c = l.chest();
		return level.getBlockEntity(new BlockPos(c.x(), c.y(), c.z())) instanceof ChestBlockEntity ch ? ch : null;
	}

	private static List<ItemStack> items(ChestBlockEntity chest) {
		List<ItemStack> out = new java.util.ArrayList<>();
		for (int i = 0; i < chest.getContainerSize(); i++) out.add(chest.getItem(i).copy());
		return out;
	}

	private static boolean sameItems(List<ItemStack> a, List<ItemStack> b) {
		if (a.size() != b.size()) return false;
		for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
		return true;
	}

	/**
	 * Forces every chunk under an island that is not force-loaded yet and returns exactly those, so the release never
	 * drops a force-load another test (or the framework) holds: island B lies one pitch away, over a neighbouring test's
	 * area, and releasing that shared chunk stopped the neighbour's entities from ticking.
	 */
	private static java.util.List<long[]> forceChunks(ServerLevel level, StarterLayout l) {
		java.util.List<long[]> mine = new java.util.ArrayList<>();
		int h = StarterLayout.ISLAND_HALF;
		for (int cx = (l.sx - h) >> 4; cx <= (l.sx + h) >> 4; cx++)
			for (int cz = (l.sz - h) >> 4; cz <= (l.sz + h) >> 4; cz++)
				if (!level.getForceLoadedChunks().contains(net.minecraft.world.level.ChunkPos.pack(cx, cz))) {
					level.setChunkForced(cx, cz, true);
					mine.add(new long[]{cx, cz});
				}
		return mine;
	}

	private static void release(ServerLevel level, java.util.List<long[]> mine) {
		for (long[] c : mine) level.setChunkForced((int) c[0], (int) c[1], false);
	}

	private static boolean entityTicking(ServerLevel level, StarterLayout l) {
		int h = StarterLayout.ISLAND_HALF;
		for (int x = l.sx - h; x <= l.sx + h + 15; x += 16)
			for (int z = l.sz - h; z <= l.sz + h + 15; z += 16)
				if (!level.isPositionEntityTicking(new BlockPos(Math.min(x, l.sx + h), l.sy, Math.min(z, l.sz + h)))) return false;
		return true;
	}

	/**
	 * Island B lies one pitch (64 blocks) away from this test's own area, in chunks that need not be entity-ticking:
	 * a fresh entity added there sits in a hidden entity section and area queries do not see it (the observed flake:
	 * "dogs on B: 0 on tick 0"). Both islands' chunks are force-loaded and the test waits until they are
	 * entity-ticking before building, then releases them.
	 */
	@GameTest(environment = SkyblockGateGameTest.FORCED, maxTicks = 200)
	public void twoPlayersGetSeparateIslandsAndResetsStayOnTheirOwn(GameTestHelper helper) {
		ServerLevel lvl = helper.getLevel();
		BlockPos h0 = helper.absolutePos(new BlockPos(2, 0, 2));
		int[] o1 = IslandSlots.offset(1);
		int y0 = lvl.getMaxY() - StarterLayout.TREE_CLEARANCE_HEIGHT - 2;
		StarterLayout fa = new StarterLayout(h0.getX(), y0, h0.getZ()), fb = new StarterLayout(h0.getX() + o1[0], y0, h0.getZ() + o1[1]);
		java.util.List<long[]> forced = new java.util.ArrayList<>(forceChunks(lvl, fa));
		forced.addAll(forceChunks(lvl, fb));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(entityTicking(lvl, fa) && entityTicking(lvl, fb), "island chunks not entity-ticking yet"))
			.thenExecute(() -> {
				try {
					twoPlayersBody(helper);
				} finally {
					release(lvl, forced);
				}
			})
			.thenSucceed();
	}

	private void twoPlayersBody(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		BlockPos here = helper.absolutePos(new BlockPos(2, 0, 2));
		BlockPos base = new BlockPos(here.getX(), level.getMaxY() - StarterLayout.TREE_CLEARANCE_HEIGHT - 2, here.getZ());
		ServerPlayer playerB = helper.makeMockServerPlayerInLevel();
		UUID a = UUID.randomUUID(), b = playerB.getUUID();
		IslandSlotBook book = new IslandSlotBook();
		java.util.function.Consumer<IslandSlotBook> save = bk -> bk.entries().forEach((k, v) ->
			IslandRegistry.putForTest(server, UUID.fromString(k), v.slot(), v.x(), v.y(), v.z()));
		java.util.function.Function<IslandSlotBook.Entry, StarterLayout> inTheAir = e -> new StarterLayout(e.x(), e.y(), e.z());
		StarterLayout la = new StarterLayout(base.getX(), base.getY(), base.getZ());
		int[] off = IslandSlots.offset(1);
		StarterLayout lb = new StarterLayout(base.getX() + off[0], base.getY(), base.getZ() + off[1]);
		net.minecraft.world.level.storage.LevelData.RespawnData spawnBefore = level.getRespawnData(); // slot 0 moves it
		try {
			helper.assertTrue(blocks(level, la).isEmpty() && blocks(level, lb).isEmpty(), "island boxes not empty before the build");

			var startA = StarterKitHandler.startIsland(level, a, book, save, base, 0F, inTheAir);
			helper.assertTrue(startA.built(), "A not built");
			helper.assertValueEqual(level.getRespawnData().pos(), new BlockPos(la.player().x(), la.player().y(), la.player().z()),
				"slot 0 moves the world spawn to its standing cell");
			level.setRespawnData(spawnBefore);
			helper.assertValueEqual(startA.entry().slot(), 0, "A slot");
			helper.assertValueEqual(book.nextSlot(), 1, "next slot after A");
			ChestBlockEntity chestA = chest(level, la);
			helper.assertTrue(chestA != null, "A has no chest");
			chestA.setItem(10, new ItemStack(Items.DIAMOND, 7)); // A's own change, must survive B's build and reset
			List<ItemStack> itemsA = items(chestA);

			BlockPos movedSpawn = base.offset(500, 0, 500); // a later world spawn change never moves the grid
			var startB = StarterKitHandler.startIsland(level, b, book, save, movedSpawn, 0F, inTheAir);
			helper.assertValueEqual(startB.entry().slot(), 1, "B slot");
			helper.assertValueEqual(startB.layout().sx, lb.sx, "B origin x");
			helper.assertValueEqual(startB.layout().sz, lb.sz, "B origin z");

			// block sets: disjoint, each inside its own footprint, open air across the gap
			Map<BlockPos, BlockState> blocksA = blocks(level, la), blocksB = blocks(level, lb);
			helper.assertTrue(blocksA.size() > 6000 && blocksB.size() > 6000, "islands missing: " + blocksA.size() + " / " + blocksB.size());
			for (BlockPos p : blocksA.keySet()) helper.assertFalse(blocksB.containsKey(p), "block in both islands at " + p);
			for (int x = la.sx + StarterLayout.ISLAND_HALF + 1; x < lb.sx - StarterLayout.ISLAND_HALF; x++)
				for (int y = la.clearMinY(); y <= la.clearMaxY(); y++)
					helper.assertTrue(level.getBlockState(new BlockPos(x, y, la.sz)).isAir(), "gap not open at x " + x + " y " + y);
			helper.assertValueEqual(lb.sx - StarterLayout.ISLAND_HALF - (la.sx + StarterLayout.ISLAND_HALF) - 1, IslandSlots.ISLAND_GAP, "gap width");

			for (StarterLayout l : List.of(la, lb)) {
				UUID owner = l == la ? a : b;
				List<SpecialCatEntity> cats = level.getEntities(TheCatMod.SPECIAL_CAT, box(l), c -> true);
				helper.assertValueEqual(cats.size(), 1, "special cats on " + owner);
				helper.assertValueEqual(cats.get(0).getOwnerReference().getUUID(), owner, "cat owner");
				List<HostileDogEntity> dogs = level.getEntities(TheCatMod.HOSTILE_DOG, box(l), d -> true);
				StarterLayout.Cell dc = l.dog();
				BlockPos dp = new BlockPos(dc.x(), dc.y(), dc.z());
				helper.assertValueEqual(dogs.size(), 1, "dogs on " + owner + " (entity ticking at the pen: "
					+ level.isPositionEntityTicking(dp) + ", cat cell: " + level.isPositionEntityTicking(cats.get(0).blockPosition())
					+ ", dog chunk " + (dp.getX() >> 4) + "," + (dp.getZ() >> 4) + ")");
				helper.assertValueEqual(dogs.get(0).getIslandOwner(), owner, "dog owner");
				StarterGameTest.assertGuideBook(helper, chest(level, l).getItem(0), "chest of " + owner);
			}
			helper.assertTrue(sameItems(items(chest(level, la)), itemsA), "A's chest changed by B's build");

			// rejoin keeps the slot and builds nothing
			int before = level.getEntities(TheCatMod.SPECIAL_CAT, box(la), c -> true).size();
			var again = StarterKitHandler.startIsland(level, a, book, save, movedSpawn, 0F, inTheAir);
			helper.assertFalse(again.built(), "rejoin rebuilt A");
			helper.assertValueEqual(again.entry(), startA.entry(), "rejoin entry");
			helper.assertValueEqual(book.nextSlot(), 2, "rejoin allocated a slot");
			helper.assertValueEqual(level.getEntities(TheCatMod.SPECIAL_CAT, box(la), c -> true).size(), before, "rejoin added a cat");
			helper.assertValueEqual(IslandRegistry.entry(server, a), startA.entry(), "world-level entry of A");

			// lookups by UUID
			BlockPos cellA = new BlockPos(la.player().x(), la.player().y(), la.player().z());
			BlockPos cellB = new BlockPos(lb.player().x(), lb.player().y(), lb.player().z());
			helper.assertValueEqual(IslandRegistry.standingCell(server, a), cellA, "A standing cell");
			helper.assertValueEqual(IslandRegistry.standingCell(server, b), cellB, "B standing cell");
			SpecialCatEntity catA = level.getEntities(TheCatMod.SPECIAL_CAT, box(la), c -> true).get(0);
			SpecialCatEntity catB = level.getEntities(TheCatMod.SPECIAL_CAT, box(lb), c -> true).get(0);
			helper.assertValueEqual(catB.rescueAnchor(level), cellB, "B's cat rescue anchor");
			helper.assertValueEqual(catA.rescueAnchor(level), cellA, "A's cat rescue anchor");
			BlockPos landB = catB.rescueLanding(level);
			helper.assertTrue(lb.isInIslandFootprint(landB.getX(), landB.getZ()), "B's cat lands off B's island: " + landB);

			// respawn: B landing in the void next to A's island, or on A's island, goes to B's own standing cell
			playerB.teleportTo(la.sx - StarterLayout.ISLAND_HALF - 2.5, la.sy + 1, la.sz + 0.5);
			helper.assertTrue(StarterKitHandler.fixRespawn(level, playerB), "B's void landing not fixed");
			helper.assertValueEqual(playerB.blockPosition(), cellB, "B respawned off their island");
			playerB.teleportTo(la.sx - 5.5, la.sy + 1, la.sz + 3.5);
			helper.assertTrue(StarterKitHandler.fixRespawn(level, playerB), "B left on A's island (world spawn fallback)");
			helper.assertValueEqual(playerB.blockPosition(), cellB, "B after the world-spawn fallback");
			playerB.teleportTo(lb.sx - 5.5, lb.sy + 1, lb.sz + 3.5);
			helper.assertFalse(StarterKitHandler.fixRespawn(level, playerB), "B moved while on their own island");

			// reset of B only
			HostileDogEntity dogA = level.getEntities(TheCatMod.HOSTILE_DOG, box(la), d -> true).get(0);
			HostileDogEntity oldDogB = level.getEntities(TheCatMod.HOSTILE_DOG, box(lb), d -> true).get(0);
			BlockPos junk = new BlockPos(lb.sx + 2, lb.sy + 1, lb.sz + 3);
			level.setBlock(junk, Blocks.COBBLESTONE.defaultBlockState(), 3);
			ItemEntity drop = new ItemEntity(level, lb.sx + 2.5, lb.sy + 1, lb.sz + 2.5, new ItemStack(Items.DIAMOND));
			level.addFreshEntity(drop);
			BloodlineCatEntity strayA = TheCatMod.BLOODLINE_CAT.create(level, EntitySpawnReason.EVENT);
			strayA.snapTo(lb.sx - 3.5, lb.sy + 1, lb.sz - 3.5, 0F, 0F);
			strayA.bindToOwner(a);
			level.addFreshEntity(strayA);
			BloodlineLedger ledA = BloodlineHandler.get(server, a);
			ledA.addBloodline(strayA.getStringUUID());
			BloodlineHandler.put(server, a, ledA);
			Map<BlockPos, BlockState> snapA = blocks(level, la);
			List<ItemStack> chestBefore = items(chest(level, la));
			String ledgerA = BloodlineHandler.get(server, a).serialize();
			var catAPos = catA.position();
			var dogAPos = dogA.position();

			BloodlineLedger ledB = BloodlineHandler.get(server, b);
			ledB.advanceReset(BloodlineLedger.ResetStage.PENDING);
			BloodlineHandler.put(server, b, ledB);
			helper.assertTrue(BloodlineHandler.tracksDeaths(server, a), "B's pending reset suppresses A's death handling");
			helper.assertFalse(BloodlineHandler.tracksDeaths(server, b), "B's own discards not suppressed");
			AtomicInteger kills = new AtomicInteger();
			BloodlineHandler.setKillerForTest(b, u -> kills.incrementAndGet());
			BloodlineHandler.resetIsland(server, b, null);

			BloodlineLedger afterB = BloodlineHandler.get(server, b);
			helper.assertTrue(!afterB.resetPending() && afterB.resets() == 1 && afterB.specialAlive(), "B ledger " + afterB);
			helper.assertValueEqual(kills.get(), 1, "B killed once");
			helper.assertValueEqual(BloodlineHandler.get(server, a).serialize(), ledgerA, "A's ledger changed");
			helper.assertValueEqual(BloodlineHandler.get(server, a).resets(), 0, "A reset");
			helper.assertTrue(blocks(level, la).equals(snapA), "A's blocks changed by B's reset");
			helper.assertTrue(sameItems(items(chest(level, la)), chestBefore), "A's chest changed by B's reset");
			helper.assertTrue(sameItems(chestBefore, itemsA), "A's chest lost its own items");
			helper.assertTrue(!catA.isRemoved() && catA.position().equals(catAPos), "A's cat touched");
			helper.assertTrue(!dogA.isRemoved() && dogA.position().equals(dogAPos), "A's dog touched");
			helper.assertFalse(strayA.isRemoved(), "A's kitten in B's box was discarded by B's reset");
			helper.assertTrue(oldDogB.isRemoved() && catB.isRemoved() && drop.isRemoved(), "B's old entities left");
			helper.assertTrue(level.getBlockState(junk).isAir(), "B's junk survived the reset");
			List<SpecialCatEntity> newCatsB = level.getEntities(TheCatMod.SPECIAL_CAT, box(lb), c -> !c.isRemoved());
			helper.assertValueEqual(newCatsB.size(), 1, "B's new cats");
			helper.assertValueEqual(newCatsB.get(0).getOwnerReference().getUUID(), b, "B's new cat owner");
			List<HostileDogEntity> newDogsB = level.getEntities(TheCatMod.HOSTILE_DOG, box(lb), d -> !d.isRemoved());
			helper.assertValueEqual(newDogsB.size(), 1, "B's new dogs");
			helper.assertValueEqual(newDogsB.get(0).getIslandGeneration(), 1, "B's new dog generation");
			StarterGameTest.assertGuideBook(helper, chest(level, lb).getItem(0), "B's rebuilt chest");
			helper.assertValueEqual(level.getEntities(TheCatMod.SPECIAL_CAT, box(la), c -> !c.isRemoved()).size(), 1, "A's cats");
			helper.assertValueEqual(level.getEntities(TheCatMod.HOSTILE_DOG, box(la), d -> !d.isRemoved()).size(), 1, "A's dogs");

			// A's removal handling still works: the stray kitten's discard is A's death
			strayA.discard();
			helper.assertFalse(BloodlineHandler.get(server, a).bloodline().contains(strayA.getStringUUID()), "A's kitten removal not handled");
		} finally {
			level.setRespawnData(spawnBefore);
			BloodlineRecoveryGameTest.cleanupIsland(level, la, a);
			BloodlineRecoveryGameTest.cleanupIsland(level, lb, b);
			IslandRegistry.forget(server, a);
			IslandRegistry.forget(server, b);
		}
	}

	private static final UUID NOBODY = new UUID(0, 0);

	private static SpecialCatEntity ownedCat(GameTestHelper helper, BlockPos at, UUID owner) {
		SpecialCatEntity c = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, at);
		c.setTame(true, true);
		c.setOwnerReference(EntityReference.of(owner));
		return c;
	}

	private static BloodlineCatEntity ownedKitten(GameTestHelper helper, BlockPos at, UUID owner) {
		BloodlineCatEntity k = helper.spawnWithNoFreeWill(TheCatMod.BLOODLINE_CAT, at);
		k.bindToOwner(owner);
		return k;
	}

	/** Barrier ring on the edge of the 8x8 area, 3 high (see-through, so line of sight inside is kept). */
	private static void walls(GameTestHelper helper) {
		for (int i = 0; i < 8; i++)
			for (int y = 1; y <= 3; y++) {
				helper.setBlock(i, y, 0, Blocks.BARRIER);
				helper.setBlock(i, y, 7, Blocks.BARRIER);
				helper.setBlock(0, y, i, Blocks.BARRIER);
				helper.setBlock(7, y, i, Blocks.BARRIER);
			}
	}

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 8; x++)
			for (int z = 0; z < 8; z++) helper.setBlock(x, 0, z, Blocks.STONE);
	}

	/**
	 * A's dog never targets B's cats (special and bloodline) although they are the nearest, in plain sight and well
	 * within 32 blocks; it does pick A's own kitten, further away.
	 */
	@GameTest(maxTicks = 200)
	public void dogHuntsOnlyItsOwnersCats(GameTestHelper helper) {
		floor(helper);
		walls(helper); // the free-willed dog has nothing to hunt for 60 ticks: keep him from strolling into other tests
		UUID a = UUID.randomUUID(), b = UUID.randomUUID();
		SpecialCatEntity catB = ownedCat(helper, new BlockPos(4, 1, 4), b);
		BloodlineCatEntity kittenB = ownedKitten(helper, new BlockPos(3, 1, 2), b);
		HostileDogEntity dog = helper.spawn(TheCatMod.HOSTILE_DOG, new BlockPos(2, 1, 4));
		dog.setIsland(a, 0);
		helper.assertFalse(dog.huntsCat(catB) || dog.huntsCat(kittenB), "dog accepts B's cats");
		HostileDogEntity unlinked = TheCatMod.HOSTILE_DOG.create(helper.getLevel(), EntitySpawnReason.EVENT);
		helper.assertTrue(unlinked.huntsCat(catB) && unlinked.huntsCat(kittenB), "an unlinked dog still hunts any special cat");
		BloodlineCatEntity[] kittenA = {null};
		helper.onEachTick(() -> {
			helper.assertTrue(dog.getTarget() != catB && dog.getTarget() != kittenB, "A's dog targets B's cat: " + dog.getTarget());
			if (helper.getTick() == 60) kittenA[0] = ownedKitten(helper, new BlockPos(6, 1, 6), a);
		});
		helper.succeedWhen(() -> {
			helper.assertTrue(kittenA[0] != null, "waiting for A's kitten");
			helper.assertTrue(dog.getTarget() == kittenA[0], "A's dog does not hunt A's kitten: " + dog.getTarget()
				+ " kitten " + kittenA[0] + " alive " + kittenA[0].isAlive() + " dog at " + dog.position() + " asleep " + dog.isAsleep() + " dog ticks " + dog.tickCount + " entity ticking " + helper.getLevel().isPositionEntityTicking(dog.blockPosition()));
			helper.assertTrue(catB.isAlive() && kittenB.isAlive(), "B's cats hurt");
			// an awake dog left in this area would block the "no awake dog within 16" regeneration of a neighbour test
			dog.discard();
			catB.discard();
			kittenB.discard();
			kittenA[0].discard();
		});
	}

	/**
	 * Regeneration is stopped only by an awake dog that hunts this cat: the owner's own dog and an unlinked dog do,
	 * another player's dog (same distance) does not, and a cat without an owner is stopped by an unlinked dog but not
	 * by a linked one (that dog hunts only its own player's cats).
	 */
	@GameTest(maxTicks = 5)
	public void onlyADogThatHuntsTheCatStopsRegeneration(GameTestHelper helper) {
		// on a platform at relative y 120: more than 16 blocks from every other test's floor dogs and island dogs
		// (island dogs stand at relative y 101 and 141), so only this test's dog is in range
		int py = 120;
		for (int x = 0; x < 8; x++)
			for (int z = 0; z < 8; z++) helper.setBlock(x, py - 1, z, Blocks.STONE);
		UUID a = UUID.randomUUID(), b = UUID.randomUUID();
		SpecialCatEntity catA = ownedCat(helper, new BlockPos(4, py, 4), a);
		SpecialCatEntity stray = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, new BlockPos(4, py, 2));
		HostileDogEntity dog = helper.spawnWithNoFreeWill(TheCatMod.HOSTILE_DOG, new BlockPos(1, py, 4));
		dog.setIsland(b, 0);
		try {
			helper.assertTrue(catA.canRegenerate(), "another player's awake dog stops A's regeneration");
			helper.assertTrue(stray.canRegenerate(), "a linked dog stops an ownerless cat's regeneration");
			dog.setIsland(a, 0);
			helper.assertFalse(catA.canRegenerate(), "A's own awake dog does not stop A's regeneration");
			dog.setIsland(null, 0);
			helper.assertFalse(catA.canRegenerate(), "an unlinked awake dog does not stop an owned cat's regeneration");
			helper.assertFalse(stray.canRegenerate(), "an unlinked awake dog does not stop an ownerless cat's regeneration");
			dog.sleep(100);
			helper.assertTrue(catA.canRegenerate() && stray.canRegenerate(), "a sleeping dog stops regeneration");
		} finally {
			dog.discard();
			catA.discard();
			stray.discard();
			for (int x = 0; x < 8; x++)
				for (int z = 0; z < 8; z++) helper.setBlock(x, py - 1, z, Blocks.AIR);
		}
		helper.succeed();
	}

	/** The dog's rescue goes to a special cat of his own player, never to another player's nearer cat. */
	@GameTest(maxTicks = 5)
	public void dogRescueGoesToItsOwnersCat(GameTestHelper helper) {
		floor(helper);
		UUID a = UUID.randomUUID(), b = UUID.randomUUID();
		ownedCat(helper, new BlockPos(3, 1, 4), b);
		SpecialCatEntity catA = ownedCat(helper, new BlockPos(6, 1, 6), a);
		HostileDogEntity dog = helper.spawnWithNoFreeWill(TheCatMod.HOSTILE_DOG, new BlockPos(1, 1, 1));
		dog.setIsland(a, 0);
		dog.rescue(helper.getLevel());
		helper.assertTrue(dog.position().distanceTo(catA.position()) < 0.01, "dog not rescued to A's cat: " + dog.position());
		HostileDogEntity stranger = helper.spawnWithNoFreeWill(TheCatMod.HOSTILE_DOG, new BlockPos(1, 1, 6));
		stranger.setIsland(NOBODY, 0); // linked to a player with no cat and no island: no other player's cat either
		stranger.rescue(helper.getLevel());
		helper.assertFalse(helper.getLevel().getEntities(TheCatMod.SPECIAL_CAT, c -> c.position().distanceTo(stranger.position()) < 0.01).stream()
			.anyMatch(c -> c.getOwnerReference() != null && !NOBODY.equals(c.getOwnerReference().getUUID())), "rescued to another player's cat");
		// it may now stand at the world spawn column, outside this test: remove it this tick so the awake dog never
		// sits next to another test's cat (it blocked CatDayGameTest.regenerationRules' "no awake dog near" check)
		stranger.discard();
		dog.discard();
		helper.getLevel().getEntities(TheCatMod.SPECIAL_CAT, c -> c.getOwnerReference() != null
			&& (a.equals(c.getOwnerReference().getUUID()) || b.equals(c.getOwnerReference().getUUID()))).forEach(c -> c.discard());
		helper.succeed();
	}
}
