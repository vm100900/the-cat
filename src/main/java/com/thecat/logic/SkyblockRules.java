package com.thecat.logic;

/**
 * Pure "is this a Skyblock world?" decision (no Minecraft imports). The mod only does anything in a world whose
 * overworld uses a flat generator with no non-air layers: the mod's own world preset {@code thecat:skyblock}
 * ({@code data/thecat/worldgen/world_preset/skyblock.json}: overworld {@code minecraft:flat}, {@code layers: []}).
 * Noise worlds (normal, large biomes, amplified, single biome), ordinary superflat presets (any solid layer) and every
 * dimension other than the overworld are not Skyblock. A superflat world someone else made with only air layers (for
 * example vanilla's "The Void" flat preset) also counts as Skyblock; that is accepted.
 * <p>
 * {@code com.thecat.event.SkyblockWorld} feeds the running world into {@link #isSkyblock(boolean, boolean, int)}; that
 * is the only gate of every gameplay entry point.
 */
public final class SkyblockRules {
    private SkyblockRules() {}

    /** The mod's world preset (Create World screen: "Skyblock"). */
    public static final String PRESET_ID = "thecat:skyblock";
    /** Generator type id of a flat (superflat) chunk generator in world preset JSON. */
    public static final String FLAT_GENERATOR_TYPE = "minecraft:flat";
    /** Dimension id of the overworld in world preset JSON. */
    public static final String OVERWORLD_ID = "minecraft:overworld";

    /** Lang key of the one chat line a player gets on joining a world that is not Skyblock. */
    public static final String NOT_SKYBLOCK_MESSAGE_KEY = "message.thecat.not_skyblock";
    /** The same text in English (also the fallback when the lang file is missing on a client). */
    public static final String NOT_SKYBLOCK_MESSAGE =
        "The Cat only works in Skyblock worlds. Create a new world with the Skyblock world type to play.";

    /**
     * True only for the overworld with a flat generator whose layers hold no non-air block (none at all, or only air).
     *
     * @param overworld      the dimension is the overworld
     * @param flatGenerator  the dimension's chunk generator is a flat (superflat) generator
     * @param nonAirLayers   number of flat layers whose block is not air (0 for {@code layers: []})
     */
    public static boolean isSkyblock(boolean overworld, boolean flatGenerator, int nonAirLayers) {
        return overworld && flatGenerator && nonAirLayers == 0;
    }

    /** Plain-id form of {@link #isSkyblock(boolean, boolean, int)} (world preset JSON, tests). */
    public static boolean isSkyblock(String dimensionId, String generatorType, java.util.List<String> layerBlockIds) {
        int solid = 0;
        for (String id : layerBlockIds) if (!isAirBlockId(id)) solid++;
        return isSkyblock(OVERWORLD_ID.equals(normalise(dimensionId)), FLAT_GENERATOR_TYPE.equals(normalise(generatorType)), solid);
    }

    /** The three vanilla air blocks ({@code minecraft:air}, {@code cave_air}, {@code void_air}); a missing namespace means minecraft. */
    public static boolean isAirBlockId(String id) {
        String n = normalise(id);
        return n.equals("minecraft:air") || n.equals("minecraft:cave_air") || n.equals("minecraft:void_air");
    }

    private static String normalise(String id) {
        if (id == null) return "";
        return id.indexOf(':') < 0 ? "minecraft:" + id : id;
    }
}
