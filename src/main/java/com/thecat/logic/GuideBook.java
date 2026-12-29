package com.thecat.logic;

import java.util.List;

/**
 * Text of the in-game guide book put in the starter chest. Pure Java: numbers come from the logic and
 * entity constants so the text follows the code. {@code StarterKitHandler.guideBook()} turns it into the
 * written book ItemStack.
 */
public final class GuideBook {
    public static final String TITLE = "The Cat: Survival Guide";
    public static final String AUTHOR = "The Cat";

    /** Vanilla 26.3 limits (WrittenBookContent.TITLE_MAX_LENGTH, WritableBookContent.MAX_PAGES); checked in a gametest. */
    public static final int TITLE_MAX_LENGTH = 32;
    public static final int MAX_PAGES = 100;
    /** Own limit that keeps every page on one screen; far below the codec limit. */
    public static final int MAX_PAGE_CHARS = 220;
    /** A real client shows about 14 lines of about 19 characters per page; {@link #estimatedLines} must stay within this. */
    public static final int MAX_PAGE_LINES = 13;
    public static final int LINE_CHARS = 19;
    /** SleepPrizeHandler.CAT_RANGE (kept equal by a gametest). */
    public static final int PRIZE_RANGE = 32;

    /** Copies of entity constants (the entity classes import Minecraft); kept equal by a gametest. */
    public static final int CAT_MAX_HEALTH = 500;
    public static final int SLEEP_TICKS = 1200;
    public static final int TICKS_PER_SECOND = 20;
    /** SpecialCatEntity.BLOODLINE_KITTENS (kept equal by a gametest). */
    public static final int BLOODLINE_KITTENS = 2;

    /** Item ids from data/thecat/food_tiers.json (a unit test keeps them equal) and their display names. */
    public static final List<String> ORDINARY_IDS = List.of("minecraft:cod", "minecraft:salmon",
        "minecraft:cooked_cod", "minecraft:cooked_salmon", "minecraft:tropical_fish");
    public static final List<String> PREMIUM_IDS = List.of("minecraft:golden_carrot", "minecraft:golden_apple",
        "minecraft:enchanted_golden_apple");

    private GuideBook() {}

    /** Lines a page needs when words wrap greedily at {@code width} characters (blank lines count). */
    public static int estimatedLines(String page, int width) {
        int n = 0;
        for (String para : page.split("\n", -1)) {
            n++;
            int cur = 0;
            for (String word : para.split(" ")) {
                if (word.isEmpty()) continue;
                if (cur == 0) cur = word.length();
                else if (cur + 1 + word.length() <= width) cur += 1 + word.length();
                else { n++; cur = word.length(); }
            }
        }
        return n;
    }

    static int seconds(int ticks) { return ticks / TICKS_PER_SECOND; }

    /** Dog pen dirt chew time in whole minutes (ChewRules.PEN_DIRT_TICKS = 6000 -> 5). */
    static int penMinutes() { return seconds(ChewRules.PEN_DIRT_TICKS) / 60; }

    /** Wool in the sleep prize pool entry (data/thecat/prize_pool.json; DataFilesTest keeps them equal). */
    static final int WOOL_COUNT = 3;

