package com.thecat.logic;

import java.util.Set;

/**
 * Pure chew-time rules for the hostile dog (no Minecraft imports). The goal additionally treats every block whose
 * destroy speed is negative (unbreakable, e.g. modded bedrock-likes) as immune; that check needs the block state and
 * lives in {@code HostileDogEntity.isChewable}.
 */
public final class ChewRules {
    private static final Set<String> SOFT = Set.of("minecraft:dirt","minecraft:gravel","minecraft:sand");

    /**
     * Ids the dog never chews. Unbreakable or technical blocks (portals, barrier, command/structure/test blocks, light,
     * spawners, vaults), and the hard "protection" blocks a player uses to hold him (obsidian family, bedrock,
     * reinforced deepslate, respawn anchor, beacon). Containers (chests, barrels, shulker boxes, furnaces, hoppers,
     * droppers, dispensers, lecterns), signs and banners stay chewable at the default time on purpose: they are normal
     * breakable blocks, and a block entity's contents still drop when the dog breaks it.
     */
    public static final Set<String> IMMUNE = Set.of(
        "minecraft:obsidian", "minecraft:crying_obsidian", "minecraft:bedrock", "minecraft:reinforced_deepslate",
        "minecraft:end_portal", "minecraft:end_portal_frame", "minecraft:end_gateway", "minecraft:nether_portal",
        "minecraft:barrier", "minecraft:light", "minecraft:structure_void",
        "minecraft:command_block", "minecraft:chain_command_block", "minecraft:repeating_command_block",
        "minecraft:structure_block", "minecraft:jigsaw", "minecraft:test_block", "minecraft:test_instance_block",
        "minecraft:spawner", "minecraft:trial_spawner", "minecraft:vault",
        "minecraft:beacon", "minecraft:respawn_anchor");

    /** Slow-down factor applied to the original chew times (40 soft / 400 default). */
    public static final int CHEW_SLOWDOWN = 10;
    public static final int BASE_SOFT_TICKS = 40;
    public static final int BASE_DEFAULT_TICKS = 400;
    /** Dirt, gravel, sand, any id ending in {@code _wool}: 400 ticks (20 s). */
    public static final int SOFT_TICKS = BASE_SOFT_TICKS * CHEW_SLOWDOWN;
    /** Every other chewable block (grass, stone, wood, glass, containers...): 4000 ticks (200 s). */
    public static final int DEFAULT_TICKS = BASE_DEFAULT_TICKS * CHEW_SLOWDOWN;

    /** The mod's special dirt that walls the dog in at the start (looks like dirt, never drops). */
    public static final String PEN_DIRT_ID = "thecat:dog_pen_dirt";
    /** Dog pen dirt: 6000 ticks (5 minutes) per block. */
    public static final int PEN_DIRT_TICKS = 6000;

    private ChewRules() {}

    public static boolean isImmune(String id) {
        return IMMUNE.contains(id);
    }

    /** Ticks of chewing to break the block with this id; Integer.MAX_VALUE for immune ids. */
    public static int ticksToBreak(String id) {
        if (isImmune(id)) return Integer.MAX_VALUE;
        if (PEN_DIRT_ID.equals(id)) return PEN_DIRT_TICKS;
        if (SOFT.contains(id) || id.endsWith("_wool")) return SOFT_TICKS;
        return DEFAULT_TICKS;
    }
}
