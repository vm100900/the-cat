package com.thecat;

import com.thecat.block.ModBlocks;
import com.thecat.entity.HostileDogEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import com.thecat.entity.SpecialCatEntity;
import com.thecat.event.StarterKitHandler;
import com.thecat.logic.GuideBook;
import com.thecat.logic.StarterLayout;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.WrittenBookContent;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;

/**
 * The island build path (the only one: Skyblock void islands), driven through the internal, ungated build routine in
 * the ordinary gametest world: the kit and its 25x25 island are built in absolute world coordinates high above the
 * test area (the structure box is far smaller than the island), so the air under it is real open space. The tests use
 * different heights so islands never overlap. The respawn fix reads the gated island lookup, so it runs in the
 * forced-Skyblock test environment.
 */
public class StarterGameTest {
	@GameTest(maxTicks = 20)
	public void voidBuildFloatsAsIslandAndMovesWorldSpawn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		LevelData.RespawnData before = level.getRespawnData();
		BlockPos origin = helper.absolutePos(new BlockPos(2, 40, 2));
		StarterLayout l = new StarterLayout(origin.getX(), origin.getY(), origin.getZ());
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			StarterKitHandler.build(level, player, l, true);

			int h = StarterLayout.ISLAND_HALF;
			int grass = 0, body = 0;
			for (int x = l.sx - h; x <= l.sx + h; x++)
				for (int z = l.sz - h; z <= l.sz + h; z++) {
					BlockPos p = new BlockPos(x, l.sy, z);
					if (l.isGrass(x, l.sy, z)) {
						grass++;
						helper.assertTrue(level.getBlockState(p).is(Blocks.GRASS_BLOCK), "island grass missing at " + p);
						StarterLayout.Cell ch = l.chest();
						if (!(x == ch.x() && z == ch.z()))
							helper.assertTrue(level.getBlockState(p.above()).isAir() || inTreeBox(l, x, l.sy + 1, z),
								"island grass not walkable at " + p.above());
					} else {
						helper.assertTrue(level.getBlockState(p).is(ModBlocks.DOG_PEN_DIRT), "dog block bottom not dog pen dirt at " + p);
					}
					for (int dy = 1; dy <= StarterLayout.ISLAND_DEPTH; dy++) {
						BlockPos q = new BlockPos(x, l.sy - dy, z);
						helper.assertTrue(level.getBlockState(q).is(Blocks.DIRT), "island dirt body missing at " + q);
						helper.assertTrue(l.isDirtBody(x, l.sy - dy, z), "isDirtBody at " + q);
						body++;
					}
					for (int dy = StarterLayout.ISLAND_DEPTH + 1; dy <= StarterLayout.ISLAND_DEPTH + 5; dy++) {
						BlockPos q = new BlockPos(x, l.sy - dy, z);
						helper.assertTrue(level.getBlockState(q).isAir(), "block below the floating island at " + q);
					}
				}
			// ring of air just outside the island footprint at the grass and dirt levels
			for (int i = -h - 1; i <= h + 1; i++)
				for (int y = l.sy - StarterLayout.ISLAND_DEPTH; y <= l.sy; y++)
					for (BlockPos q : new BlockPos[]{new BlockPos(l.sx + i, y, l.sz - h - 1), new BlockPos(l.sx + i, y, l.sz + h + 1),
							new BlockPos(l.sx - h - 1, y, l.sz + i), new BlockPos(l.sx + h + 1, y, l.sz + i)})
						helper.assertTrue(level.getBlockState(q).isAir(), "island wider than 25x25 at " + q);
			helper.assertValueEqual(grass, l.grassCells().size(), "grass cell count");
			helper.assertValueEqual(grass, 616, "grass cells (25x25 - 3x3)");
			helper.assertValueEqual(body, l.dirtBodyCells().size(), "dirt body cell count");
			helper.assertValueEqual(body, 6250, "dirt body cells (25x25 x 10)");

