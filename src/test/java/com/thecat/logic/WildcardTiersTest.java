package com.thecat.logic;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WildcardTiersTest {
    @Test void ranksMaterialsAcrossFourTiers() {
        for (String t0 : List.of("minecraft:dirt", "minecraft:sand", "minecraft:coal", "minecraft:bone", "minecraft:oak_sapling")) {
            assertEquals(0, WildcardTiers.tierOf(t0), t0);
        }
        for (String t1 : List.of("minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:copper_ingot", "minecraft:lapis_lazuli", "minecraft:redstone", "minecraft:leather", "minecraft:exposed_copper", "minecraft:brain_coral")) {
            assertEquals(1, WildcardTiers.tierOf(t1), t1);
        }
        for (String t2 : List.of("minecraft:diamond", "minecraft:emerald", "minecraft:diamond_ore", "minecraft:blaze_rod", "minecraft:ender_pearl", "minecraft:music_disc_pigstep", "minecraft:coast_armor_trim_smithing_template", "minecraft:angler_pottery_sherd")) {
            assertEquals(2, WildcardTiers.tierOf(t2), t2);
        }
        for (String t3 : List.of("minecraft:ancient_debris", "minecraft:netherite_scrap", "minecraft:totem_of_undying", "minecraft:elytra", "minecraft:heavy_core", "minecraft:nether_star", "minecraft:echo_shard", "minecraft:enchanted_golden_apple", "minecraft:wither_skeleton_skull", "minecraft:netherite_upgrade_smithing_template")) {
            assertEquals(3, WildcardTiers.tierOf(t3), t3);
        }
        for (String id : List.of("minecraft:dirt", "minecraft:iron_ingot", "minecraft:diamond", "minecraft:ancient_debris")) {
            int t = WildcardTiers.tierOf(id);
            assertTrue(t >= 0 && t <= 3);
        }
    }
}
