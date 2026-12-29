package com.thecat.logic;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuideBookTest {
    private static String all() { return String.join("\n", GuideBook.pages()); }

    @Test void titleAndAuthor() {
        assertEquals("The Cat: Survival Guide", GuideBook.TITLE);
        assertEquals("The Cat", GuideBook.AUTHOR);
        assertTrue(GuideBook.TITLE.length() <= GuideBook.TITLE_MAX_LENGTH);
        assertEquals(32, GuideBook.TITLE_MAX_LENGTH);
    }

    @Test void pageLimits() {
        List<String> pages = GuideBook.pages();
        assertTrue(pages.size() >= 8 && pages.size() <= 16, "8-16 short pages, got " + pages.size());
        assertTrue(pages.size() <= GuideBook.MAX_PAGES);
        for (int i = 0; i < pages.size(); i++) {
            String p = pages.get(i);
            assertFalse(p.isBlank(), "page " + i + " blank");
            assertTrue(p.length() <= GuideBook.MAX_PAGE_CHARS, "page " + i + " has " + p.length() + " chars");
            int lines = GuideBook.estimatedLines(p, GuideBook.LINE_CHARS);
            assertTrue(lines <= GuideBook.MAX_PAGE_LINES, "page " + i + " wraps to " + lines + " lines: " + p);
        }
        assertTrue(GuideBook.MAX_PAGE_LINES < 14, "keep a line of margin under the ~14 lines a client shows");
    }

    @Test void catRescueTextMatchesIslandEmerge() {
        String t = all();
        assertTrue(t.contains("falls into the void or gets stuck, it climbs back out of the ground at the island spawn"), t);
        assertTrue(t.contains("It does not follow you, so keep an eye on it."));
        assertFalse(t.contains("comes back to you"));
        assertFalse(t.contains("far behind"));
    }

    @Test void neighboursTextUsesTheGridConstants() {
        String t = all();
        assertTrue(t.contains("Islands sit " + IslandSlots.ISLAND_SPACING + " blocks apart, so the next one is a "
            + IslandSlots.ISLAND_GAP + " block bridge away."), t);
        assertTrue(t.contains("Islands sit 64 blocks apart, so the next one is a 39 block bridge away."), t);
        assertTrue(t.contains("A dog only hunts the cats of his own player."), t);
    }

    @Test void lineEstimateWrapsWords() {
        assertEquals(1, GuideBook.estimatedLines("one two", 19));
        assertEquals(3, GuideBook.estimatedLines("aaaaaaaaaa bbbbbbbbbb\n", 19));
        assertEquals(2, GuideBook.estimatedLines("aaaaaaaaaaaaaaaaaaa b", 19));
    }

    @Test void dogAndBloodlineTextMatchTheRules() {
        String t = all();
        assertTrue(t.contains("He stops at unbreakable blocks, obsidian, crying obsidian, bedrock and reinforced deepslate."), t);
        assertTrue(t.contains("He remembers how far he got on each block."), t);
        assertTrue(t.contains("walk after you, but never teleport to you"), t);
        assertTrue(t.contains("Tell one to sit and it stays where it is."), t);
        assertTrue(t.contains("After a full sleep your cat, if it is within " + GuideBook.PRIZE_RANGE + " blocks, leaves a prize by the bed."), t);
        assertTrue(t.contains("It heals when fed and no awake dog is near."), t);
    }

    @Test void noPlaceholders() {
        String t = all();
        for (String bad : List.of("%s", "%d", "TODO", "FIXME", "{}", "null", "NaN")) assertFalse(t.contains(bad), bad);
    }

    @Test void mentionsRealConstants() {
        String t = all();
        assertTrue(t.contains("holds " + HungerBar.MAX + " "));
        assertTrue(t.contains("every " + HungerBar.DRAIN_TICKS / 20 + " s"));
        assertTrue(t.contains((int) HungerBar.STARVE_DAMAGE + " damage every " + HungerBar.STARVE_TICKS / 20 + " s"));
        assertTrue(t.contains(Math.round(HungerLogic.HOSTILE_CHANCE * 100) + "% chance"));
        assertTrue(t.contains(ChewRules.SOFT_TICKS / 20 + " s"));
        assertTrue(t.contains("takes him " + ChewRules.PEN_DIRT_TICKS / 20 / 60 + " min to chew out"));
        assertTrue(t.contains(ChewRules.DEFAULT_TICKS / 20 + " s"));
        assertTrue(t.contains("+" + HungerBar.feedAmount(BondLogic.FoodTier.RAW_FISH) + " hunger"));
        assertTrue(t.contains("+" + BondLogic.gain(BondLogic.FoodTier.RAW_FISH) + "/+" + BondLogic.gain(BondLogic.FoodTier.COOKED_FISH)
            + "/+" + BondLogic.gain(BondLogic.FoodTier.GOLDEN_CARROT) + "/+" + BondLogic.gain(BondLogic.FoodTier.GOLDEN_APPLE)
            + "/+" + BondLogic.gain(BondLogic.FoodTier.ENCHANTED_APPLE) + " bond/day"));
        assertTrue(t.contains(GuideBook.SLEEP_TICKS / 20 + " s"));
        assertTrue(t.contains("puts him to sleep for " + GuideBook.SLEEP_TICKS / 20 + " s"));
        assertTrue(t.contains("wakes and hunts the cat again"));
        assertFalse(t.contains("calms him"));
        assertTrue(t.contains(GuideBook.CAT_MAX_HEALTH + " HP"));
        String first = GuideBook.pages().get(0);
        assertTrue(first.contains("grass island, " + StarterLayout.ISLAND + "x" + StarterLayout.ISLAND
            + " with " + StarterLayout.ISLAND_DEPTH + " blocks of dirt under it"), first);
        assertTrue(first.contains("grass island, 25x25 with 10 blocks of dirt under it"), first);
        assertTrue(first.contains("spruce tree, your cat and this chest"), first);
        String second = GuideBook.pages().get(1);
        assertTrue(second.contains("spruce tree on the island for wood"), second);
        assertTrue(second.contains("gravel"), second);
        assertFalse(t.toLowerCase().contains("sapling"));
        assertTrue(GuideBook.pages().get(GuideBook.pages().size() - 1).contains("water, lava, a fishing rod and gravel"));
        assertFalse(t.contains("Lava: cat gifts"));
        assertTrue(second.contains("cannot be hurt"), second);
        for (String gone : List.of("cube", "room", "wall takes", "per block"))
            assertFalse(t.contains(gone), gone);
        assertTrue(t.contains("Sleeping often leaves " + GuideBook.WOOL_COUNT + " wool from the cat"), t);
        assertFalse(t.contains("Fed tropical fish"), "no wool from feeding");
        assertFalse(t.contains("of the time"), t);
        assertTrue(t.contains("enough for a bed with planks"));
        assertTrue(t.contains("small " + Math.round(WildcardPrize.WILDCARD_CHANCE * 100) + "% chance of a raw item from anywhere in the game (ores, mob drops, plants), but not crafted items"));
        assertFalse(t.contains("any item in the game"), "old unrestricted wildcard text");
        assertTrue(GuideBook.pages().stream().anyMatch(p -> p.startsWith("FEEDING") && p.contains("tropical fish")));
        List<String> pg = GuideBook.pages();
        int prizes = pg.indexOf(pg.stream().filter(p -> p.startsWith("SLEEP PRIZES")).findFirst().orElseThrow());
        assertTrue(pg.get(prizes + 1).contains("raw item") && pg.get(prizes + 1).contains("not crafted"), "wildcard text not right after SLEEP PRIZES");
        // Current values, so a silent constant change is noticed here too.
        for (String s : List.of("takes him 5 min to chew out", "special dirt", "200 s", "55% chance", "120 s", "5 damage every 4 s", "60 s", "500 HP", "leaves 3 wool from the cat", "small 2% chance"))
            assertTrue(t.contains(s), s);
    }

    @Test void dogCellPageNoLongerPromisesUnderAMinute() {
        String t = all();
        assertFalse(t.contains("well under a minute"));
        assertEquals(5, GuideBook.penMinutes());
        assertEquals(ChewRules.PEN_DIRT_TICKS, GuideBook.penMinutes() * 60 * GuideBook.TICKS_PER_SECOND, "whole minutes");
        assertTrue(GuideBook.pages().get(0).contains("special dirt"));
        assertTrue(GuideBook.pages().get(1).contains("takes him " + GuideBook.penMinutes() + " min"));
    }

    @Test void foodListsMatchDataFile() throws IOException {
        String json;
        try (InputStream in = GuideBookTest.class.getResourceAsStream("/data/thecat/food_tiers.json")) {
            json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        com.google.gson.JsonObject o = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
        java.util.List<String> ordinary = new java.util.ArrayList<>();
        o.getAsJsonArray("raw_fish").forEach(e -> ordinary.add(e.getAsString()));
        o.getAsJsonArray("cooked_fish").forEach(e -> ordinary.add(e.getAsString()));
        assertEquals(GuideBook.ORDINARY_IDS.size(), ordinary.size());
        assertEquals(java.util.Set.copyOf(GuideBook.ORDINARY_IDS), java.util.Set.copyOf(ordinary));
        java.util.List<String> premium = new java.util.ArrayList<>();
        o.getAsJsonArray("golden_carrot").forEach(e -> premium.add(e.getAsString()));
        o.getAsJsonArray("golden_apple").forEach(e -> premium.add(e.getAsString()));
        o.getAsJsonArray("enchanted_apple").forEach(e -> premium.add(e.getAsString()));
        assertEquals(GuideBook.PREMIUM_IDS, premium);
        String t = all();
        for (String n : List.of("cod", "salmon", "tropical fish", "golden carrot", "golden apple", "enchanted golden apple")) assertTrue(t.contains(n), n);
    }

    @Test void bloodlineRuleReplacesTheTwoNormalCats() {
        String t = all();
        assertFalse(t.contains("two normal cats"), t);
        assertFalse(t.contains("gone for good"), t);
        assertTrue(t.contains("When the cat dies, its " + GuideBook.BLOODLINE_KITTENS + " bloodline kittens carry on."), t);
        assertTrue(t.contains("The dog hunts them too."), t);
        assertTrue(t.contains("They give no prizes and do not breed."), t);
        assertTrue(t.contains("If they all die, you die and the island starts over."), t);
        assertEquals(2, GuideBook.BLOODLINE_KITTENS);
    }
}
