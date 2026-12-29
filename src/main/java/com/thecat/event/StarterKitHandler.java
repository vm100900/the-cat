package com.thecat.event;

import com.mojang.serialization.Codec;
import com.thecat.TheCatMod;
import com.thecat.block.ModBlocks;
import com.thecat.entity.HostileDogEntity;
import com.thecat.entity.SpecialCatEntity;
import com.thecat.logic.GuideBook;
import com.thecat.logic.StarterLayout;
import com.thecat.logic.BloodlineLedger;
import com.thecat.logic.IslandRespawn;
import com.thecat.logic.IslandSlotBook;
import java.util.ArrayList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.component.WrittenBookContent;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.thecat.compat.TreeFeatureCompat;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelData;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;

/**
 * First join only, and only in a Skyblock world ({@link SkyblockWorld#isSkyblock}): a grass island floating in the void
 * at the player's own slot, with the player, tamed cat and chest on the grass, plus the hostile dog sealed in his dog
 * pen dirt block. In any other world the join only sends one chat line ({@link SkyblockWorld#notSkyblockMessage}).
 */
public final class StarterKitHandler {
	/** Persistent per-player flag, kept across death. Saved as a Fabric attachment on the player. */
	public static final AttachmentType<Boolean> STARTED = AttachmentRegistry.<Boolean>builder()
		.persistent(Codec.BOOL)
		.copyOnDeath()
		.buildAndRegister(Identifier.fromNamespaceAndPath(TheCatMod.MOD_ID, "thecat_started"));

	private StarterKitHandler() {}

