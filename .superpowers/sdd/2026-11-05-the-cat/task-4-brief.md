# The Cat Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Fabric mod with a damage-filtered special cat that gives bond-weighted sleep prizes, and a hostile block-chewing dog the player must confine, calm or leash.

**Architecture:** Game rules live in pure Java classes with no Minecraft imports (`BondLogic`, `PrizeRoller`, `HungerLogic`, `DamageRules`, `ChewRules`), unit-tested with JUnit. Thin Minecraft-facing classes (entities, AI goals, event hooks) call them. Loot entries and food tiers are data-driven JSON.

**Tech Stack:** Java, Fabric Loader 0.20.1, Fabric API 0.165.2+26.3, Fabric Loom 1.20.0-alpha.4, Gradle 9.0.0 (installed at /opt/homebrew/bin/gradle), JUnit 5.

## Global Constraints

- Minecraft 26.3 (latest stable Fabric-supported release as of 2026-11-05). This version is unobfuscated: use official Mojang names, no Yarn mappings.
- Mod id: `thecat`. Package: `com.thecat`.
- No git repository: skip every commit step.
- Cat: about 500 max HP. While calm, only dog damage and starvation count. While hostile, all damage counts except void. Void/out-of-world, trapped, unloaded-chunk and other-dimension cases teleport it to the player with a ~5 s cooldown, keeping health and bond.
- Hunger bar: 0 to 20, starts full, drains 1 per 2400 ticks. Ordinary food +4, premium +8, cap 20. At 0: 5 HP starvation damage every 80 ticks until fed; feeding stops it immediately; no regeneration at 0.
- If the dog or starvation kills the cat (or anything, while hostile): special cat gone permanently, two vanilla cats spawn at the death spot.
- Sleep prize: one loot pool, one random roll, weights set by bond. Ordinary food leaves bond at baseline, premium food (golden carrot and similar) raises it.
- Hunger: one feeding per Minecraft day. A day with no feeding gives a 55% chance (`HungerLogic.HOSTILE_CHANCE = 0.55`, rolled once at day start) that the cat turns hostile to the player until the following day start. Feeding does not calm it early. Hostile cat gives no prize.
- Dog: always targets the cat, chews blocks (soft blocks much faster, very hard blocks very slow or immune), calmed by bone for a timed period, leash works but he hits the player.
- Starter spawn once per player: hollow 5x5x5 dirt cube (3x3x3 interior) holding the player, the cat and a chest (always lava bucket, water bucket, fishing rod; 50% chance, one roll, of also 2 gravel and a wooden hoe). The dog starts in a separate 3x3x3 solid dirt block with a one-block hollow against the cube's outer wall (temporary protection, he chews out).
- Bond decay: none (spec default).

### Task 4: Chew rules and data files

**Files:** Create `logic/ChewRules.java`, `data/thecat/prize_pool.json`, `data/thecat/food_tiers.json`; Test `ChewRulesTest.java`.

**Interfaces:** Produces `ChewRules.ticksToBreak(String blockId) -> int` (soft ~40, default ~400, very hard `Integer.MAX_VALUE` meaning immune). Soft ids: `minecraft:dirt`, `minecraft:gravel`, `minecraft:sand`, and any id ending in `_wool`. Very hard: `minecraft:obsidian`, `minecraft:bedrock`, `minecraft:crying_obsidian`, `minecraft:reinforced_deepslate`.

- [ ] **Step 1: Failing test.**
  ```java
  class ChewRulesTest {
      @Test void softBreaksFasterThanDefault() {
          assertTrue(ChewRules.ticksToBreak("minecraft:dirt") < ChewRules.ticksToBreak("minecraft:stone"));
          assertTrue(ChewRules.ticksToBreak("minecraft:red_wool") < ChewRules.ticksToBreak("minecraft:stone"));
      }
      @Test void obsidianIsImmune() {
          assertEquals(Integer.MAX_VALUE, ChewRules.ticksToBreak("minecraft:obsidian"));
      }
  }
  ```
- [ ] **Step 2: Run, expect FAIL. Step 3: Implement.**
  ```java
  public final class ChewRules {
      private static final Set<String> SOFT = Set.of("minecraft:dirt","minecraft:gravel","minecraft:sand");
      private static final Set<String> IMMUNE = Set.of("minecraft:obsidian","minecraft:bedrock",
          "minecraft:crying_obsidian","minecraft:reinforced_deepslate");
      public static int ticksToBreak(String id) {
          if (IMMUNE.contains(id)) return Integer.MAX_VALUE;
          if (SOFT.contains(id) || id.endsWith("_wool")) return 40;
          return 400;
      }
  }
  ```
- [ ] **Step 4: Create `prize_pool.json`** (tiers: 0 common, 1 good, 2 rare, 3 jackpot):
  ```json
  [
    {"item":"minecraft:string","weight":100,"tier":0},
    {"item":"minecraft:feather","weight":80,"tier":0},
    {"item":"minecraft:gold_ingot","weight":30,"tier":1},
    {"item":"minecraft:emerald","weight":25,"tier":1},
    {"item":"minecraft:diamond","weight":10,"tier":2},
    {"item":"minecraft:enchanted_book","weight":8,"tier":2},
    {"item":"minecraft:netherite_scrap","weight":4,"tier":3},
    {"item":"minecraft:totem_of_undying","weight":2,"tier":3}
  ]
  ```
  and **`food_tiers.json`**:
  ```json
  {"premium":["minecraft:golden_carrot","minecraft:golden_apple","minecraft:enchanted_golden_apple"],
   "ordinary":["minecraft:cod","minecraft:salmon","minecraft:cooked_cod","minecraft:cooked_salmon"]}
  ```
- [ ] **Step 5: Run** `./gradlew test`. Expected: PASS.

---

