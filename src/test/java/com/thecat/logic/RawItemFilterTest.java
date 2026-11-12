package com.thecat.logic;

import com.thecat.logic.RawItemFilter.Recipe;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RawItemFilterTest {
    private static Recipe r(String result, int count, String... slotItems) {
        List<Set<String>> slots = new ArrayList<>();
        for (String s : slotItems) slots.add(Set.of(s.split("\\|")));
        return new Recipe(slots, result, count);
    }

    private static List<String> raw(List<String> items, Recipe... recipes) {
        return RawItemFilter.rawBaseUnits(items, List.of(recipes));
    }

    @Test void planksCraftedLogRaw() {
        List<String> out = raw(List.of("log", "planks", "stick"), r("planks", 4, "log"), r("stick", 4, "planks", "planks"));
        assertEquals(List.of("log"), out);
    }

    @Test void diamondBlockCycleKeepsOnlyDiamond() {
        Recipe toBlock = r("diamond_block", 1, "diamond", "diamond", "diamond", "diamond", "diamond", "diamond", "diamond", "diamond", "diamond");
        Recipe toGem = r("diamond", 9, "diamond_block");
        assertEquals(List.of("diamond"), raw(List.of("diamond", "diamond_block"), toBlock, toGem));
        assertEquals(List.of("diamond"), raw(List.of("diamond_block", "diamond"), toGem, toBlock), "order-independent");
    }

    @Test void ironNuggetIngotBlockKeepsOnlyIngot() {
        String[] nine = Collections.nCopies(9, "iron_nugget").toArray(String[]::new);
        String[] nineIngots = Collections.nCopies(9, "iron_ingot").toArray(String[]::new);
        List<String> out = raw(List.of("iron_nugget", "iron_ingot", "iron_block"),
            r("iron_ingot", 1, nine), r("iron_nugget", 9, "iron_ingot"),
            r("iron_block", 1, nineIngots), r("iron_ingot", 9, "iron_block"));
        assertEquals(List.of("iron_ingot"), out);
    }

    @Test void extraIngredientInsideCycleStaysRaw() {
        // copper_ingot -> copper_block -> (+honeycomb) waxed_copper_block -> copper_ingot: honeycomb alone cannot make it.
        String[] nine = Collections.nCopies(9, "copper_ingot").toArray(String[]::new);
        List<String> out = raw(List.of("copper_ingot", "copper_block", "waxed_copper_block", "honeycomb"),
            r("copper_block", 1, nine), r("copper_ingot", 9, "copper_block"),
            r("waxed_copper_block", 1, "copper_block", "honeycomb"), r("copper_ingot", 9, "waxed_copper_block"));
        assertEquals(List.of("copper_ingot", "honeycomb"), out);
    }

    @Test void chainKeepsOnlyStart() {
        assertEquals(List.of("A"), raw(List.of("A", "B", "C"), r("B", 1, "A"), r("C", 1, "B")));
    }

    @Test void cycleFedFromOutsideIsWhollyExcluded() {
        // string -> white_wool; white_wool <-> red_wool via dyes: the cycle has no raw member.
        List<String> out = raw(List.of("string", "white_wool", "red_wool", "red_dye", "white_dye"),
            r("white_wool", 1, "string", "string", "string", "string"),
            r("red_wool", 1, "white_wool|red_wool", "red_dye"), r("white_wool", 1, "red_wool|white_wool", "white_dye"));
        assertEquals(List.of("red_dye", "string", "white_dye"), out);
    }

    @Test void tagIngredientExpands() {
        Map<String, Set<String>> tags = Map.of("minecraft:planks", Set.of("oak_planks", "spruce_planks"));
        Set<String> slot = RawItemFilter.expand(List.of("#minecraft:planks", "bamboo"), tags);
        assertEquals(Set.of("oak_planks", "spruce_planks", "bamboo"), slot);
        assertEquals(Set.of(), RawItemFilter.expand(List.of("#minecraft:missing"), tags));
        Recipe stick = new Recipe(List.of(slot, slot), "stick", 4);
        List<String> out = RawItemFilter.rawBaseUnits(List.of("oak_planks", "spruce_planks", "bamboo", "stick"), List.of(stick));
        assertEquals(List.of("bamboo", "oak_planks", "spruce_planks"), out, "every tag member is an ingredient; stick crafted");
    }

    @Test void selfOnlyRecipeIsRaw() {
        assertEquals(List.of("map"), raw(List.of("map"), r("map", 2, "map")));
        assertEquals(List.of("a"), raw(List.of("a"), r("a", 1, "a", "a")));
    }

    @Test void fallbackFewestRecipesThenLexicographic() {
        // No unpacked member: x <-> y one-for-one; y has two recipes, so x wins.
        assertEquals(List.of("x"), raw(List.of("x", "y"), r("y", 1, "x"), r("y", 1, "x", "x"), r("x", 1, "y")));
        assertEquals(List.of("p"), raw(List.of("p", "q"), r("q", 1, "p"), r("p", 1, "q")));
    }

    @Test void includeOverrideAddsLeatherAndExcludesRabbitHide() {
        List<String> all = List.of("minecraft:leather", "minecraft:rabbit_hide", "minecraft:dirt", "minecraft:oak_planks");
        Set<String> survival = Set.copyOf(all);
        List<RawItemFilter.Recipe> recipes = List.of(
            new RawItemFilter.Recipe(List.of(Set.of("minecraft:rabbit_hide"), Set.of("minecraft:rabbit_hide"),
                Set.of("minecraft:rabbit_hide"), Set.of("minecraft:rabbit_hide")), "minecraft:leather", 1));
        assertFalse(RawItemFilter.rawBaseUnits(all, recipes).contains("minecraft:leather"));
        List<String> out = RawItemFilter.select(all, recipes, survival, Set.of());
        assertTrue(out.contains("minecraft:leather"));
        assertFalse(out.contains("minecraft:rabbit_hide"));
        assertEquals(1, java.util.Collections.frequency(out, "minecraft:leather"));
        // Already raw (no recipe): the override must not duplicate it.
        assertEquals(1, java.util.Collections.frequency(
            RawItemFilter.select(all, List.of(), survival, Set.of()), "minecraft:leather"));
        // Override respects survival-obtainable.
        assertFalse(RawItemFilter.select(all, recipes, Set.of("minecraft:dirt"), Set.of()).contains("minecraft:leather"));
        assertEquals(Set.of("minecraft:leather"), RawItemFilter.INCLUDE_OVERRIDES);
        assertTrue(RawItemFilter.NAMED_EXCLUSIONS.contains("minecraft:rabbit_hide"));
    }

    @Test void selectAppliesExclusions() {
        List<String> all = List.of("minecraft:oak_log", "minecraft:stone", "minecraft:cobblestone", "minecraft:obsidian",
            "minecraft:dirt", "minecraft:bedrock", "minecraft:infested_stone", "minecraft:command_block", "minecraft:oak_planks", "minecraft:firework_star");
        Set<String> survival = Set.of("minecraft:oak_log", "minecraft:stone", "minecraft:cobblestone", "minecraft:obsidian",
            "minecraft:dirt", "minecraft:bedrock", "minecraft:infested_stone", "minecraft:oak_planks", "minecraft:firework_star");
        List<String> out = RawItemFilter.select(all, List.of(r("minecraft:oak_planks", 4, "minecraft:oak_log")),
            survival, Set.of("minecraft:oak_log"));
        assertEquals(List.of("minecraft:dirt"), out);
        assertTrue(RawItemFilter.NAMED_EXCLUSIONS.containsAll(Set.of("minecraft:stone", "minecraft:cobblestone", "minecraft:obsidian")));
        assertEquals("minecraft:logs", RawItemFilter.LOG_TAG);
        assertTrue(RawItemFilter.isKnownNonSurvival("minecraft:infested_deepslate"));
        assertFalse(RawItemFilter.isKnownNonSurvival("minecraft:diamond"));
    }
}
