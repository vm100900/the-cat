package com.thecat;

import com.thecat.entity.BloodlineCatEntity;
import com.thecat.entity.HostileDogEntity;
import com.thecat.entity.SpecialCatEntity;
import com.thecat.event.BloodlineHandler;
import com.thecat.event.IslandRegistry;
import com.thecat.event.SkyblockWorld;
import com.thecat.event.SleepPrizeHandler;
import com.thecat.event.StarterKitHandler;
import com.thecat.logic.BloodlineLedger;
import com.thecat.logic.IslandSlotBook;
import com.thecat.logic.SkyblockRules;
import com.thecat.logic.StarterLayout;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorPresets;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;

/**
 * The Skyblock-only gate ({@link SkyblockWorld#isSkyblock}). The gametest world is an ordinary flat world (vanilla's
 * flat_all_dimensions preset, solid layers), so it is NOT Skyblock: the default-environment tests drive the gated public
 * entry points (join handler, reset trigger path, sleep prize event entry, respawn hook) there and check that nothing
 * happens. The {@link #FORCED} tests show the same entry points work once the gate is forced on, and the
 * {@link #FORCED_SOLO} test runs the real first-join build through the join handler.
 */
public class SkyblockGateGameTest {
	/** Test environment that forces the gate to true for its batch ({@link ForcedSkyblockEnvironment}). */
	public static final String FORCED = "thecat:forced_skyblock";
	/** As {@link #FORCED}, in a batch of its own (the real first-join flow needs the world-level island book alone). */
	public static final String FORCED_SOLO = "thecat:forced_skyblock_solo";

	private static final BlockPos CAT = new BlockPos(4, 1, 4);

	private static void floor(GameTestHelper helper) {
		for (int x = 0; x < 8; x++)
			for (int z = 0; z < 8; z++) helper.setBlock(x, 0, z, Blocks.STONE);
	}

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

