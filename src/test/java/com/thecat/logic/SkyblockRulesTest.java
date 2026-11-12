package com.thecat.logic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The pure "Skyblock or not" decision that gates the whole mod, from plain inputs and real preset JSON. */
class SkyblockRulesTest {
    private static JsonObject json(String path) throws IOException {
        try (InputStream in = SkyblockRulesTest.class.getResourceAsStream(path)) {
            assertNotNull(in, "missing classpath resource " + path);
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    /** Generator kind and layer blocks of one dimension of a world preset JSON, fed into the pure rule. */
    private static boolean decide(String dimensionId, JsonObject generator) {
        String type = generator.get("type").getAsString();
        List<String> layers = new ArrayList<>();
        JsonObject settings = generator.has("settings") && generator.get("settings").isJsonObject()
            ? generator.getAsJsonObject("settings") : null;
        if (settings != null && settings.has("layers"))
            for (JsonElement e : settings.getAsJsonArray("layers")) {
                JsonObject layer = e.getAsJsonObject();
                if (!layer.has("height") || layer.get("height").getAsInt() > 0) layers.add(layer.get("block").getAsString());
            }
        return SkyblockRules.isSkyblock(dimensionId, type, layers);
    }

    @Test void onlyTheOverworldWithAFlatGeneratorAndNoSolidLayerIsSkyblock() {
        assertTrue(SkyblockRules.isSkyblock(true, true, 0), "flat overworld with no solid layer");
        assertFalse(SkyblockRules.isSkyblock(true, true, 1), "ordinary superflat (solid layers) is not Skyblock");
        assertFalse(SkyblockRules.isSkyblock(true, true, 4), "default superflat: bedrock, 2 dirt, grass");
        assertFalse(SkyblockRules.isSkyblock(true, false, 0), "noise worlds are never Skyblock");
        assertFalse(SkyblockRules.isSkyblock(false, true, 0), "another dimension is never Skyblock, even if empty and flat");
        assertFalse(SkyblockRules.isSkyblock(false, false, 0), "the Nether and End (noise)");
    }

    @Test void airOnlyLayersCountAsSkyblock() {
        // an all-air superflat made by someone else (vanilla's "The Void" flat preset has one air layer) also counts
        assertTrue(SkyblockRules.isSkyblock(SkyblockRules.OVERWORLD_ID, SkyblockRules.FLAT_GENERATOR_TYPE, List.of()));
        assertTrue(SkyblockRules.isSkyblock("overworld", "flat", List.of("minecraft:air")), "ids without a namespace");
        assertTrue(SkyblockRules.isSkyblock(SkyblockRules.OVERWORLD_ID, SkyblockRules.FLAT_GENERATOR_TYPE,
            List.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air")));
        assertFalse(SkyblockRules.isSkyblock(SkyblockRules.OVERWORLD_ID, SkyblockRules.FLAT_GENERATOR_TYPE,
            List.of("minecraft:air", "minecraft:glass")), "one solid layer is enough to be an ordinary superflat");
        assertFalse(SkyblockRules.isAirBlockId("minecraft:barrier"));
        assertFalse(SkyblockRules.isAirBlockId(null));
    }

    @Test void theModsOwnPresetIsSkyblockInTheOverworldOnly() throws IOException {
        JsonObject dims = json("/data/thecat/worldgen/world_preset/skyblock.json").getAsJsonObject("dimensions");
        JsonObject overworld = dims.getAsJsonObject("minecraft:overworld").getAsJsonObject("generator");
        assertEquals("minecraft:flat", overworld.get("type").getAsString(), "overworld generator kind");
        JsonArray layers = overworld.getAsJsonObject("settings").getAsJsonArray("layers");
        assertEquals(0, layers.size(), "the Skyblock overworld has no layers at all");
        assertTrue(decide("minecraft:overworld", overworld), "thecat:skyblock overworld must pass the gate");
        assertFalse(decide("minecraft:the_nether", dims.getAsJsonObject("minecraft:the_nether").getAsJsonObject("generator")));
        assertFalse(decide("minecraft:the_end", dims.getAsJsonObject("minecraft:the_end").getAsJsonObject("generator")));
        // the overworld generator itself in another dimension slot is still not Skyblock
        assertFalse(decide("minecraft:the_nether", overworld));
        assertEquals("thecat:skyblock", SkyblockRules.PRESET_ID);
    }

    @Test void normalAndOrdinarySuperflatGeneratorsAreNotSkyblock() {
        JsonObject normal = JsonParser.parseString("""
            {"type": "minecraft:noise", "biome_source": {"type": "minecraft:multi_noise", "preset": "minecraft:overworld"},
             "settings": "minecraft:overworld"}""").getAsJsonObject();
        JsonObject classicFlat = JsonParser.parseString("""
            {"type": "minecraft:flat", "settings": {"biome": "minecraft:plains", "features": false, "lakes": false,
             "layers": [{"block": "minecraft:bedrock", "height": 1}, {"block": "minecraft:dirt", "height": 2},
                        {"block": "minecraft:grass_block", "height": 1}], "structure_overrides": []}}""").getAsJsonObject();
        JsonObject theVoid = JsonParser.parseString("""
            {"type": "minecraft:flat", "settings": {"biome": "minecraft:the_void", "features": true, "lakes": false,
             "layers": [{"block": "minecraft:air", "height": 1}], "structure_overrides": []}}""").getAsJsonObject();
        assertFalse(decide("minecraft:overworld", normal), "a normal (noise) world");
        assertFalse(decide("minecraft:overworld", classicFlat), "the classic superflat preset");
        assertTrue(decide("minecraft:overworld", theVoid), "vanilla's all-air 'The Void' superflat counts (documented)");
        assertFalse(decide("minecraft:the_end", theVoid), "never in another dimension");
    }

    @Test void notSkyblockMessageIsPlainAndInTheLangFile() throws IOException {
        String text = SkyblockRules.NOT_SKYBLOCK_MESSAGE;
        assertEquals(text, json("/assets/thecat/lang/en_us.json").get(SkyblockRules.NOT_SKYBLOCK_MESSAGE_KEY).getAsString(),
            "lang file and fallback text differ");
        assertEquals("message.thecat.not_skyblock", SkyblockRules.NOT_SKYBLOCK_MESSAGE_KEY);
        assertTrue(text.contains("Skyblock") && text.length() < 200, "short message naming the world type");
        assertFalse(text.contains("§") || text.contains("%") || text.contains("\n"), "plain text only");
    }
}
