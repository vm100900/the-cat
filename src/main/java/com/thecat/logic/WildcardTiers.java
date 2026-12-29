package com.thecat.logic;

import java.util.Set;

/**
 * Classifies survival raw wildcard item IDs into tiers 0..3 matching {@link PrizeRoller#minBondForTier}.
 * Pure Java so it can be unit-tested without Minecraft.
 */
public final class WildcardTiers {
    public static final int TIER_COUNT = 4;

    private static final Set<String> TIER_3 = Set.of(
        "minecraft:ancient_debris", "minecraft:netherite_scrap", "minecraft:totem_of_undying",
        "minecraft:elytra", "minecraft:heavy_core", "minecraft:nether_star", "minecraft:trident",
        "minecraft:dragon_egg", "minecraft:dragon_head", "minecraft:dragon_breath",
        "minecraft:enchanted_golden_apple", "minecraft:echo_shard", "minecraft:shulker_shell",
        "minecraft:heart_of_the_sea", "minecraft:ominous_trial_key", "minecraft:ominous_bottle",
        "minecraft:netherite_upgrade_smithing_template", "minecraft:sniffer_egg",
        "minecraft:wither_skeleton_skull", "minecraft:wither_rose",
        "minecraft:silence_armor_trim_smithing_template",
        "minecraft:ward_armor_trim_smithing_template",
        "minecraft:sculk_catalyst", "minecraft:sculk_shrieker",
        "minecraft:sponge", "minecraft:wet_sponge"
    );

    private static final Set<String> TIER_2 = Set.of(
        "minecraft:diamond", "minecraft:emerald", "minecraft:blaze_rod", "minecraft:breeze_rod",
        "minecraft:ghast_tear", "minecraft:ender_pearl", "minecraft:nether_wart",
        "minecraft:experience_bottle", "minecraft:chorus_flower", "minecraft:chorus_fruit",
        "minecraft:popped_chorus_fruit", "minecraft:end_stone", "minecraft:shroomlight",
        "minecraft:gilded_blackstone", "minecraft:crying_obsidian", "minecraft:trial_key",
        "minecraft:sculk_sensor", "minecraft:sculk", "minecraft:sculk_vein",
        "minecraft:ochre_froglight", "minecraft:pearlescent_froglight", "minecraft:verdant_froglight",
        "minecraft:bell", "minecraft:goat_horn", "minecraft:nautilus_shell",
        "minecraft:turtle_scute", "minecraft:turtle_egg", "minecraft:golden_apple",
        "minecraft:enchanted_book",
        "minecraft:chainmail_helmet", "minecraft:chainmail_chestplate",
        "minecraft:chainmail_leggings", "minecraft:chainmail_boots"
    );

    private static final Set<String> TIER_1 = Set.of(
        "minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:copper_ingot",
        "minecraft:raw_iron", "minecraft:raw_gold", "minecraft:raw_copper",
        "minecraft:lapis_lazuli", "minecraft:redstone", "minecraft:quartz",
        "minecraft:glowstone_dust", "minecraft:amethyst_shard", "minecraft:amethyst_cluster",
        "minecraft:large_amethyst_bud", "minecraft:medium_amethyst_bud", "minecraft:small_amethyst_bud",
        "minecraft:prismarine_crystals", "minecraft:prismarine_shard", "minecraft:slime_ball",
        "minecraft:honeycomb", "minecraft:honey_bottle", "minecraft:bee_nest",
        "minecraft:leather", "minecraft:armadillo_scute", "minecraft:rabbit_foot",
        "minecraft:phantom_membrane", "minecraft:glow_ink_sac", "minecraft:ink_sac",
        "minecraft:powder_snow_bucket", "minecraft:lava_bucket",
        "minecraft:axolotl_bucket", "minecraft:tadpole_bucket",
        "minecraft:netherrack", "minecraft:soul_sand", "minecraft:soul_soil",
        "minecraft:basalt", "minecraft:smooth_basalt", "minecraft:blackstone",
        "minecraft:crimson_nylium", "minecraft:warped_nylium",
        "minecraft:crimson_fungus", "minecraft:warped_fungus",
        "minecraft:crimson_roots", "minecraft:warped_roots",
        "minecraft:nether_sprouts", "minecraft:warped_wart_block",
        "minecraft:twisting_vines", "minecraft:weeping_vines",
        "minecraft:nether_brick", "minecraft:cracked_nether_bricks",
        "minecraft:cracked_polished_blackstone_bricks",
        "minecraft:resin_brick", "minecraft:resin_clump", "minecraft:copper_golem_statue",
        "minecraft:chipped_anvil", "minecraft:damaged_anvil", "minecraft:ice",
        "minecraft:spore_blossom", "minecraft:torchflower", "minecraft:torchflower_seeds",
        "minecraft:pitcher_plant", "minecraft:pitcher_pod",
        "minecraft:mycelium", "minecraft:podzol", "minecraft:cocoa_beans", "minecraft:bamboo"
    );

    private WildcardTiers() {}

    /** Returns tier 0 (common), 1 (uncommon), 2 (rare), or 3 (endgame/jackpot) for an item id. */
    public static int tierOf(String itemId) {
        if (TIER_3.contains(itemId)) return 3;
        if (TIER_2.contains(itemId)
            || itemId.endsWith("_ore")
            || itemId.endsWith("_armor_trim_smithing_template")
            || itemId.endsWith("_pottery_sherd")
            || itemId.endsWith("_banner_pattern")
            || itemId.startsWith("minecraft:music_disc_")
            || itemId.endsWith("_head")
            || itemId.endsWith("_skull")
            || itemId.endsWith("_horse_armor")
            || itemId.endsWith("_nautilus_armor")) {
            return 2;
        }
        if (TIER_1.contains(itemId)
            || itemId.startsWith("minecraft:exposed_")
            || itemId.startsWith("minecraft:weathered_")
            || itemId.startsWith("minecraft:oxidized_")
            || itemId.endsWith("_coral")
            || itemId.endsWith("_coral_block")
            || itemId.endsWith("_coral_fan")
            || itemId.endsWith("_concrete")
            || itemId.endsWith("_glazed_terracotta")) {
            return 1;
        }
        return 0;
    }
}
