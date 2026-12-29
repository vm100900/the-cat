package com.thecat.event;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thecat.entity.SpecialCatEntity;
import com.thecat.logic.HungerLogic;
import com.thecat.logic.PrizeRoller;
import com.thecat.logic.WildcardPrize;
import com.thecat.logic.WildcardTiers;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import com.thecat.TheCatMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/** On wake-up after a full sleep, the owner's calm special cat within 32 blocks drops one prize by the bed:
 * usually a weighted pool roll, with a WILDCARD_CHANCE wildcard of one raw item ({@link RawItemSource}). Skyblock
 * worlds only: the event entry {@link #onWake} is gated by {@link SkyblockWorld#isSkyblock}, so a special cat summoned
 * by command in any other world never gives a prize. */
public final class SleepPrizeHandler {
	public static final double CAT_RANGE = 32.0;
	private static final String POOL_PATH = "/data/thecat/prize_pool.json";
	private static List<PrizeRoller.PrizeEntry> pool;
	/**
	 * The raw wildcard items ({@link com.thecat.logic.RawItemFilter}); built at SERVER_STARTED and after every
	 * successful datapack reload, cleared on SERVER_STOPPED. An empty list means the build failed (logged) and the
	 * wildcard never hits.
	 */
	private static volatile List<Item> wildcardItems;
	private static volatile List<List<Item>> wildcardTiers;

	private SleepPrizeHandler() {}

