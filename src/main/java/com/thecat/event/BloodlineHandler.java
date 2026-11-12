package com.thecat.event;

import com.mojang.serialization.Codec;
import com.thecat.TheCatMod;
import com.thecat.entity.HostileDogEntity;
import com.thecat.logic.BloodlineLedger;
import com.thecat.logic.StarterLayout;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * The bloodline rule: the player's life is tied to the special cat and its bloodline cats. Ledgers
 * ({@link BloodlineLedger}, one per island owner UUID) are a persistent Fabric attachment on the overworld
 * ServerLevel, so they can be updated when the owner is offline. When the bloodline ends the reset runs once:
 * the owner dies (or is marked to die on next join), the island is deleted and rebuilt at the same origin.
 * <p>
 * Everything here is gated by {@link SkyblockWorld#isSkyblock}: outside a Skyblock world no ledger is registered,
 * updated or read for gameplay ({@link #active} is null), so no reset, kill, pending death, stale-dog discard or
 * resume ever runs, whatever ledgers an old save may hold. A ledger without the void flag (only an island built by
 * the removed surface path could write one) is ignored too.
 */
public final class BloodlineHandler {
	/** Owner UUID string -> serialised ledger. Replaced (never mutated) on every change so the level is marked dirty. */
	public static final AttachmentType<Map<String, String>> LEDGERS = AttachmentRegistry.<Map<String, String>>builder()
		.persistent(Codec.unboundedMap(Codec.STRING, Codec.STRING))
		.buildAndRegister(Identifier.fromNamespaceAndPath(TheCatMod.MOD_ID, "bloodline_ledgers"));

	/** data/thecat/damage_type/bloodline_ended.json; message id thecat.bloodline (lang death.attack.thecat.bloodline). */
	public static final ResourceKey<DamageType> BLOODLINE_ENDED =
		ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(TheCatMod.MOD_ID, "bloodline_ended"));

	private BloodlineHandler() {}

	// ---- ledger storage ----

	public static BloodlineLedger get(MinecraftServer server, UUID owner) {
		Map<String, String> all = server.overworld().getAttached(LEDGERS);
		String s = all == null || owner == null ? null : all.get(owner.toString());
		if (s == null) return null;
		try {
			return BloodlineLedger.parse(s);
		} catch (IllegalArgumentException e) {
			TheCatMod.LOGGER.error("thecat: unreadable bloodline ledger for {}: {}", owner, s, e);
			return null;
		}
	}

	public static void put(MinecraftServer server, UUID owner, BloodlineLedger ledger) {
		ServerLevel level = server.overworld();
		Map<String, String> all = level.getAttached(LEDGERS);
		Map<String, String> next = all == null ? new HashMap<>() : new HashMap<>(all);
		next.put(owner.toString(), ledger.serialize());
		level.setAttached(LEDGERS, Map.copyOf(next));
	}

	/**
	 * The owner's ledger for gameplay: null outside a Skyblock world, when there is none, or when it was not written
	 * for a void island (void flag 0: a pre-Skyblock-only surface island). Every gameplay path reads through this.
	 */
	public static BloodlineLedger active(MinecraftServer server, UUID owner) {
		if (owner == null || !SkyblockWorld.isSkyblock(server)) return null;
		BloodlineLedger l = get(server, owner);
		return l != null && l.voidWorld() ? l : null;
	}

	/** First join (gated): a fresh ledger for the void island built at {@code layout}; nothing outside a Skyblock world. */
	public static void registerIsland(MinecraftServer server, UUID owner, StarterLayout layout) {
		if (!SkyblockWorld.isSkyblock(server)) return;
		put(server, owner, BloodlineLedger.forIsland(layout.sx, layout.sy, layout.sz, true));
	}

	// ---- death callbacks ----

	/**
	 * Special cat died (or was permanently removed); {@code bloodlineIds} are the bloodline cats actually spawned (may
	 * be empty). Never throws: any failure is logged. Ignored while a reset of this owner's island is running (the
	 * reset's own discards must not count as deaths).
	 */
	public static void onSpecialCatDied(MinecraftServer server, UUID owner, List<String> bloodlineIds) {
		try {
			BloodlineLedger l = active(server, owner);
			if (l == null) {
				TheCatMod.LOGGER.debug("thecat: special cat of {} died; no active bloodline ledger (or not a Skyblock world), no reset rule", owner);
				return;
			}
			if (l.resetPending()) return;
			l.markSpecialDied();
			bloodlineIds.forEach(l::addBloodline);
			put(server, owner, l);
			if (bloodlineIds.isEmpty())
				TheCatMod.LOGGER.warn("thecat: no bloodline cat could be spawned for {}; the bloodline ends now", owner);
			checkExtinction(server, owner, defaultKiller(server));
		} catch (RuntimeException e) {
			TheCatMod.LOGGER.error("thecat: bloodline update after the special cat of {} died failed", owner, e);
		}
	}

	/** True when this owner has an active ledger (Skyblock world) and no reset is running (removal callbacks may update it). */
	public static boolean tracksDeaths(MinecraftServer server, UUID owner) {
		BloodlineLedger l = active(server, owner);
		return l != null && !l.resetPending();
	}

	public static void onBloodlineCatDied(MinecraftServer server, UUID owner, String catId) {
		onBloodlineCatDied(server, owner, catId, defaultKiller(server));
	}

	/**
	 * Test-visible: removes the cat (idempotent per UUID) and, if that ended the bloodline, starts the reset once.
	 * True when the reset started now. Never throws; ignored while a reset is running.
	 */
	public static boolean onBloodlineCatDied(MinecraftServer server, UUID owner, String catId, Consumer<UUID> killPlayer) {
		try {
			BloodlineLedger l = active(server, owner);
			if (l == null || l.resetPending()) return false;
			if (l.removeBloodline(catId)) put(server, owner, l);
			return checkExtinction(server, owner, killPlayer);
		} catch (RuntimeException e) {
			TheCatMod.LOGGER.error("thecat: bloodline update after bloodline cat {} of {} died failed", catId, owner, e);
			return false;
		}
	}

	/**
	 * Fires the once-only trigger and runs the reset. True when the trigger fired now (the reset started; if a stage
	 * failed it stays pending and is retried from {@link #tickPendingResets}). Never throws; never fires outside a
	 * Skyblock world.
	 */
	public static boolean checkExtinction(MinecraftServer server, UUID owner, Consumer<UUID> killPlayer) {
		BloodlineLedger l = active(server, owner);
		if (l == null || !l.tryFireExtinction()) return false;
		put(server, owner, l); // PENDING persisted before any world work: an interrupted reset resumes, never repeats a stage
		TheCatMod.LOGGER.info("thecat: the bloodline of {} has ended; resetting the island", owner);
		if (killPlayer != null) KILLERS.put(owner, killPlayer);
		runReset(server, owner, false);
		return true;
	}

	// ---- the reset (resumable) ----

	/** Failed attempts after which an automatic retry is no longer made (logged as an error). */
	public static final int MAX_RESET_ATTEMPTS = 5;
	/** Retry delay after the n-th failure: n * this many ticks. */
	public static final int RESET_RETRY_BACKOFF_TICKS = 10;

	/** Owner -> server tick at which the next retry may run (in memory; rebuilt from the ledgers on server start). */
	private static final Map<UUID, Long> RETRY_AT = new java.util.concurrent.ConcurrentHashMap<>();
	/** Kill callbacks of resets that are still running (tests pass their own); defaultKiller otherwise. */
	private static final Map<UUID, Consumer<UUID>> KILLERS = new java.util.concurrent.ConcurrentHashMap<>();
	/** Gametest kill callbacks, used instead of any other killer for that owner (real death paths call defaultKiller). */
	private static final Map<UUID, Consumer<UUID>> TEST_KILLERS = new java.util.concurrent.ConcurrentHashMap<>();

	/** Test hook: resets of {@code owner} kill through {@code killer} (until {@link #forget}). */
	public static void setKillerForTest(UUID owner, Consumer<UUID> killer) {
		TEST_KILLERS.put(owner, killer);
	}

	/** Gametest failure injection: "owner/stage" keys that throw once. */
	private static final java.util.Set<String> INJECTED_FAILURES = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/**
	 * Test hook: the next {@code "clear"} (mid-way through deleting the island) or {@code "build"} (after the rebuild)
	 * step of {@code owner}'s reset throws once.
	 */
	public static void injectResetFailureForTest(UUID owner, String stage) {
		if (!stage.equals("clear") && !stage.equals("build")) throw new IllegalArgumentException(stage);
		INJECTED_FAILURES.add(owner + "/" + stage);
	}

	private static void maybeFail(UUID owner, String stage) {
		if (!INJECTED_FAILURES.isEmpty() && INJECTED_FAILURES.remove(owner + "/" + stage))
			throw new IllegalStateException("thecat test: injected " + stage + " failure");
	}

	/** Server tick hook and start-up resume of resets that a crash or failure left pending. */
	public static void register() {
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(BloodlineHandler::tickPendingResets);
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			if (!SkyblockWorld.isSkyblock(server)) return; // ledgers of a non-Skyblock world are never resumed
			Map<String, String> all = server.overworld().getAttached(LEDGERS);
			if (all == null) return;
			for (String k : all.keySet()) {
				try {
					UUID owner = UUID.fromString(k);
					BloodlineLedger l = active(server, owner);
					if (l != null && l.resetPending() && l.resetAttempts() < MAX_RESET_ATTEMPTS) {
						TheCatMod.LOGGER.warn("thecat: island reset of {} was interrupted at stage {}; resuming", owner, l.resetStage());
						RETRY_AT.put(owner, 0L);
					}
				} catch (IllegalArgumentException e) {
					TheCatMod.LOGGER.error("thecat: bad owner key {} in the bloodline ledgers", k);
				}
			}
		});
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			RETRY_AT.clear();
			KILLERS.clear();
		});
	}

	/** Retries pending resets whose backoff has passed (Skyblock worlds only; elsewhere the queue is dropped). Never throws. */
	public static void tickPendingResets(MinecraftServer server) {
		if (RETRY_AT.isEmpty()) return;
		if (!SkyblockWorld.isSkyblock(server)) {
			RETRY_AT.clear();
			return;
		}
		long now = server.getTickCount();
		for (Map.Entry<UUID, Long> e : List.copyOf(RETRY_AT.entrySet())) {
			if (e.getValue() > now) continue;
			RETRY_AT.remove(e.getKey());
			runReset(server, e.getKey(), true);
		}
	}

	/**
	 * Runs the reset from the stage stored in the ledger: PENDING -> kill the owner -> KILLED -> discard entities and
	 * clear the island -> CLEARED -> rebuild -> ledger re-armed (special cat alive, empty bloodline, trigger armed,
	 * resets + 1). Each stage is persisted when reached, so a retry never kills twice. A retry from CLEARED deletes the
	 * island again first, so a half-finished rebuild never leaves a second cat or dog. Never throws: a failure is
	 * logged with the origin and owner and retried after a short backoff, at most {@link #MAX_RESET_ATTEMPTS} times.
	 * The single place that kills, deletes and rebuilds: it never runs outside a Skyblock world or for an inactive ledger.
	 */
	static void runReset(MinecraftServer server, UUID owner, boolean retry) {
		BloodlineLedger l = active(server, owner);
		if (l == null || !l.resetPending()) {
			KILLERS.remove(owner);
			return;
		}
		if (!l.hasOrigin()) {
			TheCatMod.LOGGER.error("thecat: bloodline of {} ended but no island origin is stored; no reset", owner);
			KILLERS.remove(owner);
			return;
		}
		StarterLayout layout = new StarterLayout(l.originX(), l.originY(), l.originZ());
		BloodlineLedger.ResetStage stage = l.resetStage();
		try {
			ServerLevel level = server.overworld();
			if (stage == BloodlineLedger.ResetStage.PENDING) {
				TEST_KILLERS.getOrDefault(owner, KILLERS.getOrDefault(owner, defaultKiller(server))).accept(owner); // drops land on the old island and are discarded with it
				l = get(server, owner); // the killer may have set the pending-death flag
				l.advanceReset(BloodlineLedger.ResetStage.KILLED);
				put(server, owner, l);
				stage = BloodlineLedger.ResetStage.KILLED;
			}
			int removed = 0;
			if (stage == BloodlineLedger.ResetStage.KILLED || retry) {
				StarterKitHandler.loadIslandChunks(level, layout);
				removed = discardEntities(level, layout, owner);
				clearIsland(level, layout, owner);
				if (stage == BloodlineLedger.ResetStage.KILLED) {
					l = get(server, owner);
					l.advanceReset(BloodlineLedger.ResetStage.CLEARED);
					put(server, owner, l);
					stage = BloodlineLedger.ResetStage.CLEARED;
				}
			}
			l = get(server, owner);
			int generation = l.resets() + 1;
			var slot = IslandRegistry.entry(server, owner);
			// only slot 0 owns the world spawn (old saves get their slot at server start; islands without a slot: tests)
			boolean ownsWorldSpawn = slot != null && slot.slot() == 0;
			StarterKitHandler.buildWorld(level, layout, owner, generation, 0.0F, ownsWorldSpawn);
			maybeFail(owner, "build");
			l = get(server, owner);
			l.resetAfterRemake();
			put(server, owner, l);
			KILLERS.remove(owner);
			TheCatMod.LOGGER.info("thecat: island of {} at {} {} {} deleted ({} entities) and remade (reset {})",
				owner, layout.sx, layout.sy, layout.sz, removed, l.resets());
		} catch (RuntimeException e) {
			BloodlineLedger cur = get(server, owner);
			if (cur == null) cur = l;
			cur.recordFailedAttempt();
			put(server, owner, cur);
			int n = cur.resetAttempts();
			if (n >= MAX_RESET_ATTEMPTS) {
				TheCatMod.LOGGER.error("thecat: GIVING UP on the island reset of {} at {} {} {} after {} failed attempts (stage {}); "
					+ "the ledger stays pending and the island may be incomplete", owner, layout.sx, layout.sy, layout.sz, n, cur.resetStage(), e);
				KILLERS.remove(owner);
			} else {
				TheCatMod.LOGGER.error("thecat: island reset of {} at {} {} {} failed at stage {} (attempt {} of {}); retrying",
					owner, layout.sx, layout.sy, layout.sz, cur.resetStage(), n, MAX_RESET_ATTEMPTS, e);
				RETRY_AT.put(owner, (long) server.getTickCount() + (long) RESET_RETRY_BACKOFF_TICKS * n);
			}
		}
	}

	/**
	 * Starts a reset for {@code owner} immediately (kills via {@code killPlayer}, deletes and rebuilds the island).
	 * Kept for callers that want the reset without the extinction trigger; public for gametests. Gated like the rest.
	 */
	public static void resetIsland(MinecraftServer server, UUID owner, Consumer<UUID> killPlayer) {
		BloodlineLedger l = active(server, owner);
		if (l == null) return;
		if (!l.resetPending()) {
			l.advanceReset(BloodlineLedger.ResetStage.PENDING);
			put(server, owner, l);
		}
		if (killPlayer != null) KILLERS.put(owner, killPlayer);
		runReset(server, owner, false);
	}

	/** Test helper: drops this owner's ledger (and any pending retry) so cleanup discards never touch it. */
	public static void forget(MinecraftServer server, UUID owner) {
		RETRY_AT.remove(owner);
		TEST_KILLERS.remove(owner);
		KILLERS.remove(owner);
		ServerLevel level = server.overworld();
		Map<String, String> all = level.getAttached(LEDGERS);
		if (all == null || !all.containsKey(owner.toString())) return;
		Map<String, String> next = new HashMap<>(all);
		next.remove(owner.toString());
		level.setAttached(LEDGERS, Map.copyOf(next));
	}

	/** Sets every block of the island box to air without neighbour updates or drops. */
	static void clearIsland(ServerLevel level, StarterLayout l, UUID owner) {
		BlockState air = Blocks.AIR.defaultBlockState();
		int minY = Math.max(level.getMinY(), l.clearMinY()), maxY = Math.min(level.getMaxY(), l.clearMaxY());
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		int h = StarterLayout.ISLAND_HALF;
		for (int x = l.sx - h; x <= l.sx + h; x++) {
			if (x == l.sx && owner != null) maybeFail(owner, "clear"); // test hook: half of the island is already gone
			for (int z = l.sz - h; z <= l.sz + h; z++)
				for (int y = minY; y <= maxY; y++) {
					p.set(x, y, z);
					if (level.getBlockState(p).isAir()) continue;
					if (level.getBlockEntity(p) != null) level.removeBlockEntity(p);
					level.setBlock(p, air, StarterKitHandler.BULK_FLAGS);
				}
		}
	}

	/**
	 * Discards non-player entities in this owner's island box, plus this owner's loaded dogs anywhere in the overworld.
	 * Another player's special cat, bloodline cats and dog that wandered into the box are left alone (they are not part
	 * of this island; once the box is cleared their own void rescue brings them home).
	 */
	static int discardEntities(ServerLevel level, StarterLayout l, UUID owner) {
		int h = StarterLayout.ISLAND_HALF;
		AABB box = new AABB(l.sx - h, l.clearMinY(), l.sz - h, l.sx + h + 1, l.clearMaxY() + 1, l.sz + h + 1);
		List<Entity> doomed = new java.util.ArrayList<>(level.getEntities((Entity) null, box,
			e -> !(e instanceof Player) && !belongsToAnotherIsland(e, owner)));
		for (HostileDogEntity dog : level.getEntities(TheCatMod.HOSTILE_DOG, d -> owner.equals(d.getIslandOwner())))
			if (!doomed.contains(dog)) doomed.add(dog);
		doomed.forEach(Entity::discard);
		return doomed.size();
	}

	/** A mod cat or dog linked to an island owner other than {@code owner}. */
	public static boolean belongsToAnotherIsland(Entity e, UUID owner) {
		UUID other = islandOwnerOf(e);
		return other != null && !other.equals(owner);
	}

	/** Island owner of the special cat (tame owner), a bloodline cat or the dog; null for anything else or unlinked. */
	public static UUID islandOwnerOf(Entity e) {
		if (e instanceof com.thecat.entity.SpecialCatEntity c) return c.getOwnerReference() == null ? null : c.getOwnerReference().getUUID();
		if (e instanceof com.thecat.entity.BloodlineCatEntity c) return c.getIslandOwner();
		if (e instanceof HostileDogEntity d) return d.getIslandOwner();
		return null;
	}

	/** A dog built for an island generation older than the owner's current one (it missed the reset unloaded); Skyblock only. */
	public static boolean isStaleIslandDog(MinecraftServer server, UUID owner, int generation) {
		BloodlineLedger l = active(server, owner);
		return l != null && generation < l.resets();
	}

	// ---- killing the owner ----

	/** Online and alive: killed now. Online but already dead: left alone. Offline: killed on next join. */
	public static Consumer<UUID> defaultKiller(MinecraftServer server) {
		return owner -> {
			ServerPlayer p = server.getPlayerList().getPlayer(owner);
			if (p == null) {
				BloodlineLedger l = get(server, owner);
				if (l != null) {
					l.setPendingDeath(true);
					put(server, owner, l);
				}
				TheCatMod.LOGGER.info("thecat: owner {} is offline; they die when they next join", owner);
			} else if (p.isAlive()) {
				killForBloodline(p);
			}
		};
	}

	/** Vanilla death with the custom damage type (bypasses armour, totems and creative invulnerability). */
	public static void killForBloodline(ServerPlayer player) {
		DamageSource src = player.damageSources().source(BLOODLINE_ENDED);
		player.hurtServer(player.level(), src, Float.MAX_VALUE);
		if (player.isAlive()) TheCatMod.LOGGER.warn("thecat: {} survived the end of the bloodline", player.getName().getString());
	}

	/** Join hook: applies a death left pending while the owner was offline, once. */
	public static void onJoin(ServerPlayer player) {
		onJoin(player, BloodlineHandler::killForBloodline);
	}

	/**
	 * As {@link #onJoin(ServerPlayer)} with the kill pluggable (gametests). True when the pending death was applied.
	 * Never applies a death outside a Skyblock world.
	 */
	public static boolean onJoin(ServerPlayer player, Consumer<ServerPlayer> kill) {
		MinecraftServer server = player.level().getServer();
		BloodlineLedger l = active(server, player.getUUID());
		if (l == null || !l.pendingDeath()) return false;
		l.setPendingDeath(false);
		put(server, player.getUUID(), l);
		kill.accept(player);
		return true;
	}
}