			StarterLayout.Cell d = l.dog();
			for (int x = l.dogMinX(); x < l.dogMinX() + StarterLayout.DOG_CELL; x++)
				for (int y = l.dogMinY(); y < l.dogMinY() + StarterLayout.DOG_CELL; y++)
					for (int z = l.dogMinZ(); z < l.dogMinZ() + StarterLayout.DOG_CELL; z++) {
						BlockPos p = new BlockPos(x, y, z);
						boolean centre = x == d.x() && y == d.y() && z == d.z();
						helper.assertTrue(centre ? level.getBlockState(p).isAir() : level.getBlockState(p).is(ModBlocks.DOG_PEN_DIRT),
							"dog cell wrong at " + p);
						helper.assertValueEqual(l.isDogPenCell(x, y, z), !centre, "isDogPenCell at " + p);
					}
			int pen = 0;
			for (StarterLayout.Cell pc : l.dogPenCells()) {
				BlockPos p = new BlockPos(pc.x(), pc.y(), pc.z());
				helper.assertTrue(level.getBlockState(p).is(ModBlocks.DOG_PEN_DIRT), "dog pen cell not dog_pen_dirt at " + p);
				helper.assertValueEqual(BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).toString(),
					"thecat:dog_pen_dirt", "dog pen block id at " + p);
				pen++;
			}
			helper.assertValueEqual(pen, 26, "dog pen cells");
			helper.assertValueEqual(l.dogMinX(), l.sx + 4, "dog block at x sx+4..sx+6");
			BlockPos dogPos = new BlockPos(d.x(), d.y(), d.z());
			helper.assertValueEqual(level.getEntitiesOfClass(HostileDogEntity.class, new AABB(dogPos)).size(), 1, "dog in the pen hollow");

			StarterLayout.Cell c = l.chest();
			BlockPos chestPos = new BlockPos(c.x(), c.y(), c.z());
			helper.assertTrue(level.getBlockEntity(chestPos) instanceof ChestBlockEntity, "no chest");
			helper.assertTrue(level.getBlockState(chestPos.below()).is(Blocks.GRASS_BLOCK), "chest not on the grass");
			ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(chestPos);
			assertGuideBook(helper, chest.getItem(0), "slot 0");
			helper.assertTrue(chest.getItem(1).is(Items.WATER_BUCKET) && chest.getItem(1).getCount() == 1, "slot 1 not water bucket");
			helper.assertTrue(chest.getItem(2).is(Items.LAVA_BUCKET) && chest.getItem(2).getCount() == 1, "slot 2 not lava bucket");
			helper.assertTrue(chest.getItem(3).is(Items.FISHING_ROD) && chest.getItem(3).getCount() == 1, "slot 3 not fishing rod");
			helper.assertTrue(chest.getItem(4).is(Items.GRAVEL) && chest.getItem(4).getCount() == 2, "slot 4 not 2 gravel");
			int filled = 0, books = 0;
			java.util.Set<net.minecraft.world.item.Item> kinds = new java.util.HashSet<>();
			for (int i = 0; i < chest.getContainerSize(); i++) {
				helper.assertFalse(chest.getItem(i).is(Items.WOODEN_HOE), "wooden hoe in chest slot " + i);
				helper.assertFalse(chest.getItem(i).is(Items.SPRUCE_SAPLING), "sapling in chest slot " + i);
				if (!chest.getItem(i).isEmpty()) kinds.add(chest.getItem(i).getItem());
				if (!chest.getItem(i).isEmpty()) filled++;
				if (chest.getItem(i).is(Items.WRITTEN_BOOK)) books++;
			}
			helper.assertValueEqual(books, 1, "chest must hold exactly one written book");
			helper.assertValueEqual(filled, 5, "chest must hold exactly 5 stacks");
			helper.assertValueEqual(kinds, java.util.Set.of(Items.WRITTEN_BOOK, Items.WATER_BUCKET,
				Items.LAVA_BUCKET, Items.FISHING_ROD, Items.GRAVEL), "chest content set");
			ChestBlockEntity t = new ChestBlockEntity(chestPos.above(50), Blocks.CHEST.defaultBlockState());
			com.thecat.event.StarterKitHandler.fillChest(t);
			var expected = com.thecat.event.StarterKitHandler.starterItems();
			for (int i = 0; i < t.getContainerSize(); i++)
				helper.assertTrue(ItemStack.matches(t.getItem(i), i < expected.size() ? expected.get(i) : ItemStack.EMPTY),
					"fillChest slot " + i + " wrong");

			assertRealSpruce(helper, level, l, "void");

			StarterLayout.Cell sp = l.player();
			BlockPos spawn = level.getRespawnData().pos();
			helper.assertValueEqual(spawn, new BlockPos(sp.x(), sp.y(), sp.z()), "world spawn");
			helper.assertTrue(level.getBlockState(spawn.below()).is(Blocks.GRASS_BLOCK), "spawn not standing on grass");
			helper.assertTrue(level.getBlockState(spawn).isAir() && level.getBlockState(spawn.above()).isAir(), "spawn cell not clear");
			helper.assertValueEqual(player.blockPosition(), spawn, "player at the standing cell");

			AABB box = box(l);
			var cats = level.getEntitiesOfClass(SpecialCatEntity.class, box);
			var dogs = level.getEntitiesOfClass(HostileDogEntity.class, box);
			helper.assertValueEqual(cats.size(), 1, "special cats");
			StarterLayout.Cell cc = l.cat();
			helper.assertValueEqual(cats.get(0).blockPosition(), new BlockPos(cc.x(), cc.y(), cc.z()), "cat on the grass");
			helper.assertTrue(level.getBlockState(cats.get(0).blockPosition().below()).is(Blocks.GRASS_BLOCK), "cat not on grass");
			helper.assertValueEqual(dogs.size(), 1, "dogs");
			cats.forEach(e -> e.discard());
			dogs.forEach(e -> e.discard());
		} finally {
			level.setRespawnData(before);
			clear(level, l);
		}
		helper.succeed();
	}

	/** Broken-bed style death respawn in a void-like arrangement: open air is fixed, island grass and solid ground are not. */
	@GameTest(environment = SkyblockGateGameTest.FORCED, maxTicks = 20)
	public void voidRespawnFixMovesUnsafeLandingsToStandingCell(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		LevelData.RespawnData before = level.getRespawnData();
		BlockPos origin = helper.absolutePos(new BlockPos(2, 70, 2));
		StarterLayout l = new StarterLayout(origin.getX(), origin.getY(), origin.getZ());
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			StarterKitHandler.build(level, player, l, true);
			// the fix looks the island up by the player's UUID; a player without an island is never moved
			player.teleportTo(l.sx - StarterLayout.ISLAND_HALF - 1.5, l.sy + 1, l.sz + 0.5);
			helper.assertFalse(StarterKitHandler.fixRespawn(level, player), "player without an island was moved");
			com.thecat.event.IslandRegistry.putForTest(level.getServer(), player.getUUID(), 0, l.sx, l.sy, l.sz);
			StarterLayout.Cell sp = l.player();
			BlockPos cell = new BlockPos(sp.x(), sp.y(), sp.z());

			player.teleportTo(l.sx + 2.5, l.sy + 1, l.sz + 2.5); // on the grass near the centre (former cube footprint)
			helper.assertFalse(StarterKitHandler.fixRespawn(level, player), "centre grass landing was moved");

			player.teleportTo(l.sx - 6 + 0.5, l.sy + 1, l.sz + 0.5); // on the island grass
			helper.assertFalse(StarterKitHandler.fixRespawn(level, player), "island grass landing was moved");

			player.teleportTo(l.sx - StarterLayout.ISLAND_HALF + 0.5, l.sy + 1, l.sz + StarterLayout.ISLAND_HALF + 0.5); // island corner
			helper.assertFalse(StarterKitHandler.fixRespawn(level, player), "island edge landing was moved");

			player.teleportTo(l.sx - StarterLayout.ISLAND_HALF - 1.5, l.sy + 1, l.sz + 0.5); // open air beyond the island
			helper.assertTrue(StarterKitHandler.fixRespawn(level, player), "void landing not fixed");
			helper.assertValueEqual(player.blockPosition(), cell, "after void fix");

			helper.setBlock(1, 0, 1, Blocks.STONE); // a bed spot on solid ground
			BlockPos ground = helper.absolutePos(new BlockPos(1, 1, 1));
			// a bed-style respawn point there (vanilla respawned the player at it): left alone
			player.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(level.dimension(), ground, 0F, 0F), false), false);
			player.teleportTo(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5);
			helper.assertFalse(StarterKitHandler.fixRespawn(level, player), "solid-ground respawn was moved");
			helper.assertValueEqual(player.blockPosition(), ground, "solid-ground respawn position");
		} finally {
			com.thecat.event.IslandRegistry.forget(level.getServer(), player.getUUID());
			level.setRespawnData(before);
			AABB box = box(l);
			level.getEntitiesOfClass(SpecialCatEntity.class, box).forEach(e -> e.discard());
			level.getEntitiesOfClass(HostileDogEntity.class, box).forEach(e -> e.discard());
			clear(level, l);
		}
		helper.succeed();
	}

	/**
	 * Real spruce check: a spruce log column of at least 4 standing on grass at the trunk, spruce leaves around the
	 * top, every spruce log/leaf in the scanned region (the island footprint up to the box height plus one block of
	 * margin outside it) not persistent (vanilla decay), inside the island footprint and the tree box, off the dog pen and the
	 * player/cat/chest cells.
	 */
	static void assertRealSpruce(GameTestHelper helper, ServerLevel level, StarterLayout l, String mode) {
		BlockPos trunk = new BlockPos(l.treeX(), l.sy, l.treeZ());
		helper.assertTrue(level.getBlockState(trunk).is(Blocks.GRASS_BLOCK), mode + ": tree not on grass at " + trunk);
		int column = 0;
		while (level.getBlockState(trunk.above(column + 1)).is(Blocks.SPRUCE_LOG)) column++;
		helper.assertTrue(column >= 4, mode + ": spruce trunk only " + column + " logs");
		BlockPos top = trunk.above(column);
		int nearTop = 0;
		for (int dx = -1; dx <= 1; dx++)
			for (int dy = -1; dy <= 2; dy++)
				for (int dz = -1; dz <= 1; dz++)
					if (level.getBlockState(top.offset(dx, dy, dz)).is(Blocks.SPRUCE_LEAVES)) nearTop++;
		helper.assertTrue(nearTop > 0, mode + ": no spruce leaves around the trunk top " + top);
		java.util.Set<StarterLayout.Cell> special = java.util.Set.of(l.player(), l.cat(), l.chest(), l.dog());
		int logs = 0, leaves = 0, h = StarterLayout.ISLAND_HALF + 1;
		for (int x = l.sx - h; x <= l.sx + h; x++)
			for (int y = l.sy; y <= l.sy + TREE_BOX_HEIGHT + 2; y++)
				for (int z = l.sz - h; z <= l.sz + h; z++) {
					net.minecraft.world.level.block.state.BlockState st = level.getBlockState(new BlockPos(x, y, z));
					boolean log = st.is(Blocks.SPRUCE_LOG), leaf = st.is(Blocks.SPRUCE_LEAVES);
					if (!log && !leaf) continue;
					String at = mode + " " + (log ? "log" : "leaf") + " at " + x + "," + y + "," + z;
					helper.assertTrue(l.isInIslandFootprint(x, z), at + " outside the island");
					helper.assertTrue(inTreeBox(l, x, y, z), at + " outside the tree box");
					helper.assertFalse(l.isInDogCell(x, y, z), at + " in the dog pen");
					helper.assertFalse(special.contains(new StarterLayout.Cell(x, y, z)), at + " on player/cat/chest/dog");
					if (leaf) {
						helper.assertFalse(st.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT), at + " forced persistent (leaves must decay as vanilla)");
						leaves++;
					} else logs++;
				}
		helper.assertTrue(logs >= column && leaves > 0, mode + ": tree counts logs=" + logs + " leaves=" + leaves);
		TheCatMod.LOGGER.info("thecat gametest: {} spruce at {} has {} logs (trunk {}) and {} leaves", mode, trunk, logs, column, leaves);
	}

	/** Test-only bound that contains any vanilla spruce (foliage radius <= 3, height <= ~11) around the trunk. */
	static final int TREE_BOX_RADIUS = 4, TREE_BOX_HEIGHT = 14;

	static boolean inTreeBox(StarterLayout l, int x, int y, int z) {
		return Math.abs(x - l.treeX()) <= TREE_BOX_RADIUS && Math.abs(z - l.treeZ()) <= TREE_BOX_RADIUS
			&& y > l.sy && y <= l.sy + TREE_BOX_HEIGHT;
	}

	private static AABB box(StarterLayout l) {
		int r = StarterLayout.ISLAND_HALF + 1;
		return new AABB(l.sx - r, l.sy - StarterLayout.ISLAND_DEPTH - 1, l.sz - r, l.sx + r + 1, l.sy + TREE_BOX_HEIGHT + 3, l.sz + r + 1);
	}

	private static void clear(ServerLevel level, StarterLayout l) {
		int r = StarterLayout.ISLAND_HALF;
		for (int x = l.sx - r; x <= l.sx + r; x++)
			for (int y = l.sy - StarterLayout.ISLAND_DEPTH; y < l.sy + TREE_BOX_HEIGHT + 3; y++)
				for (int z = l.sz - r; z <= l.sz + r; z++) {
					BlockPos p = new BlockPos(x, y, z);
					level.removeBlockEntity(p);
					level.setBlock(p, Blocks.AIR.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
				}
	}

	static void assertGuideBook(GameTestHelper helper, ItemStack stack, String where) {
		helper.assertTrue(stack.is(Items.WRITTEN_BOOK) && stack.getCount() == 1, where + " not a written book");
		WrittenBookContent c = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
		helper.assertTrue(c != null, where + " book has no written_book_content");
		helper.assertValueEqual(c.title().raw(), GuideBook.TITLE, where + " book title");
		helper.assertTrue(c.title().filtered().isEmpty(), where + " title must have no filtered variant");
		helper.assertValueEqual(c.author(), GuideBook.AUTHOR, where + " book author");
		helper.assertTrue(c.resolved(), where + " book must be marked resolved");
		helper.assertValueEqual(c.generation(), 0, where + " book generation");
		java.util.List<String> want = GuideBook.pages();
		helper.assertValueEqual(c.pages().size(), want.size(), where + " page count");
		for (int i = 0; i < want.size(); i++)
			helper.assertValueEqual(c.pages().get(i).raw().getString(), want.get(i), where + " page " + i);
	}

	/** GuideBook mirrors vanilla limits and entity constants without importing them; keep them equal. */
	@GameTest(maxTicks = 1)
	public void guideBookConstantsMatchGame(GameTestHelper helper) {
		helper.assertValueEqual(GuideBook.TITLE_MAX_LENGTH, WrittenBookContent.TITLE_MAX_LENGTH, "title limit");
		helper.assertValueEqual(GuideBook.MAX_PAGES, net.minecraft.world.item.component.WritableBookContent.MAX_PAGES, "page count limit");
		helper.assertTrue(GuideBook.MAX_PAGE_CHARS <= net.minecraft.world.item.component.WritableBookContent.PAGE_EDIT_LENGTH, "page char limit");
		helper.assertValueEqual((double) GuideBook.CAT_MAX_HEALTH, SpecialCatEntity.MAX_HEALTH, "cat max health");
		helper.assertValueEqual(GuideBook.SLEEP_TICKS, HostileDogEntity.SLEEP_TICKS, "bone sleep ticks");
		helper.assertValueEqual(GuideBook.BLOODLINE_KITTENS, SpecialCatEntity.BLOODLINE_KITTENS, "bloodline kittens");
		helper.assertValueEqual(GuideBook.TICKS_PER_SECOND, net.minecraft.SharedConstants.TICKS_PER_SECOND, "ticks per second");
		helper.assertValueEqual((double) GuideBook.PRIZE_RANGE, com.thecat.event.SleepPrizeHandler.CAT_RANGE, "prize range");
		ItemStack a = StarterKitHandler.guideBook();
		assertGuideBook(helper, a, "guideBook()");
		helper.assertTrue(ItemStack.matches(a, StarterKitHandler.starterItems().get(0)), "starterItems()[0] is the guide book");
		helper.succeed();
	}
}