    public static List<String> pages() {
        int hostilePct = (int) Math.round(HungerLogic.HOSTILE_CHANCE * 100);
        int drainSec = seconds(HungerBar.DRAIN_TICKS);
        int starveSec = seconds(HungerBar.STARVE_TICKS);
        int starveHp = (int) HungerBar.STARVE_DAMAGE;
        int softSec = seconds(ChewRules.SOFT_TICKS);
        int otherSec = seconds(ChewRules.DEFAULT_TICKS);
        int sleepSec = seconds(SLEEP_TICKS);
        int island = StarterLayout.ISLAND;
        int depth = StarterLayout.ISLAND_DEPTH;
        int penMin = penMinutes();
        int wildPct = (int) Math.round(WildcardPrize.WILDCARD_CHANCE * 100);
        return List.of(
            "Welcome!\n\nYou start on a grass island, " + island + "x" + island + " with " + depth
                + " blocks of dirt under it, with a spruce tree, your cat and this chest.\n\n"
                + "A dog is sealed in a special dirt block (his pen) beside you.",
            "His pen takes him " + penMin + " min to chew out of, and it never drops.\n\n"
                + "Wall him in once he is out: chop the spruce tree on the island for wood (fences, tools), "
                + "or use the gravel. He cannot be hurt, but blocks slow him down.",
            "THE CAT\n\nYour cat has " + CAT_MAX_HEALTH + " HP. While calm, only the dog and starvation hurt it.\n\n"
                + "While hostile, everything hurts it except the void.",
            "If the cat falls into the void or gets stuck, it climbs back out of the ground at the island spawn. "
                + "It does not follow you, so keep an eye on it.\n\nIt heals when fed and no awake dog is near.",
            "BLOODLINE\n\nWhen the cat dies, its " + BLOODLINE_KITTENS + " bloodline kittens carry on. "
                + "The dog hunts them too. They give no prizes and do not breed.\n\n"
                + "If they all die, you die and the island starts over.",
            "The kittens stay near you and walk after you, but never teleport to you.\n\n"
                + "Tell one to sit and it stays where it is.",
            "SLEEP PRIZES\n\nAfter a full sleep your cat, if it is within " + PRIZE_RANGE
                + " blocks, leaves a prize by the bed. Higher bond unlocks rarer prizes."
                + "\n\nNo prize while it is hostile.",
            "There is a small " + wildPct
                + "% chance of a raw item from anywhere in the game (ores, mob drops, plants), but not crafted items."
                + "\n\nSleeping often leaves " + WOOL_COUNT + " wool from the cat: enough for a bed with planks.",
            "FEEDING\n\nFish: cod, salmon, tropical fish (+" + HungerBar.feedAmount(BondLogic.FoodTier.RAW_FISH)
                + " hunger; cooked +" + HungerBar.feedAmount(BondLogic.FoodTier.COOKED_FISH)
                + ").\n\nBetter: golden carrot, golden apple, enchanted golden apple (+"
                + HungerBar.feedAmount(BondLogic.FoodTier.GOLDEN_CARROT) + "). +"
                + BondLogic.gain(BondLogic.FoodTier.RAW_FISH) + "/+"
                + BondLogic.gain(BondLogic.FoodTier.COOKED_FISH) + "/+"
                + BondLogic.gain(BondLogic.FoodTier.GOLDEN_CARROT) + "/+"
                + BondLogic.gain(BondLogic.FoodTier.GOLDEN_APPLE) + "/+"
                + BondLogic.gain(BondLogic.FoodTier.ENCHANTED_APPLE) + " bond/day.",
            "HUNGER\n\nThe bar holds " + HungerBar.MAX + " and loses 1 every " + drainSec + " s.\n\n"
                + "At 0 the cat takes " + starveHp + " damage every " + starveSec + " s. Feeding stops it at once.",
            "Feed the cat once every day. If a whole day passes unfed, there is a " + hostilePct
                + "% chance it turns hostile for the next day.\n\nA hostile cat attacks you and feeding does not calm it.",
            "THE DOG\n\nHe always hunts your cat and cannot die. Dirt, gravel, sand and wool take him "
                + softSec + " s to chew, other blocks " + otherSec + " s.\n\nHe remembers how far he got on each block.",
            "He stops at unbreakable blocks, obsidian, crying obsidian, bedrock and reinforced deepslate.",
            "A bone puts him to sleep for " + sleepSec + " s, then he wakes and hunts the cat again. A lead holds him, but he hits you while leashed. "
                + "Fences slow him down until he chews through.",
            "NEIGHBOURS\n\nEach player has their own island. Islands sit " + IslandSlots.ISLAND_SPACING
                + " blocks apart, so the next one is a " + IslandSlots.ISLAND_GAP + " block bridge away.\n\n"
                + "A dog only hunts the cats of his own player.",
            "TIPS\n\nKeep the cat fed.\nKeep the dog boxed in.\nThe spruce tree is your wood. The chest holds water, lava, a fishing rod and gravel.\n\nGood luck!");
    }
}
