package com.thecat.logic;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DataFilesTest {
    private static String load(String name) throws IOException {
        try (InputStream in = DataFilesTest.class.getResourceAsStream("/data/thecat/" + name)) {
            assertTrue(in != null, "missing classpath resource " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static com.google.gson.JsonArray prizeArray() throws IOException {
        return com.google.gson.JsonParser.parseString(load("prize_pool.json")).getAsJsonArray();
    }

    @Test void prizePoolIsNonEmptyWithValidEntries() throws IOException {
        var arr = prizeArray();
        assertEquals(9, arr.size(), "entry count");
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (var el : arr) {
            var o = el.getAsJsonObject();
            assertTrue(ids.add(o.get("item").getAsString()), "duplicate item " + o);
            assertTrue(o.get("weight").getAsInt() > 0, "weight must be positive: " + o);
            int tier = o.get("tier").getAsInt();
            assertTrue(tier >= 0 && tier <= 3, "tier must be 0..3: " + o);
            if (o.has("count")) {
                int c = o.get("count").getAsInt();
                assertTrue(c >= 1 && c <= 64, "count must be 1..64: " + o);
            }
            assertTrue(o.keySet().stream().allMatch(k -> java.util.Set.of("item", "weight", "tier", "count").contains(k)), "unknown field " + o);
        }
        assertFalse(ids.contains("minecraft:lava_bucket"), "lava bucket is in starter chest, not prize pool");
    }

    @Test void woolEntryGivesThreeWoolAtAboutHalfTheBaseWeight() throws IOException {
        long total = 0, wool = 0;
        for (var el : prizeArray()) {
            var o = el.getAsJsonObject();
            total += o.get("weight").getAsInt();
            if (o.get("item").getAsString().equals("minecraft:white_wool")) {
                wool += o.get("weight").getAsInt();
                assertEquals(0, o.get("tier").getAsInt(), "wool weight must not grow with bond");
                assertEquals(GuideBook.WOOL_COUNT, o.get("count").getAsInt());
                assertEquals(3, o.get("count").getAsInt());
            }
        }
        assertTrue(wool > 0, "wool entry missing");
        double share = (double) wool / total;
        assertTrue(share >= 0.4 && share <= 0.6, "wool share at bond 0 was " + share);
    }

    @Test void foodTiersIsNonEmpty() throws IOException {
        String json = load("food_tiers.json");
        assertFalse(json.isBlank());
        com.google.gson.JsonObject o = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
        for (BondLogic.FoodTier tier : BondLogic.FoodTier.values()) {
            String key = tier.name().toLowerCase(java.util.Locale.ROOT);
            assertTrue(o.has(key), "missing tier " + key);
            assertFalse(o.getAsJsonArray(key).isEmpty(), "empty tier " + key);
        }
        java.util.List<String> rawFish = new java.util.ArrayList<>();
        o.getAsJsonArray("raw_fish").forEach(e -> rawFish.add(e.getAsString()));
        assertEquals(java.util.List.of("minecraft:cod", "minecraft:salmon", "minecraft:tropical_fish"), rawFish);
        java.util.List<String> cookedFish = new java.util.ArrayList<>();
        o.getAsJsonArray("cooked_fish").forEach(e -> cookedFish.add(e.getAsString()));
        assertEquals(java.util.List.of("minecraft:cooked_cod", "minecraft:cooked_salmon"), cookedFish);
        assertEquals("minecraft:golden_carrot", o.getAsJsonArray("golden_carrot").get(0).getAsString());
        assertEquals("minecraft:golden_apple", o.getAsJsonArray("golden_apple").get(0).getAsString());
        assertEquals("minecraft:enchanted_golden_apple", o.getAsJsonArray("enchanted_apple").get(0).getAsString());
    }

    private static com.google.gson.JsonObject json(String path) throws IOException {
        try (InputStream in = DataFilesTest.class.getResourceAsStream(path)) {
            assertTrue(in != null, "missing classpath resource " + path);
            return com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test void skyblockPresetIsVoidOverworldWithVanillaNetherAndEnd() throws IOException {
        com.google.gson.JsonObject dims = json("/data/thecat/worldgen/world_preset/skyblock.json").getAsJsonObject("dimensions");
        assertEquals(3, dims.size());
        com.google.gson.JsonObject ow = dims.getAsJsonObject("minecraft:overworld");
        assertEquals("minecraft:overworld", ow.get("type").getAsString());
        com.google.gson.JsonObject gen = ow.getAsJsonObject("generator");
        assertEquals("minecraft:flat", gen.get("type").getAsString());
        com.google.gson.JsonObject st = gen.getAsJsonObject("settings");
        assertEquals("minecraft:the_void", st.get("biome").getAsString());
        assertEquals(0, st.getAsJsonArray("layers").size());
        assertEquals(0, st.getAsJsonArray("structure_overrides").size());
        assertFalse(st.get("features").getAsBoolean(), "features would place the vanilla void stone platform");
        assertFalse(st.get("lakes").getAsBoolean());
        com.google.gson.JsonObject nether = dims.getAsJsonObject("minecraft:the_nether").getAsJsonObject("generator");
        assertEquals("minecraft:noise", nether.get("type").getAsString());
        assertEquals("minecraft:nether", nether.get("settings").getAsString());
        com.google.gson.JsonObject end = dims.getAsJsonObject("minecraft:the_end").getAsJsonObject("generator");
        assertEquals("minecraft:noise", end.get("type").getAsString());
        assertEquals("minecraft:end", end.get("settings").getAsString());
    }

    @Test void skyblockPresetIsListedAndNamed() throws IOException {
        com.google.gson.JsonObject tag = json("/data/minecraft/tags/worldgen/world_preset/normal.json");
        assertFalse(tag.get("replace").getAsBoolean(), "must not replace the vanilla preset list");
        assertTrue(tag.getAsJsonArray("values").contains(new com.google.gson.JsonPrimitive("thecat:skyblock")));
        assertEquals("Skyblock", json("/assets/thecat/lang/en_us.json").get("generator.thecat.skyblock").getAsString());
    }
}