	public static void register() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (joinKitEnabled) onJoin(handler.getPlayer());
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> onRespawn(newPlayer, alive));
	}

	/**
	 * Respawn hook (gated): a death respawn into the overworld of a Skyblock world, of a player who has their own
	 * island, see {@link IslandRespawn}. Outside a Skyblock world, for players without an island, for non-death
	 * respawns ({@code alive}, e.g. leaving the End) and for other dimensions nothing happens. Returns true when the
	 * player was moved. Public for gametests; never throws.
	 */
	public static boolean onRespawn(ServerPlayer player, boolean alive) {
		if (alive) return false;
		try {
			var server = player.level().getServer();
			if (!SkyblockWorld.isSkyblock(server)) return false;
			ServerLevel level = server.overworld();
			if (player.level() != level) return false;
			return fixRespawn(level, player);
		} catch (RuntimeException e) {
			TheCatMod.LOGGER.error("thecat: respawn check for {} failed", player.getName().getString(), e);
			return false;
		}
	}

	/** Blocks a respawn may land away from the respawn point and still count as "at the respawn point" (beds). */
	static final int RESPAWN_POINT_SLACK = 4;

	/**
	 * World-facing half of the respawn rule (behind the gate of {@link #onRespawn}); the player's own island is looked
	 * up by UUID ({@link IslandRegistry#standingCell}, itself empty outside a Skyblock world). Moves the player to their
	 * own standing cell when {@link IslandRespawn} says so and the cell is free. Returns true when the player was moved.
	 */
	public static boolean fixRespawn(ServerLevel level, ServerPlayer player) {
		BlockPos cell = IslandRegistry.standingCell(level.getServer(), player.getUUID());
		if (cell == null) return false;
		BlockPos feet = player.blockPosition();
		boolean solidBelow = false;
		for (int dy = 1; dy <= StarterLayout.SAFE_DROP && !solidBelow; dy++) {
			BlockPos p = feet.below(dy);
			solidBelow = !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
		}
		StarterLayout own = StarterLayout.fromSpawnCell(cell.getX(), cell.getY(), cell.getZ());
		boolean onOwn = own.isInIslandFootprint(feet.getX(), feet.getZ())
			&& feet.getY() > own.clearMinY() && feet.getY() <= own.clearMaxY();
		ServerPlayer.RespawnConfig cfg = player.getRespawnConfig();
		boolean personal = cfg == null || cfg.respawnData().dimension() != level.dimension()
			|| cfg.respawnData().pos().equals(cell)
			|| cfg.respawnData().pos().distManhattan(feet) > RESPAWN_POINT_SLACK * 3;
		if (!IslandRespawn.moveToOwnIsland(true, StarterLayout.isUnsafeLanding(solidBelow), onOwn, personal)) return false;
		if (!level.getBlockState(cell).isAir() || !level.getBlockState(cell.above()).isAir()) {
			TheCatMod.LOGGER.warn("thecat: respawn of {} should go to their island but the standing cell at {} is blocked",
				player.getName().getString(), cell);
			return false;
		}
		player.teleportTo(level, cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5, java.util.Set.of(),
			player.getYRot(), player.getXRot(), true);
		player.resetFallDistance();
		return true;
	}

	/**
	 * Personal respawn point: the player's own standing cell in the overworld, forced (vanilla respawns there when the
	 * two cells are free; a bed set later replaces it, as in vanilla). Uses ServerPlayer.setRespawnPosition(RespawnConfig).
	 */
	public static void setPersonalRespawn(ServerPlayer player, BlockPos cell, float yaw) {
		player.setRespawnPosition(new ServerPlayer.RespawnConfig(
			LevelData.RespawnData.of(net.minecraft.world.level.Level.OVERWORLD, cell, yaw, 0.0F), true), false);
	}

	/**
	 * Once per player: true the first time (and sets the persistent STARTED flag), false afterwards. The flag is set
	 * before the build so a failed build costs the kit once rather than stacking islands on every join.
	 */
	public static boolean markStarted(ServerPlayer player) {
		if (Boolean.TRUE.equals(player.getAttached(STARTED))) return false;
		player.setAttached(STARTED, Boolean.TRUE);
		return true;
	}

	/**
	 * False only in the gametest server (set by the gametest mod's initializer): the helper's in-level mock players go
	 * through the join event, and the first-join kit would build a full island at the world spawn on every one of
	 * them, burying whatever tests run there. The kit itself is tested through build/buildWorld and markStarted.
	 */
	private static volatile boolean joinKitEnabled = true;

	public static void disableJoinKitForGameTests() {
		joinKitEnabled = false;
		TheCatMod.LOGGER.info("thecat: first-join starter kit disabled for the gametest server");
	}

	/**
	 * The join handler (gated; public for gametests with real ServerPlayers). Not a Skyblock world: the player gets
	 * the one "only works in Skyblock worlds" chat line and nothing else happens (no island, ledger, pending death,
	 * respawn point or world spawn change). Skyblock: a death left pending while offline is applied, then
	 * {@link #joinIsland}. Returns true when the world is Skyblock. Called once per join by the JOIN event, so the
	 * message is sent once per join.
	 */
	public static boolean onJoin(ServerPlayer player) {
		if (!SkyblockWorld.isSkyblock(player.level().getServer())) {
			SkyblockWorld.tellNotSkyblock(player);
			return false;
		}
		BloodlineHandler.onJoin(player);
		joinIsland(player);
		return true;
	}

	/**
	 * Join flow (gated): a player with an island slot is never rebuilt; a player flagged as started before slots
	 * existed adopts their old island; otherwise the STARTED flag is set first (a failed build costs the kit once rather
	 * than looping on every join), the slot is allocated and saved, and the island is built in the void at the slot's
	 * grid point. The player is moved there and gets their personal respawn point. Does nothing outside a Skyblock
	 * world. Never throws: failures are logged and the slot stays reserved.
	 */
	public static void joinIsland(ServerPlayer player) {
		var server = player.level().getServer();
		if (!SkyblockWorld.isSkyblock(server)) return;
		ServerLevel level = server.overworld();
		java.util.UUID id = player.getUUID();
		try {
			IslandSlotBook book = IslandRegistry.book(server);
			if (book.has(id.toString())) {
				player.setAttached(STARTED, Boolean.TRUE);
				return;
			}
			if (!markStarted(player)) {
				adoptOldIsland(level, id, book);
				return;
			}
			IslandStart start = startIsland(level, id, book, b -> IslandRegistry.save(server, b),
				level.getRespawnData().pos(), player.getYRot());
			if (start == null) return;
			StarterLayout.Cell p = start.layout().player();
			player.teleportTo(level, p.x() + 0.5, p.y(), p.z() + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), true);
			player.resetFallDistance();
			setPersonalRespawn(player, new BlockPos(p.x(), p.y(), p.z()), player.getYRot());
			TheCatMod.LOGGER.info("thecat: island slot {} of {} built at {} {} {}", start.entry().slot(),
				player.getName().getString(), start.layout().sx, start.layout().sy, start.layout().sz);
		} catch (RuntimeException e) {
			TheCatMod.LOGGER.error("thecat: starter island for {} failed; flag left set and any allocated slot stays reserved",
				player.getName().getString(), e);
		}
	}

	/** Old save: a started player without a slot keeps the island their ledger knows (or nothing is recorded). */
	private static void adoptOldIsland(ServerLevel level, java.util.UUID id, IslandSlotBook book) {
		BloodlineLedger l = BloodlineHandler.active(level.getServer(), id);
		if (l == null || !l.hasOrigin()) return;
		BlockPos spawn = level.getRespawnData().pos();
		book.adoptLegacy(id.toString(), l.originX(), l.originY(), l.originZ(), spawn.getX(), l.originY(), spawn.getZ());
		IslandRegistry.save(level.getServer(), book);
	}

	/** Outcome of {@link #startIsland}: the slot entry, the layout, whether it was built now, and the new cat. */
	public record IslandStart(IslandSlotBook.Entry entry, StarterLayout layout, boolean built, SpecialCatEntity cat) {}

	/** The layout of a stored entry (origin = grass layer centre). */
	public static StarterLayout layoutOf(IslandSlotBook.Entry e) { return new StarterLayout(e.x(), e.y(), e.z()); }

	/**
	 * Player-free first-join routine (gated; testable with plain UUIDs). Not a Skyblock world: returns null and
	 * allocates, builds and registers nothing. Owner already in {@code book}: nothing is built (rejoin). Otherwise:
	 * allocate the next slot (base = {@code baseIfUnset} if this is slot 0) and {@code save} the book before any world
	 * work, so the slot stays reserved even if the build fails; the origin is the slot's grid point at the fixed void
	 * height ({@link StarterLayout#voidLayout}), stored and saved again; build the kit (the world spawn is moved only for
	 * slot 0) and register the owner's bloodline ledger.
	 */
	public static IslandStart startIsland(ServerLevel level, java.util.UUID owner, IslandSlotBook book,
	                                      java.util.function.Consumer<IslandSlotBook> save, BlockPos baseIfUnset, float yaw) {
		return startIsland(level, owner, book, save, baseIfUnset, yaw,
			e -> StarterLayout.voidLayout(e.x(), e.z(), level.getMinY(), level.getMaxY()));
	}

	/** As above with the layout pluggable ({@code site}: provisional grid entry -> layout); gametests build in the air. */
	public static IslandStart startIsland(ServerLevel level, java.util.UUID owner, IslandSlotBook book,
	                                      java.util.function.Consumer<IslandSlotBook> save, BlockPos baseIfUnset, float yaw,
	                                      java.util.function.Function<IslandSlotBook.Entry, StarterLayout> site) {
		if (!SkyblockWorld.isSkyblock(level)) return null;
		IslandSlotBook.Entry known = book.get(owner.toString());
		if (known != null) return new IslandStart(known, layoutOf(known), false, null);
		IslandSlotBook.Entry e = book.allocate(owner.toString(), baseIfUnset.getX(), baseIfUnset.getY(), baseIfUnset.getZ());
		save.accept(book);
		StarterLayout layout = site.apply(e);
		e = book.setOrigin(owner.toString(), layout.sx, layout.sy, layout.sz);
		save.accept(book);
		SpecialCatEntity cat = buildWorld(level, layout, owner, 0, yaw, e.slot() == 0);
		BloodlineHandler.registerIsland(level.getServer(), owner, layout);
		return new IslandStart(e, layout, true, cat);
	}

	/**
	 * Bulk placement flags for the island and dog block: sync to clients (batched per chunk section by the chunk
	 * holder) but skip neighbour updates, shape updates, drops and onPlace side effects.
	 */
	static final int BULK_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS;

	/**
	 * Builds the kit at {@code layout} (internal build routine: not gated, so gametests can drive it in their ordinary
	 * test world) and moves the player to the standing cell. The island floats: nothing is placed below its dirt body.
	 * {@code setWorldSpawn}: also move the world spawn to the standing cell.
	 */
	public static SpecialCatEntity build(ServerLevel level, ServerPlayer player, StarterLayout layout, boolean setWorldSpawn) {
		SpecialCatEntity cat = buildWorld(level, layout, player.getUUID(), 0, player.getYRot(), setWorldSpawn);
		StarterLayout.Cell p = layout.player();
		player.teleportTo(level, p.x() + 0.5, p.y(), p.z() + 0.5, java.util.Set.of(), player.getYRot(), player.getXRot(), true);
		player.resetFallDistance();
		return cat;
	}

	/** Loads every chunk under the island footprint once, up front, instead of per block. */
	public static void loadIslandChunks(ServerLevel level, StarterLayout layout) {
		int h = StarterLayout.ISLAND_HALF;
		for (int cx = (layout.sx - h) >> 4; cx <= (layout.sx + h) >> 4; cx++)
			for (int cz = (layout.sz - h) >> 4; cz <= (layout.sz + h) >> 4; cz++)
				level.getChunk(cx, cz);
	}

	/**
	 * The world part of the build (internal routine, not gated: only reached through the gated entry points or from
	 * gametests; no player needed, so the bloodline reset can run for an offline owner): the floating island, dog pen,
	 * spruce (tree seeds mixed with {@code resets}), chest with the book and contents, the special cat tamed to
	 * {@code owner} (UUID only) and the dog linked to the owner's island generation {@code resets}; with
	 * {@code setWorldSpawn} (slot 0) the world spawn moves to this island's standing cell. The dirt depth is clamped at
	 * the dimension's min Y. Returns the special cat, or null if it could not be added.
	 */
	public static SpecialCatEntity buildWorld(ServerLevel level, StarterLayout layout, java.util.UUID owner, int resets,
	                                          float spawnYaw, boolean setWorldSpawn) {
		int depth = layout.islandDepthAbove(level.getMinY());
		if (depth < StarterLayout.ISLAND_DEPTH)
			TheCatMod.LOGGER.warn("thecat: island dirt body clamped to {} of {} blocks by the dimension min Y {}",
				depth, StarterLayout.ISLAND_DEPTH, level.getMinY());
		loadIslandChunks(level, layout);
		buildIsland(level, layout, depth);
		buildDogCell(level, layout);
		growTree(level, layout, resets);
		if (setWorldSpawn) {
			StarterLayout.Cell sp = layout.player();
			BlockPos spawnPos = new BlockPos(sp.x(), sp.y(), sp.z());
			level.setRespawnData(LevelData.RespawnData.of(level.dimension(), spawnPos, spawnYaw, 0.0F));
			TheCatMod.LOGGER.info("thecat: starter island floats at y={} and world spawn set to {}", layout.sy, spawnPos);
		}

		StarterLayout.Cell ch = layout.chest();
		BlockPos chestPos = new BlockPos(ch.x(), ch.y(), ch.z());
		level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 3);
		if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
			fillChest(chest);
			chest.setChanged();
		} else {
			TheCatMod.LOGGER.error("thecat: starter chest block entity missing at {}", chestPos);
		}

		StarterLayout.Cell c = layout.cat();
		SpecialCatEntity cat = TheCatMod.SPECIAL_CAT.create(level, EntitySpawnReason.EVENT);
		if (cat == null) {
			TheCatMod.LOGGER.error("thecat: could not create the special cat at {} {} {}", c.x(), c.y(), c.z());
		} else {
			cat.snapTo(c.x() + 0.5, c.y(), c.z() + 0.5, 0.0F, 0.0F);
			if (owner != null) {
				cat.setTame(true, true);
				cat.setOwnerReference(net.minecraft.world.entity.EntityReference.of(owner));
			}
			cat.applyLook();
			if (!level.addFreshEntity(cat)) {
				TheCatMod.LOGGER.error("thecat: special cat was not added to the world at {} {} {}", c.x(), c.y(), c.z());
				cat = null;
			}
		}

		StarterLayout.Cell d = layout.dog();
		HostileDogEntity dog = TheCatMod.HOSTILE_DOG.create(level, EntitySpawnReason.EVENT);
		if (dog == null) {
			TheCatMod.LOGGER.error("thecat: could not create the hostile dog at {} {} {}", d.x(), d.y(), d.z());
		} else {
			dog.snapTo(d.x() + 0.5, d.y(), d.z() + 0.5, 0.0F, 0.0F);
			if (owner != null) dog.setIsland(owner, resets);
			if (!level.addFreshEntity(dog)) TheCatMod.LOGGER.error("thecat: hostile dog was not added to the world at {} {} {}", d.x(), d.y(), d.z());
		}
		return cat;
	}

	/** Grass surface plus dirt body, floating (nothing below); the dog block is placed afterwards over its own cells only. */
	private static void buildIsland(ServerLevel level, StarterLayout l, int depth) {
		BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
		BlockState dirt = Blocks.DIRT.defaultBlockState();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (StarterLayout.Cell g : l.grassCells()) level.setBlock(p.set(g.x(), g.y(), g.z()), grass, BULK_FLAGS);
		for (StarterLayout.Cell c : l.dirtBodyCells(depth)) level.setBlock(p.set(c.x(), c.y(), c.z()), dirt, BULK_FLAGS);
	}

	/**
	 * Real vanilla spruce: places the {@code minecraft:spruce} tree feature (what a single spruce sapling grows; never
	 * the 2x2 mega spruce) with its trunk on the grass at (treeX, sy + 1, treeZ). The feature itself only replaces air,
	 * leaves and replaceable plants, as vanilla growth does, and uses vanilla's own block flags. Up to TREE_ATTEMPTS
	 * seeds derived from the world seed and the origin are tried; if all fail the build continues without a tree.
	 * The grass under the trunk, which vanilla growth turns into dirt, is put back as grass.
	 * The leaves are left as vanilla places them (not persistent), so they decay once no log is in range.
	 * Returns true when a tree was grown.
	 */
	public static boolean growTree(ServerLevel level, StarterLayout l) { return growTree(level, l, 0); }

	/** As {@link #growTree(ServerLevel, StarterLayout)} with seeds for the {@code resets}-th remake. */
	public static boolean growTree(ServerLevel level, StarterLayout l, int resets) {
		BlockPos base = new BlockPos(l.treeX(), l.sy + 1, l.treeZ());
		Object feature = TreeFeatureCompat.lookup(level, TreeFeatures.SPRUCE);
		if (feature == null) {
			TheCatMod.LOGGER.error("thecat: minecraft:spruce tree feature missing; starter island has no tree");
			return false;
		}
		ChunkGenerator generator = level.getChunkSource().getGenerator();
		BlockPos ground = base.below();
		boolean wasGrass = level.getBlockState(ground).is(Blocks.GRASS_BLOCK);
		boolean grown = false;
		for (long seed : l.treeSeeds(level.getSeed(), resets)) {
			if (TreeFeatureCompat.place(feature, level, generator, RandomSource.create(seed), base)) { grown = true; break; }
		}
		if (!grown) {
			TheCatMod.LOGGER.error("thecat: spruce tree failed to grow at {} after {} attempts; continuing without a tree",
				base, StarterLayout.TREE_ATTEMPTS);
			return false;
		}
		// Vanilla tree growth turns the grass under the trunk into dirt; keep the island's grass there.
		if (wasGrass && level.getBlockState(ground).is(Blocks.DIRT)) level.setBlock(ground, Blocks.GRASS_BLOCK.defaultBlockState(), BULK_FLAGS);
		return true;
	}

	/** The 26 solid dog-block cells are dog pen dirt (slow to chew, never drops); the hollow is air. */
	private static void buildDogCell(ServerLevel level, StarterLayout l) {
		BlockState penDirt = ModBlocks.DOG_PEN_DIRT.defaultBlockState();
		for (StarterLayout.Cell c : l.dogPenCells()) level.setBlock(new BlockPos(c.x(), c.y(), c.z()), penDirt, BULK_FLAGS);
		StarterLayout.Cell centre = l.dog();
		level.setBlock(new BlockPos(centre.x(), centre.y(), centre.z()), Blocks.AIR.defaultBlockState(), BULK_FLAGS);
	}

	/**
	 * The written guide book: {@link GuideBook} text as plain literal pages (no filtered variants), generation 0,
	 * marked resolved so the game never tries to resolve components in it when it is opened.
	 */
	public static ItemStack guideBook() {
		List<Filterable<Component>> pages = new ArrayList<>();
		for (String page : GuideBook.pages()) pages.add(Filterable.passThrough(Component.literal(page)));
		ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
		book.set(DataComponents.WRITTEN_BOOK_CONTENT,
			new WrittenBookContent(Filterable.passThrough(GuideBook.TITLE), GuideBook.AUTHOR, 0, pages, true));
		return book;
	}

	/** Chest contents in slot order (slot 0 first, guide book first); fresh stacks on every call. No random roll, no wooden hoe. */
	public static List<ItemStack> starterItems() {
		return List.of(
			guideBook(),
			new ItemStack(Items.WATER_BUCKET),
			new ItemStack(Items.LAVA_BUCKET),
			new ItemStack(Items.FISHING_ROD),
			new ItemStack(Items.GRAVEL, 2));
	}

	/** Puts {@link #starterItems()} into slots 0..4, one distinct slot each. */
	public static void fillChest(ChestBlockEntity chest) {
		List<ItemStack> items = starterItems();
		for (int slot = 0; slot < items.size(); slot++) chest.setItem(slot, items.get(slot));
	}
}
