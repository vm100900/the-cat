package com.thecat.event;

import com.thecat.TheCatMod;
import com.thecat.logic.SkyblockRules;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;

/**
 * The one server-side gate of the mod: {@link #isSkyblock(ServerLevel)}. The island, cat, dog, chest, guide book, slot
 * allocation, bloodline ledger, reset, respawn fix, island rescue anchor and sleep prize only ever happen when it is
 * true; in every other world the mod's blocks and entity types are still registered (so it loads everywhere) but its
 * gameplay does nothing. True only for the overworld of a world whose overworld generator is flat with no non-air
 * layers (the mod's own {@code thecat:skyblock} preset; see {@link SkyblockRules}).
 * <p>
 * Gametests run in an ordinary flat test world (not Skyblock); a test environment can force the gate with
 * {@link #forceForTest(Boolean)}. The override defaults to null (the real detection) and is cleared again by the
 * test environment's teardown.
 */
public final class SkyblockWorld {
	private SkyblockWorld() {}

	/** Gametest override: null = real detection (the default), TRUE/FALSE = forced result for the overworld. */
	private static volatile Boolean forcedForTest;
	/** Gametest hook: receives every "not a Skyblock world" message sent (null = none). */
	private static volatile java.util.function.BiConsumer<ServerPlayer, Component> messageListenerForTest;

	/**
	 * The gate. True only for the overworld level of a Skyblock world (the forced test value, when set, replaces the
	 * detection for the overworld; other dimensions are never Skyblock).
	 */
	public static boolean isSkyblock(ServerLevel level) {
		if (level == null || level.dimension() != Level.OVERWORLD) return false;
		Boolean forced = forcedForTest;
		return forced != null ? forced : detect(level);
	}

	/** The gate for the server's world: {@link #isSkyblock(ServerLevel)} of its overworld. */
	public static boolean isSkyblock(MinecraftServer server) {
		return server != null && isSkyblock(server.overworld());
	}

	/** The real detection, never forced (gametests compare it with the gate). */
	public static boolean detect(ServerLevel level) {
		return level != null && isSkyblockGenerator(level.dimension() == Level.OVERWORLD, level.getChunkSource().getGenerator());
	}

	/**
	 * Detection from a dimension and its chunk generator: a {@link FlatLevelSource} whose layers hold no non-air block,
	 * in the overworld. Public so gametests can feed it the generators of real world presets.
	 */
	public static boolean isSkyblockGenerator(boolean overworld, ChunkGenerator generator) {
		if (!(generator instanceof FlatLevelSource flat)) return SkyblockRules.isSkyblock(overworld, false, 0);
		int solid = 0;
		for (BlockState s : flat.settings().getLayers()) if (s != null && !s.isAir()) solid++;
		return SkyblockRules.isSkyblock(overworld, true, solid);
	}

	/** The single chat line for a player who joined a world that is not Skyblock (lang key with English fallback). */
	public static Component notSkyblockMessage() {
		return Component.translatableWithFallback(SkyblockRules.NOT_SKYBLOCK_MESSAGE_KEY, SkyblockRules.NOT_SKYBLOCK_MESSAGE);
	}

	/** Sends {@link #notSkyblockMessage()} to the player as a system message (the join handler calls it once per join). */
	static void tellNotSkyblock(ServerPlayer player) {
		Component msg = notSkyblockMessage();
		player.sendSystemMessage(msg);
		var listener = messageListenerForTest;
		if (listener != null) listener.accept(player, msg);
	}

	// ---- gametest hooks ----

	/** Gametest hook: forces the gate for the overworld (null restores the real detection). */
	public static void forceForTest(Boolean value) {
		forcedForTest = value;
		TheCatMod.LOGGER.info("thecat: Skyblock gate {} for gametests", value == null ? "back to the real detection" : "forced to " + value);
	}

	/** The current override (null = real detection). */
	public static Boolean forcedForTest() { return forcedForTest; }

	/** Gametest hook: listener for the "not a Skyblock world" message (null removes it). */
	public static void setMessageListenerForTest(java.util.function.BiConsumer<ServerPlayer, Component> listener) {
		messageListenerForTest = listener;
	}
}