	private static boolean ownedBy(SpecialCatEntity c, UUID owner) {
		return c.getOwnerReference() != null && owner.equals(c.getOwnerReference().getUUID());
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

	// ---- detection ----

	/** The test world is an ordinary superflat (solid layers): not Skyblock, and the gate is not forced here. */
	@GameTest(maxTicks = 1)
	public void testWorldIsNotSkyblockAndTheGateIsNotForced(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		helper.assertTrue(SkyblockWorld.forcedForTest() == null, "gate override left set: " + SkyblockWorld.forcedForTest());
		helper.assertTrue(level.getChunkSource().getGenerator() instanceof FlatLevelSource flat
			&& flat.settings().getLayers().stream().anyMatch(s -> s != null && !s.isAir()), "test world is not a superflat with solid layers");
		helper.assertFalse(SkyblockWorld.detect(level), "ordinary superflat detected as Skyblock");
		helper.assertFalse(SkyblockWorld.isSkyblock(level), "gate open in an ordinary superflat");
		helper.assertFalse(SkyblockWorld.isSkyblock(server), "server gate open in an ordinary superflat");
		for (ResourceKey<Level> dim : List.of(Level.NETHER, Level.END)) {
			ServerLevel other = server.getLevel(dim);
			if (other == null) continue;
			helper.assertFalse(SkyblockWorld.detect(other) || SkyblockWorld.isSkyblock(other), "other dimension detected as Skyblock: " + dim);
		}
		helper.succeed();
	}

	/**
	 * Detection over the generators of real world presets from the running game's registry: the mod's own
	 * thecat:skyblock overworld (flat, layers []) is Skyblock; its Nether and End, a normal noise world, large biomes,
	 * amplified, single biome, the classic superflat and flat-all-dimensions are not; vanilla's all-air "The Void"
	 * superflat also counts (documented, accepted).
	 */
	@GameTest(maxTicks = 1)
	public void detectionMatchesRealWorldPresets(GameTestHelper helper) {
		var access = helper.getLevel().registryAccess();
		var presets = access.lookupOrThrow(Registries.WORLD_PRESET);
		WorldPreset sky = presets.getOrThrow(ResourceKey.create(Registries.WORLD_PRESET, Identifier.parse(SkyblockRules.PRESET_ID))).value();
		ChunkGenerator skyOverworld = sky.overworld().orElseThrow().generator();
		helper.assertTrue(skyOverworld instanceof FlatLevelSource flat && flat.settings().getLayers().isEmpty(),
			"thecat:skyblock overworld is not flat with empty layers: " + skyOverworld);
		helper.assertTrue(SkyblockWorld.isSkyblockGenerator(true, skyOverworld), "thecat:skyblock overworld not detected");
		helper.assertFalse(SkyblockWorld.isSkyblockGenerator(false, skyOverworld), "the void generator outside the overworld counted");
		for (ResourceKey<LevelStem> stem : List.of(LevelStem.NETHER, LevelStem.END)) {
			ChunkGenerator g = sky.createWorldDimensions().get(stem).orElseThrow().generator();
			helper.assertFalse(SkyblockWorld.isSkyblockGenerator(false, g) || SkyblockWorld.isSkyblockGenerator(true, g),
				"thecat:skyblock " + stem + " counted as Skyblock");
		}
		for (ResourceKey<WorldPreset> key : List.of(WorldPresets.NORMAL, WorldPresets.LARGE_BIOMES, WorldPresets.AMPLIFIED,
				WorldPresets.SINGLE_BIOME_SURFACE, WorldPresets.FLAT, WorldPresets.FLAT_ALL_DIMENSIONS)) {
			ChunkGenerator g = presets.getOrThrow(key).value().overworld().orElseThrow().generator();
			helper.assertFalse(SkyblockWorld.isSkyblockGenerator(true, g), key + " counted as Skyblock");
		}
		var theVoid = access.lookupOrThrow(Registries.FLAT_LEVEL_GENERATOR_PRESET).getOrThrow(FlatLevelGeneratorPresets.THE_VOID).value();
		helper.assertTrue(SkyblockWorld.isSkyblockGenerator(true, new FlatLevelSource(theVoid.settings())),
			"an all-air superflat (vanilla The Void) is expected to count as Skyblock");
		helper.succeed();
	}

	// ---- the gated entry points do nothing outside Skyblock ----

	/**
	 * The join handler in this (non-Skyblock) world: one chat message, nothing else. No island (no cat, dog or chest
	 * for the player anywhere), no slot, no ledger, no pending death applied, no world spawn move, no respawn point,
	 * no started flag; the lower routines are gated too. The message is not repeated on later ticks.
	 */
	@GameTest(maxTicks = 20)
	public void joinOutsideSkyblockOnlySendsOneMessage(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		UUID id = player.getUUID();
		List<Component> messages = new java.util.concurrent.CopyOnWriteArrayList<>();
		SkyblockWorld.setMessageListenerForTest((p, m) -> { if (p.getUUID().equals(id)) messages.add(m); });
		BloodlineLedger pending = BloodlineLedger.forIsland(0, -10000, 0, true);
		pending.setPendingDeath(true);
		BloodlineHandler.put(server, id, pending); // a death left pending by an old save must not be applied either
		String ledgerBefore = BloodlineHandler.get(server, id).serialize();
		IslandSlotBook bookBefore = IslandRegistry.book(server);
		LevelData.RespawnData spawnBefore = level.getRespawnData();
		var respawnBefore = player.getRespawnConfig();
		BlockPos posBefore = player.blockPosition();
		AtomicInteger kills = new AtomicInteger();
		try {
			helper.assertFalse(StarterKitHandler.onJoin(player), "join handler reported a Skyblock world");
			helper.assertValueEqual(messages.size(), 1, "messages after one join");
			helper.assertValueEqual(messages.get(0).getString(), SkyblockRules.NOT_SKYBLOCK_MESSAGE, "message text");
			helper.assertValueEqual(SkyblockWorld.notSkyblockMessage().getString(), SkyblockRules.NOT_SKYBLOCK_MESSAGE, "message component");

			helper.assertTrue(player.isAlive(), "pending death applied outside Skyblock");
			helper.assertValueEqual(BloodlineHandler.get(server, id).serialize(), ledgerBefore, "ledger changed by the join");
			helper.assertFalse(Boolean.TRUE.equals(player.getAttached(StarterKitHandler.STARTED)), "started flag set outside Skyblock");
			IslandSlotBook book = IslandRegistry.book(server);
			helper.assertFalse(book.has(id.toString()), "island slot allocated outside Skyblock");
			helper.assertValueEqual(book.nextSlot(), bookBefore.nextSlot(), "next slot moved");
			helper.assertValueEqual(book.hasBase(), bookBefore.hasBase(), "slot base set");
			helper.assertTrue(Objects.equals(level.getRespawnData(), spawnBefore), "world spawn moved: " + level.getRespawnData());
			helper.assertTrue(Objects.equals(player.getRespawnConfig(), respawnBefore), "respawn point set: " + player.getRespawnConfig());
			helper.assertValueEqual(player.blockPosition(), posBefore, "player moved by the join");
			helper.assertTrue(level.getEntities(TheCatMod.SPECIAL_CAT, c -> ownedBy(c, id)).isEmpty(), "special cat built for the player");
			helper.assertTrue(level.getEntities(TheCatMod.HOSTILE_DOG, d -> id.equals(d.getIslandOwner())).isEmpty(), "dog built for the player");

			// the lower gated routines on their own
			StarterKitHandler.joinIsland(player);
			helper.assertFalse(Boolean.TRUE.equals(player.getAttached(StarterKitHandler.STARTED)), "joinIsland ran outside Skyblock");
			IslandSlotBook fresh = new IslandSlotBook();
			AtomicInteger saves = new AtomicInteger();
			helper.assertTrue(StarterKitHandler.startIsland(level, id, fresh, b -> saves.incrementAndGet(), posBefore, 0F) == null,
				"startIsland built outside Skyblock");
			helper.assertTrue(saves.get() == 0 && !fresh.has(id.toString()) && !fresh.hasBase(), "slot allocated by startIsland outside Skyblock");
			UUID other = UUID.randomUUID();
			BloodlineHandler.registerIsland(server, other, StarterLayout.voidLayout(0, 0, level.getMinY(), level.getMaxY()));
			helper.assertTrue(BloodlineHandler.get(server, other) == null, "ledger registered outside Skyblock");
			helper.assertFalse(BloodlineHandler.onJoin(player, p -> kills.incrementAndGet()), "pending death applied by the bloodline join hook");
			helper.assertValueEqual(kills.get(), 0, "kills");
			helper.assertValueEqual(messages.size(), 1, "the lower routines sent messages");
		} catch (RuntimeException | AssertionError e) {
			SkyblockWorld.setMessageListenerForTest(null);
			BloodlineHandler.forget(server, id);
			throw e;
		}
		helper.runAfterDelay(5, () -> {
			try {
				helper.assertValueEqual(messages.size(), 1, "message repeated on later ticks");
				helper.assertTrue(player.isAlive(), "player died later");
			} finally {
				SkyblockWorld.setMessageListenerForTest(null);
				BloodlineHandler.forget(server, id);
			}
			helper.succeed();
		});
	}

	/**
	 * The sleep prize event entry gives nothing outside Skyblock, even for an owned, calm special cat within 32 blocks
	 * (summoned by command, say). Control: the internal rule itself would give a prize for the same scene.
	 */
	@GameTest(maxTicks = 20)
	public void sleepPrizeEventGivesNothingOutsideSkyblock(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer owner = helper.makeMockServerPlayerInLevel();
		var at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 1, 2.5));
		owner.teleportTo(at.x, at.y, at.z);
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		cat.setTame(true, true);
		cat.setOwnerReference(EntityReference.of(owner.getUUID()));
		cat.setNoGravity(true);
		BlockPos head = bed(helper, new BlockPos(2, 1, 6));
		BlockPos drop = SleepPrizeHandler.dropPos(level, head);
		try {
			helper.assertTrue(cat.isOwnedBy(owner) && !cat.isHostileToday() && cat.distanceTo(owner) < SleepPrizeHandler.CAT_RANGE,
				"scene not an owned calm cat in range");
			helper.assertTrue(SleepPrizeHandler.onWake(owner, head, true).isEmpty(), "prize outside Skyblock");
			helper.assertTrue(SleepPrizeHandler.onWake(owner, head, true).isEmpty(), "prize outside Skyblock (second wake)");
			helper.assertValueEqual(itemsNear(level, drop).size(), 0, "items dropped outside Skyblock");
			ItemStack control = SleepPrizeHandler.handleWake(level, owner, head, true);
			helper.assertFalse(control.isEmpty(), "control: the ungated rule gave no prize, so the scene proves nothing");
		} finally {
			itemsNear(level, drop).forEach(ItemEntity::discard);
			cat.discard();
		}
		helper.succeed();
	}

	/**
	 * The extinction path does nothing outside Skyblock: a real island (built through the internal routine) with an
	 * extinct-ready ledger is never deleted or rebuilt and nobody is killed, through every trigger (checkExtinction,
	 * resetIsland, the death callbacks, the retry tick, the special cat's real death, which also spawns no bloodline
	 * cats). The respawn hook and the island rescue anchor do nothing either, and old ledgers are not adopted.
	 */
	@GameTest(maxTicks = 20)
	public void extinctionRespawnAndRescueDoNothingOutsideSkyblock(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		BlockPos o = helper.absolutePos(new BlockPos(2, 160, 2));
		StarterLayout l = new StarterLayout(o.getX(), o.getY(), o.getZ());
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		UUID owner = player.getUUID();
		StarterKitHandler.buildWorld(level, l, owner, 0, 0F, false);
		try {
			BloodlineLedger led = BloodlineLedger.forIsland(l.sx, l.sy, l.sz, true);
			led.markSpecialDied(); // special cat dead, no bloodline: in a Skyblock world the next check resets the island
			BloodlineHandler.put(server, owner, led);
			String ledger = BloodlineHandler.get(server, owner).serialize();
			Map<BlockPos, BlockState> snap = blocks(level, l);
			helper.assertTrue(snap.size() > 6000, "island not built: " + snap.size());
			List<SpecialCatEntity> cats = level.getEntities(TheCatMod.SPECIAL_CAT, box(l), c -> true);
			List<HostileDogEntity> dogs = level.getEntities(TheCatMod.HOSTILE_DOG, box(l), d -> true);
			helper.assertValueEqual(cats.size(), 1, "cats on the island");
			helper.assertValueEqual(dogs.size(), 1, "dogs on the island");

			AtomicInteger kills = new AtomicInteger();
			helper.assertFalse(BloodlineHandler.checkExtinction(server, owner, u -> kills.incrementAndGet()), "extinction fired outside Skyblock");
			BloodlineHandler.resetIsland(server, owner, u -> kills.incrementAndGet());
			BloodlineHandler.onSpecialCatDied(server, owner, List.of());
			helper.assertFalse(BloodlineHandler.onBloodlineCatDied(server, owner, UUID.randomUUID().toString(), u -> kills.incrementAndGet()),
				"bloodline death reset outside Skyblock");
			BloodlineHandler.onBloodlineCatDied(server, owner, UUID.randomUUID().toString()); // the default-killer path
			BloodlineHandler.tickPendingResets(server);
			helper.assertFalse(BloodlineHandler.tracksDeaths(server, owner), "deaths tracked outside Skyblock");
			helper.assertFalse(BloodlineHandler.isStaleIslandDog(server, owner, -1), "dog stale outside Skyblock");
			helper.assertTrue(BloodlineHandler.active(server, owner) == null, "active ledger outside Skyblock");

			// the special cat's real death: no bloodline cats, no ledger change
			SpecialCatEntity cat = cats.get(0);
			cat.hurtServer(level, level.damageSources().starve(), 10000F);
			helper.assertFalse(cat.isAlive(), "special cat survived starvation damage");
			helper.assertTrue(level.getEntities(TheCatMod.BLOODLINE_CAT, box(l), k -> true).isEmpty(), "bloodline cats outside Skyblock");

			helper.assertValueEqual(kills.get(), 0, "kills");
			helper.assertTrue(player.isAlive(), "the owner was killed outside Skyblock");
			helper.assertValueEqual(BloodlineHandler.get(server, owner).serialize(), ledger, "ledger changed");
			helper.assertTrue(blocks(level, l).equals(snap), "island blocks deleted or changed outside Skyblock");
			helper.assertFalse(dogs.get(0).isRemoved(), "dog discarded outside Skyblock");

			// old ledgers are not adopted into the slot book, and the island lookups are empty
			IslandRegistry.adoptLegacyIslands(server);
			helper.assertFalse(IslandRegistry.book(server).has(owner.toString()), "old ledger adopted outside Skyblock");
			IslandRegistry.putForTest(server, owner, 0, l.sx, l.sy, l.sz);
			helper.assertTrue(IslandRegistry.standingCell(server, owner) == null, "island standing cell outside Skyblock");
			SpecialCatEntity stray = TheCatMod.SPECIAL_CAT.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
			stray.setTame(true, true);
			stray.setOwnerReference(EntityReference.of(owner));
			helper.assertTrue(stray.rescueAnchor(level) == null && stray.rescueLanding(level) == null, "cat rescue anchor outside Skyblock");

			// the respawn hook: a death respawn in open air next to the island is left alone
			player.teleportTo(l.sx - StarterLayout.ISLAND_HALF - 2.5, l.sy + 1, l.sz + 0.5);
			BlockPos landed = player.blockPosition();
			helper.assertFalse(StarterKitHandler.onRespawn(player, false), "respawn hook moved the player outside Skyblock");
			helper.assertValueEqual(player.blockPosition(), landed, "player moved by the respawn hook");
		} finally {
			IslandRegistry.forget(server, owner);
			BloodlineRecoveryGameTest.cleanupIsland(level, l, owner);
		}
		helper.succeed();
	}

	// ---- forced on: the gated entry points still work ----

	/**
	 * With the gate forced on (test environment): the respawn hook moves a void landing to the own standing cell, the
	 * join handler accepts a player who already has a slot (no message, no rebuild), and the cat's rescue anchor is the
	 * island. The real detection still says no: only the override changed.
	 */
	@GameTest(environment = FORCED, maxTicks = 20)
	public void forcedGateRunsTheRespawnHookAndJoinHandler(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		helper.assertTrue(Boolean.TRUE.equals(SkyblockWorld.forcedForTest()) && SkyblockWorld.isSkyblock(level), "gate not forced");
		helper.assertFalse(SkyblockWorld.detect(level), "the real detection changed");
		BlockPos o = helper.absolutePos(new BlockPos(2, 100, 2));
		StarterLayout l = new StarterLayout(o.getX(), o.getY(), o.getZ());
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		UUID id = player.getUUID();
		AtomicInteger messages = new AtomicInteger();
		SkyblockWorld.setMessageListenerForTest((p, m) -> { if (p.getUUID().equals(id)) messages.incrementAndGet(); });
		StarterKitHandler.buildWorld(level, l, id, 0, 0F, false);
		try {
			IslandRegistry.putForTest(server, id, 9000, l.sx, l.sy, l.sz);
			BlockPos cell = new BlockPos(l.player().x(), l.player().y(), l.player().z());
			helper.assertValueEqual(IslandRegistry.standingCell(server, id), cell, "standing cell");
			SpecialCatEntity cat = level.getEntities(TheCatMod.SPECIAL_CAT, box(l), c -> true).get(0);
			helper.assertValueEqual(cat.rescueAnchor(level), cell, "cat rescue anchor");

			player.teleportTo(l.sx - StarterLayout.ISLAND_HALF - 2.5, l.sy + 1, l.sz + 0.5);
			helper.assertFalse(StarterKitHandler.onRespawn(player, true), "non-death respawn moved");
			helper.assertTrue(StarterKitHandler.onRespawn(player, false), "void landing not fixed by the respawn hook");
			helper.assertValueEqual(player.blockPosition(), cell, "after the respawn hook");

			helper.assertTrue(StarterKitHandler.onJoin(player), "join handler did not see a Skyblock world");
			helper.assertTrue(Boolean.TRUE.equals(player.getAttached(StarterKitHandler.STARTED)), "rejoin did not set the started flag");
			helper.assertValueEqual(messages.get(), 0, "not-Skyblock message sent in a Skyblock world");
			helper.assertValueEqual(level.getEntities(TheCatMod.SPECIAL_CAT, box(l), c -> !c.isRemoved()).size(), 1, "rejoin rebuilt the island");
		} finally {
			SkyblockWorld.setMessageListenerForTest(null);
			IslandRegistry.forget(server, id);
			BloodlineRecoveryGameTest.cleanupIsland(level, l, id);
		}
		helper.succeed();
	}

	/** With the gate forced on, the sleep prize event entry gives the prize for an owned calm cat in range. */
	@GameTest(environment = FORCED, maxTicks = 20)
	public void forcedGateSleepPrizeEventGivesAPrize(GameTestHelper helper) {
		floor(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer owner = helper.makeMockServerPlayerInLevel();
		var at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(2.5, 1, 2.5));
		owner.teleportTo(at.x, at.y, at.z);
		SpecialCatEntity cat = helper.spawnWithNoFreeWill(TheCatMod.SPECIAL_CAT, CAT);
		cat.setTame(true, true);
		cat.setOwnerReference(EntityReference.of(owner.getUUID()));
		cat.setNoGravity(true);
		BlockPos head = bed(helper, new BlockPos(2, 1, 6));
		BlockPos drop = SleepPrizeHandler.dropPos(level, head);
		try {
			helper.assertTrue(SleepPrizeHandler.onWake(owner, head, false).isEmpty(), "prize without a full sleep");
			ItemStack prize = SleepPrizeHandler.onWake(owner, head, true);
			helper.assertFalse(prize.isEmpty(), "no prize in a (forced) Skyblock world");
			helper.assertTrue(itemsNear(level, drop).stream().anyMatch(e -> ItemStack.isSameItem(e.getItem(), prize)), "prize not at the bed");
		} finally {
			itemsNear(level, drop).forEach(ItemEntity::discard);
			cat.discard();
		}
		helper.succeed();
	}

	// ---- forced on, alone in its batch: the real first join ----

	/**
	 * Generates (synchronously) and force-loads the island's chunks; returns the ones this test forced. The synchronous
	 * load matters when this batch runs first: the test server sprints through ticks far faster than fresh chunks are
	 * generated in the background, so a plain force-load did not reach entity-ticking within the test's ticks.
	 */
	private static List<long[]> forceChunks(ServerLevel level, StarterLayout l) {
		List<long[]> mine = new java.util.ArrayList<>();
		int h = StarterLayout.ISLAND_HALF;
		for (int cx = (l.sx - h) >> 4; cx <= (l.sx + h) >> 4; cx++)
			for (int cz = (l.sz - h) >> 4; cz <= (l.sz + h) >> 4; cz++)
				if (!level.getForceLoadedChunks().contains(net.minecraft.world.level.ChunkPos.pack(cx, cz))) {
					level.getChunk(cx, cz);
					level.setChunkForced(cx, cz, true);
					mine.add(new long[]{cx, cz});
				}
		return mine;
	}

	private static String diag(ServerLevel level, StarterLayout l) {
		StringBuilder b = new StringBuilder();
		int h = StarterLayout.ISLAND_HALF;
		for (int cx = (l.sx - h) >> 4; cx <= (l.sx + h) >> 4; cx++)
			for (int cz = (l.sz - h) >> 4; cz <= (l.sz + h) >> 4; cz++) {
				long k = net.minecraft.world.level.ChunkPos.pack(cx, cz);
				b.append('[').append(cx).append(',').append(cz).append(" forced=").append(level.getForceLoadedChunks().contains(k))
					.append(" now=").append(level.getChunkSource().getChunkNow(cx, cz) != null)
					.append(" blockTick=").append(level.shouldTickBlocksAt(k))
					.append(" entLoaded=").append(level.areEntitiesLoaded(k))
					.append(" entTick=").append(level.isPositionEntityTicking(new BlockPos(cx * 16, l.sy, cz * 16))).append(']');
			}
		return b.toString();
	}

	private static boolean entityTicking(ServerLevel level, StarterLayout l) {
		int h = StarterLayout.ISLAND_HALF;
		for (int x = l.sx - h; x <= l.sx + h + 15; x += 16)
			for (int z = l.sz - h; z <= l.sz + h + 15; z += 16)
				if (!level.isPositionEntityTicking(new BlockPos(Math.min(x, l.sx + h), l.sy, Math.min(z, l.sz + h)))) return false;
		return true;
	}

	/**
	 * The real first-join flow through the join handler, with the gate forced on and the world-level island book set to
	 * a base 128 blocks diagonally from this test (restored afterwards; the test runs alone in its batch, so no other
	 * test is running there, and the island box is checked empty first): slot 0 is allocated and saved, the island floats at
	 * y 64 at the base, the ledger is registered, the world spawn and the player's personal respawn point are the
	 * standing cell, the player stands there, one cat and one dog belong to the player and the chest holds the guide
	 * book; no not-Skyblock message; a second join builds nothing.
	 */
	@GameTest(environment = FORCED_SOLO, maxTicks = 20000)
	public void forcedFirstJoinBuildsTheIslandThroughTheJoinHandler(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		BlockPos here = helper.absolutePos(new BlockPos(2, 0, 2));
		int bx = here.getX() + 128, bz = here.getZ() + 128;
		StarterLayout l = StarterLayout.voidLayout(bx, bz, level.getMinY(), level.getMaxY());
		List<long[]> forced = forceChunks(level, l);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(entityTicking(level, l), "island chunks not entity-ticking yet: " + diag(level, l)))
			.thenExecute(() -> {
				TheCatMod.LOGGER.info("thecat gametest: first-join island chunks entity-ticking after {} ticks", helper.getTick());
				String bookBefore = IslandRegistry.book(server).serialize();
				LevelData.RespawnData spawnBefore = level.getRespawnData();
				ServerPlayer player = helper.makeMockServerPlayerInLevel();
				UUID id = player.getUUID();
				AtomicInteger messages = new AtomicInteger();
				SkyblockWorld.setMessageListenerForTest((p, m) -> { if (p.getUUID().equals(id)) messages.incrementAndGet(); });
				try {
					helper.assertTrue(blocks(level, l).isEmpty(), "island box not empty before the join");
					IslandRegistry.save(server, IslandSlotBook.parse("v=1;base=" + bx + ",64," + bz + ";next=0;p="));
					helper.assertTrue(StarterKitHandler.onJoin(player), "join handler did not see the forced Skyblock world");
					helper.assertValueEqual(messages.get(), 0, "not-Skyblock message in a Skyblock world");

					IslandSlotBook.Entry e = IslandRegistry.entry(server, id);
					helper.assertValueEqual(e, new IslandSlotBook.Entry(0, bx, StarterLayout.VOID_FLOOR_Y, bz), "slot entry");
					BloodlineLedger led = BloodlineHandler.active(server, id);
					helper.assertTrue(led != null && led.hasOrigin() && led.voidWorld() && led.originX() == bx
						&& led.originY() == StarterLayout.VOID_FLOOR_Y && led.originZ() == bz, "ledger " + led);
					BlockPos cell = new BlockPos(bx, StarterLayout.VOID_FLOOR_Y + 1, bz);
					helper.assertValueEqual(level.getRespawnData().pos(), cell, "world spawn (slot 0)");
					var cfg = player.getRespawnConfig();
					helper.assertTrue(cfg != null && cfg.respawnData().pos().equals(cell) && cfg.respawnData().dimension() == Level.OVERWORLD,
						"personal respawn point " + cfg);
					helper.assertValueEqual(player.blockPosition(), cell, "player at the standing cell");
					helper.assertTrue(Boolean.TRUE.equals(player.getAttached(StarterKitHandler.STARTED)), "started flag");
					helper.assertTrue(level.getBlockState(cell.below()).is(Blocks.GRASS_BLOCK), "no grass under the standing cell");
					helper.assertTrue(level.getBlockState(cell.below(StarterLayout.ISLAND_DEPTH + 2)).isAir(), "something under the floating island");
					var cats = level.getEntities(TheCatMod.SPECIAL_CAT, box(l), c -> true);
					helper.assertTrue(cats.size() == 1 && ownedBy(cats.get(0), id), "special cats " + cats.size());
					var dogs = level.getEntities(TheCatMod.HOSTILE_DOG, box(l), d -> true);
					helper.assertTrue(dogs.size() == 1 && id.equals(dogs.get(0).getIslandOwner()), "dogs " + dogs.size());
					StarterLayout.Cell ch = l.chest();
					helper.assertTrue(level.getBlockEntity(new BlockPos(ch.x(), ch.y(), ch.z())) instanceof ChestBlockEntity, "no chest");
					StarterGameTest.assertGuideBook(helper, ((ChestBlockEntity) level.getBlockEntity(new BlockPos(ch.x(), ch.y(), ch.z()))).getItem(0), "join chest");

					helper.assertTrue(StarterKitHandler.onJoin(player), "second join");
					helper.assertValueEqual(level.getEntities(TheCatMod.SPECIAL_CAT, box(l), c -> !c.isRemoved()).size(), 1, "second join rebuilt");
					helper.assertValueEqual(IslandRegistry.book(server).nextSlot(), 1, "second join allocated a slot");
					helper.assertValueEqual(messages.get(), 0, "messages");
				} finally {
					SkyblockWorld.setMessageListenerForTest(null);
					level.setRespawnData(spawnBefore);
					IslandRegistry.save(server, IslandSlotBook.parse(bookBefore));
					BloodlineRecoveryGameTest.cleanupIsland(level, l, id);
					player.teleportTo(here.getX() + 0.5, here.getY() + 1, here.getZ() + 0.5);
					for (long[] c : forced) level.setChunkForced((int) c[0], (int) c[1], false);
				}
			})
			.thenSucceed();
	}
}
