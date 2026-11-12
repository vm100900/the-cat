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

### Task 2: Bond and prize logic (pure Java)

**Files:** Create `logic/BondLogic.java`, `logic/PrizeRoller.java`; Test `BondLogicTest.java`, `PrizeRollerTest.java`.

**Interfaces:**
- Produces `BondLogic.gain(FoodTier tier) -> int` with `enum FoodTier { ORDINARY, PREMIUM }`; ORDINARY -> 0, PREMIUM -> 1.
- Produces `record PrizeEntry(String itemId, int baseWeight, int tier)` and `PrizeRoller.roll(List<PrizeEntry> pool, int bond, java.util.random.RandomGenerator rng) -> PrizeEntry`. Effective weight = `baseWeight * (1 + bond * tier)`, so tier 0 (common) entries never gain weight and higher tiers gain more.

- [ ] **Step 1: Write failing tests.**
  ```java
  class BondLogicTest {
      @Test void ordinaryFoodGivesNoBond() { assertEquals(0, BondLogic.gain(FoodTier.ORDINARY)); }
      @Test void premiumFoodGivesBond() { assertEquals(1, BondLogic.gain(FoodTier.PREMIUM)); }
  }
  class PrizeRollerTest {
      static final List<PrizeEntry> POOL = List.of(
          new PrizeEntry("minecraft:string", 100, 0),
          new PrizeEntry("minecraft:diamond", 5, 2));
      @Test void samePoolAlwaysUsed() {
          var rng = new java.util.Random(1);
          for (int i = 0; i < 1000; i++)
              assertTrue(POOL.contains(PrizeRoller.roll(POOL, 50, rng)));
      }
      @Test void highBondRollsRareMoreOften() {
          int low = 0, high = 0;
          var r1 = new java.util.Random(7); var r2 = new java.util.Random(7);
          for (int i = 0; i < 20000; i++) {
              if (PrizeRoller.roll(POOL, 0, r1).tier() == 2) low++;
              if (PrizeRoller.roll(POOL, 50, r2).tier() == 2) high++;
          }
          assertTrue(high > low * 5);
      }
  }
  ```
- [ ] **Step 2: Run** `./gradlew test`. Expected: compile FAIL (classes missing).
- [ ] **Step 3: Implement.**
  ```java
  public final class BondLogic {
      public enum FoodTier { ORDINARY, PREMIUM }
      public static int gain(FoodTier t) { return t == FoodTier.PREMIUM ? 1 : 0; }
  }
  public final class PrizeRoller {
      public record PrizeEntry(String itemId, int baseWeight, int tier) {}
      public static PrizeEntry roll(List<PrizeEntry> pool, int bond, RandomGenerator rng) {
          long total = 0;
          for (var e : pool) total += weight(e, bond);
          long pick = (long) (rng.nextDouble() * total);
          for (var e : pool) { pick -= weight(e, bond); if (pick < 0) return e; }
          return pool.get(pool.size() - 1);
      }
      static long weight(PrizeEntry e, int bond) { return (long) e.baseWeight() * (1 + (long) bond * e.tier()); }
  }
  ```
  Move `PrizeEntry` and `FoodTier` imports in the tests to match.
- [ ] **Step 4: Run** `./gradlew test`. Expected: PASS.

---

