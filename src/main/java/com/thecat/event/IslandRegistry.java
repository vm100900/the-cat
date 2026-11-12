package com.thecat.event;

import com.mojang.serialization.Codec;
import com.thecat.TheCatMod;
import com.thecat.logic.BloodlineLedger;
import com.thecat.logic.IslandSlotBook;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * World-level island slots: one {@link IslandSlotBook} saved as a persistent Fabric data attachment on the overworld
 * {@link ServerLevel} (the same world-level storage the bloodline ledgers use; Fabric writes level attachments into
 * the level's saved data, so it survives restarts and is readable while the owner is offline).
 */
public final class IslandRegistry {
	public static final AttachmentType<String> ISLAND_SLOTS = AttachmentRegistry.<String>builder()
		.persistent(Codec.STRING)
		.buildAndRegister(Identifier.fromNamespaceAndPath(TheCatMod.MOD_ID, "island_slots"));

	private IslandRegistry() {}

	/** Mod init: loads the attachment type before any world is read, and adopts old islands at server start. */
	public static void register() {
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			try {
				adoptLegacyIslands(server);
			} catch (RuntimeException e) {
				TheCatMod.LOGGER.error("thecat: adopting old islands into the slot book failed", e);
			}
		});
	}

	/** A copy of the stored book (an empty book when none is stored or it is unreadable). */
	public static IslandSlotBook book(MinecraftServer server) {
		String s = server.overworld().getAttached(ISLAND_SLOTS);
		try {
			return IslandSlotBook.parse(s);
		} catch (IllegalArgumentException e) {
			TheCatMod.LOGGER.error("thecat: unreadable island slot book: {}", s, e);
			return new IslandSlotBook();
		}
	}

	public static void save(MinecraftServer server, IslandSlotBook book) {
		server.overworld().setAttached(ISLAND_SLOTS, book.serialize());
	}

	public static IslandSlotBook.Entry entry(MinecraftServer server, UUID owner) {
		return owner == null ? null : book(server).get(owner.toString());
	}

	/**
	 * The owner's island standing cell (overworld): from the island book, else from the owner's active bloodline ledger
	 * origin (islands built by tests or before slots existed); null when the owner has no island, and always null
	 * outside a Skyblock world ({@link SkyblockWorld#isSkyblock}), so the respawn fix and the cat's and dog's
	 * rescue-to-island never act there.
	 */
	public static BlockPos standingCell(MinecraftServer server, UUID owner) {
		if (owner == null || !SkyblockWorld.isSkyblock(server)) return null;
		IslandSlotBook.Entry e = entry(server, owner);
		if (e != null) return new BlockPos(e.standX(), e.standY(), e.standZ());
		BloodlineLedger l = BloodlineHandler.active(server, owner);
		if (l != null && l.hasOrigin()) return new BlockPos(l.originX(), l.originY() + 1, l.originZ());
		return null;
	}

	/** Test hook: records an island entry for {@code owner} with an explicit origin (no grid allocation). */
	public static void putForTest(MinecraftServer server, UUID owner, int slot, int x, int y, int z) {
		IslandSlotBook b = book(server);
		b.put(owner.toString(), new IslandSlotBook.Entry(slot, x, y, z));
		save(server, b);
	}

	/** Test hook: drops the owner's entry (the slot index stays used). */
	public static void forget(MinecraftServer server, UUID owner) {
		IslandSlotBook b = book(server);
		if (b.remove(owner.toString())) save(server, b);
	}

	/**
	 * Server start: an old save has started players with bloodline ledgers but no island book. Each such owner adopts
	 * a slot at their existing origin (the old builds all sit at the world spawn = slot 0's grid point), so a new
	 * player is never given a grid point that already holds an island. Skyblock worlds only (void ledgers only).
	 */
	public static void adoptLegacyIslands(MinecraftServer server) {
		if (!SkyblockWorld.isSkyblock(server)) return;
		Map<String, String> all = server.overworld().getAttached(BloodlineHandler.LEDGERS);
		if (all == null || all.isEmpty()) return;
		IslandSlotBook b = book(server);
		BlockPos spawn = server.overworld().getRespawnData().pos();
		boolean changed = false;
		for (String k : new java.util.TreeSet<>(all.keySet())) {
			if (b.has(k)) continue;
			UUID owner;
			try { owner = UUID.fromString(k); } catch (IllegalArgumentException e) { continue; }
			BloodlineLedger l = BloodlineHandler.active(server, owner);
			if (l == null || !l.hasOrigin()) continue;
			b.adoptLegacy(k, l.originX(), l.originY(), l.originZ(), spawn.getX(), l.originY(), spawn.getZ());
			changed = true;
			TheCatMod.LOGGER.info("thecat: adopted the existing island of {} at {} {} {} as slot {}",
				owner, l.originX(), l.originY(), l.originZ(), b.get(k).slot());
		}
		if (changed) save(server, b);
	}
}