	public static void register() {
		pool = loadPool();
		// Recipes and tags are loaded by SERVER_STARTED; rebuilt after /reload, never per roll.
		ServerLifecycleEvents.SERVER_STARTED.register(server -> rebuildWildcardCache(server));
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, rm, ok) -> {
			if (ok) rebuildWildcardCache(server);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			wildcardItems = null;
			wildcardTiers = null;
		});
		EntitySleepEvents.STOP_SLEEPING.register(SleepPrizeHandler::onStopSleeping);
	}

	/** Loads the pool once from the mod jar's classpath; any malformed data fails mod init loudly. */
	static List<PrizeRoller.PrizeEntry> loadPool() {
		try (InputStream in = SleepPrizeHandler.class.getResourceAsStream(POOL_PATH)) {
			if (in == null) throw new IllegalStateException("missing " + POOL_PATH);
			JsonArray arr = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray();
			List<PrizeRoller.PrizeEntry> out = new ArrayList<>();
			for (JsonElement el : arr) {
				JsonObject o = el.getAsJsonObject();
				String item = o.get("item").getAsString();
				int weight = o.get("weight").getAsInt();
				int tier = o.get("tier").getAsInt();
				int count = o.has("count") ? o.get("count").getAsInt() : 1;
				if (weight <= 0 || tier < 0 || count < 1 || count > 64) throw new IllegalStateException("bad weight/tier in entry " + o);
				Identifier id = Identifier.tryParse(item);
				if (id == null || BuiltInRegistries.ITEM.getOptional(id).isEmpty())
					throw new IllegalStateException("unknown item '" + item + "'");
				out.add(new PrizeRoller.PrizeEntry(item, weight, tier, count));
			}
			if (out.isEmpty()) throw new IllegalStateException("prize pool is empty");
			return List.copyOf(out);
		} catch (IllegalStateException e) {
			throw new IllegalStateException("thecat: malformed " + POOL_PATH + ": " + e.getMessage(), e);
		} catch (Exception e) {
			throw new IllegalStateException("thecat: could not read " + POOL_PATH + ": " + e, e);
		}
	}

	private static void onStopSleeping(LivingEntity entity, BlockPos bedPos) {
		if (!(entity instanceof ServerPlayer player)) return;
		// Fires before Player#stopSleepInBed resets sleepCounter, so this tells a full sleep from leaving the bed early.
		onWake(player, bedPos, player.isSleepingLongEnough());
	}

	/**
	 * The event entry (gated; public for gametests): outside a Skyblock world nothing happens and EMPTY is returned,
	 * whatever cat is nearby; in a Skyblock world {@link #handleWake}. Returns the dropped stack, or EMPTY.
	 */
	public static ItemStack onWake(ServerPlayer player, BlockPos bedPos, boolean fullSleep) {
		if (!SkyblockWorld.isSkyblock(player.level().getServer())) return ItemStack.EMPTY;
		return handleWake(player.level(), player, bedPos, fullSleep);
	}

	/**
	 * The wake-up rule (internal, not gated: reached through {@link #onWake}; public for gametests): after a full sleep, the nearest live special cat owned by
	 * {@code player} within {@link #CAT_RANGE} blocks drops one prize by the bed, unless it is hostile today. The cat's
	 * day state is brought up to date first (SpecialCatEntity#isHostileToday runs the day's roll if this morning's cat
	 * tick has not run yet), so the morning it turns hostile gives no prize. Returns the dropped stack, or EMPTY.
	 */
	public static ItemStack handleWake(ServerLevel level, net.minecraft.world.entity.player.Player player, BlockPos bedPos, boolean fullSleep) {
		if (!fullSleep) return ItemStack.EMPTY;
		SpecialCatEntity cat = level.getEntitiesOfClass(SpecialCatEntity.class,
				player.getBoundingBox().inflate(CAT_RANGE), c -> c.isAlive() && c.isOwnedBy(player)
					&& c.distanceToSqr(player) <= CAT_RANGE * CAT_RANGE)
			.stream().min((a, b) -> Double.compare(a.distanceToSqr(player), b.distanceToSqr(player))).orElse(null);
		if (cat == null || !HungerLogic.canGivePrize(cat.isHostileToday())) return ItemStack.EMPTY;

		RandomSource rnd = level.getRandom();
		ItemStack stack = createPrize(level, cat.getBond(), rnd.nextDouble());
		if (stack.isEmpty()) return ItemStack.EMPTY;
		Block.popResource(level, dropPos(level, bedPos), stack.copy());
		return stack;
	}

	/** Raw wildcard items sorted by id; on an empty result or any exception logs an error and returns an empty list. */
	static List<Item> buildWildcardItems(MinecraftServer server) {
		try {
			List<Item> items = RawItemSource.build(server);
			if (items.isEmpty()) TheCatMod.LOGGER.error("thecat: raw wildcard list is empty; the sleep wildcard is disabled");
			else TheCatMod.LOGGER.info("thecat: raw wildcard list has {} items", items.size());
			return items;
		} catch (RuntimeException e) {
			TheCatMod.LOGGER.error("thecat: could not build the raw wildcard list; the sleep wildcard is disabled", e);
			return List.of();
		}
	}

	private static void rebuildWildcardCache(MinecraftServer server) {
		List<Item> items = buildWildcardItems(server);
		wildcardItems = items;
		wildcardTiers = bucketByTier(items);
	}

	private static List<List<Item>> bucketByTier(List<Item> items) {
		List<List<Item>> buckets = new ArrayList<>(WildcardTiers.TIER_COUNT);
		for (int i = 0; i < WildcardTiers.TIER_COUNT; i++) buckets.add(new ArrayList<>());
		for (Item item : items) {
			int tier = WildcardTiers.tierOf(BuiltInRegistries.ITEM.getKey(item).toString());
			buckets.get(Math.max(0, Math.min(WildcardTiers.TIER_COUNT - 1, tier))).add(item);
		}
		return buckets.stream().map(List::copyOf).toList();
	}

	/** The cached wildcard list (built lazily if a caller runs before SERVER_STARTED). Public for gametests. */
	public static List<Item> wildcardItems(MinecraftServer server) {
		List<Item> l = wildcardItems;
		if (l == null) {
			rebuildWildcardCache(server);
			l = wildcardItems;
		}
		return l;
	}

	/** Wildcard items grouped into tiers 0..3. Public for gametests. */
	public static List<List<Item>> wildcardTiers(MinecraftServer server) {
		List<List<Item>> t = wildcardTiers;
		if (t == null) {
			rebuildWildcardCache(server);
			t = wildcardTiers;
		}
		return t;
	}

	/**
	 * One prize: when {@code wildcardRoll} hits {@link WildcardPrize#isWildcard} and the raw list is not empty, one
	 * bond-ranked raw item (stack size 1, default components); otherwise the bond-gated weighted pool roll. Enchanted
	 * books get a real enchantment either way. Public for gametests; may return an empty stack only if the pool names
	 * an item that vanished.
	 */
	public static ItemStack createPrize(ServerLevel level, int bond, double wildcardRoll) {
		return createPrize(level, bond, wildcardRoll, null);
	}

	/** As above; a non-null {@code poolRoll} in [0, 1) replaces the random draw of the pool roll (gametests only). */
	public static ItemStack createPrize(ServerLevel level, int bond, double wildcardRoll, Double poolRoll) {
		RandomSource rnd = level.getRandom();
		Item item;
		int count = 1;
		List<Item> items = WildcardPrize.isWildcard(wildcardRoll) ? wildcardItems(level.getServer()) : List.of();
		if (!items.isEmpty()) {
			item = WildcardPrize.pickTiered(wildcardTiers(level.getServer()), bond, rnd.nextDouble(), rnd.nextDouble());
		} else {
			RandomGenerator gen = poolRoll == null ? asGenerator(rnd) : new RandomGenerator() {
				@Override public long nextLong() { return 0; }
				@Override public double nextDouble() { return poolRoll; }
			};
			PrizeRoller.PrizeEntry prize = PrizeRoller.roll(pool(), bond, gen);
			item = BuiltInRegistries.ITEM.getOptional(Identifier.parse(prize.itemId())).orElse(Items.AIR);
			count = prize.count();
		}
		ItemStack stack = stackOf(level, item);
		if (!stack.isEmpty()) stack.setCount(Math.min(count, stack.getMaxStackSize()));
		return stack;
	}

	/** Count-1 stack with default components; enchanted books get one real enchantment. Public for gametests. */
	public static ItemStack stackOf(ServerLevel level, Item item) {
		if (item == Items.AIR) return ItemStack.EMPTY;
		ItemStack stack = new ItemStack(item, 1);
		if (item == Items.ENCHANTED_BOOK) enchantBook(level, stack);
		return stack;
	}

	/** The loaded weighted pool (read-only); public for gametests. */
	public static List<PrizeRoller.PrizeEntry> pool() {
		List<PrizeRoller.PrizeEntry> p = pool;
		if (p == null) pool = p = loadPool();
		return p;
	}

	/** One random non-curse enchantment (treasure allowed) at a random level from min to max, using the level's random. */
	private static void enchantBook(ServerLevel level, ItemStack book) {
		RandomSource rnd = level.getRandom();
		List<Holder.Reference<Enchantment>> choices = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
			.listElements().filter(h -> !h.is(EnchantmentTags.CURSE)).toList();
		if (choices.isEmpty()) return;
		Holder.Reference<Enchantment> pick = choices.get(rnd.nextInt(choices.size()));
		int min = pick.value().getMinLevel(), max = Math.max(min, pick.value().getMaxLevel());
		int lvl = min + rnd.nextInt(max - min + 1);
		// For an enchanted book, EnchantmentHelper targets DataComponents.STORED_ENCHANTMENTS.
		EnchantmentHelper.updateEnchantments(book, m -> m.set(pick, lvl));
	}

	/** One block past the foot of the bed; FACING points foot to head. Falls back to above the bed. */
	public static BlockPos dropPos(ServerLevel level, BlockPos bedPos) {
		BlockState state = level.getBlockState(bedPos);
		if (!state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return bedPos.above();
		Direction toFoot = state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
		BlockPos front = bedPos.relative(toFoot, 2);
		return level.getBlockState(front).isAir() ? front : bedPos.above();
	}

	static RandomGenerator asGenerator(RandomSource rs) {
		return new RandomGenerator() {
			@Override public long nextLong() { return rs.nextLong(); }
			@Override public double nextDouble() { return rs.nextDouble(); }
		};
	}
}
