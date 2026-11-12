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

### Task 3: Hunger, hostility, hunger bar and damage rules (pure Java)

**Files:** Create `logic/HungerLogic.java`, `logic/DamageRules.java`, `logic/HungerBar.java`; Test `HungerLogicTest.java`, `DamageRulesTest.java`, `HungerBarTest.java`.

**Interfaces:**
- Produces `HungerLogic.HOSTILE_CHANCE = 0.55`, `HungerLogic.isHostile(long today, long lastFedDay, long hostileUntilDay) -> boolean`, `HungerLogic.onDayStart(long today, long lastFedDay, long hostileUntilDay, double roll) -> long` (returns the new `hostileUntilDay`; `roll` is a uniform value in [0,1), hostile when `roll < HOSTILE_CHANCE`), `HungerLogic.canGivePrize(boolean hostile) -> boolean`. Day numbers are `level time / 24000`.
- Produces `enum DamageRules.Kind { DOG, VOID, STARVATION, OTHER }` and `DamageRules.allows(Kind kind, boolean hostile) -> boolean`: VOID is never allowed; DOG and STARVATION are always allowed; OTHER is allowed only when hostile.
- Produces `HungerBar` with constants `MAX = 20`, `DRAIN_TICKS = 2400`, `STARVE_TICKS = 80`, `STARVE_DAMAGE = 5f`; `record HungerBar.State(int hunger, int drainTimer, int starveTimer)` with `static State full()`, `State feed(int amount)` (caps at MAX, resets starveTimer), `Result tick()`, `boolean starving()`; `record Result(State next, float damage)`; and `static int feedAmount(BondLogic.FoodTier tier)` (ORDINARY 4, PREMIUM 8).

- [ ] **Step 1: Write failing tests.**
  ```java
  class HungerLogicTest {
      @Test void fedYesterdayStaysCalm() {
          assertEquals(-1, HungerLogic.onDayStart(5, 4, -1, 0.0));
          assertFalse(HungerLogic.isHostile(5, 4, -1));
      }
      @Test void unfedLowRollBecomesHostileUntilFollowingDay() {
          long until = HungerLogic.onDayStart(5, 3, -1, 0.54);   // missed day 4, roll under 0.55
          assertEquals(6, until);
          assertTrue(HungerLogic.isHostile(5, 3, until));
          assertFalse(HungerLogic.isHostile(6, 3, until));
      }
      @Test void unfedHighRollStaysCalm() {
          assertEquals(-1, HungerLogic.onDayStart(5, 3, -1, 0.55));
          assertFalse(HungerLogic.isHostile(5, 3, -1));
      }
      @Test void unfedHostileRateIsAboutFiftyFivePercent() {
          var rng = new java.util.Random(3);
          int hostile = 0;
          for (int i = 0; i < 20000; i++)
              if (HungerLogic.onDayStart(5, 3, -1, rng.nextDouble()) > 5) hostile++;
          assertEquals(0.55, hostile / 20000.0, 0.02);
      }
      @Test void feedingDoesNotEndHostilityEarly() {
          assertTrue(HungerLogic.isHostile(5, 5, 6));
      }
      @Test void hostileCatGivesNoPrize() { assertFalse(HungerLogic.canGivePrize(true)); }
  }
  class DamageRulesTest {
      @Test void calmOnlyDogAndStarvationCount() {
          assertTrue(DamageRules.allows(DamageRules.Kind.DOG, false));
          assertTrue(DamageRules.allows(DamageRules.Kind.STARVATION, false));
          assertFalse(DamageRules.allows(DamageRules.Kind.OTHER, false));
      }
      @Test void hostileTakesEverythingExceptVoid() {
          assertTrue(DamageRules.allows(DamageRules.Kind.OTHER, true));
          assertTrue(DamageRules.allows(DamageRules.Kind.DOG, true));
          assertFalse(DamageRules.allows(DamageRules.Kind.VOID, true));
          assertFalse(DamageRules.allows(DamageRules.Kind.VOID, false));
      }
  }
  class HungerBarTest {
      @Test void startsFull() { assertEquals(20, HungerBar.State.full().hunger()); }
      @Test void drainsOnePointPerInterval() {
          var s = HungerBar.State.full();
          for (int i = 0; i < HungerBar.DRAIN_TICKS; i++) s = s.tick().next();
          assertEquals(19, s.hunger());
      }
      @Test void starvesWhenEmptyAndHurtsEveryInterval() {
          var s = new HungerBar.State(0, 0, 0);
          float total = 0;
          for (int i = 0; i < HungerBar.STARVE_TICKS * 3; i++) {
              var r = s.tick(); s = r.next(); total += r.damage();
          }
          assertEquals(3 * HungerBar.STARVE_DAMAGE, total);
          assertTrue(s.starving());
      }
      @Test void feedingAtZeroStopsDamageImmediately() {
          var s = new HungerBar.State(0, 0, HungerBar.STARVE_TICKS - 1).feed(4);
          assertFalse(s.starving());
          assertEquals(0f, s.tick().damage());
      }
      @Test void feedCapsAtMax() { assertEquals(20, HungerBar.State.full().feed(8).hunger()); }
      @Test void premiumFeedsMoreThanOrdinary() {
          assertEquals(4, HungerBar.feedAmount(BondLogic.FoodTier.ORDINARY));
          assertEquals(8, HungerBar.feedAmount(BondLogic.FoodTier.PREMIUM));
      }
  }
  ```
- [ ] **Step 2: Run** `./gradlew test`. Expected: FAIL (missing classes).
- [ ] **Step 3: Implement.**
  ```java
  public final class HungerLogic {
      public static final double HOSTILE_CHANCE = 0.55;
      public static long onDayStart(long today, long lastFedDay, long hostileUntilDay, double roll) {
          boolean missed = lastFedDay < today - 1;
          return (missed && roll < HOSTILE_CHANCE) ? today + 1 : hostileUntilDay;
      }
      public static boolean isHostile(long today, long lastFedDay, long hostileUntilDay) {
          return today < hostileUntilDay;
      }
      public static boolean canGivePrize(boolean hostile) { return !hostile; }
  }
  public final class DamageRules {
      public enum Kind { DOG, VOID, STARVATION, OTHER }
      public static boolean allows(Kind kind, boolean hostile) {
          return switch (kind) {
              case VOID -> false;
              case DOG, STARVATION -> true;
              case OTHER -> hostile;
          };
      }
  }
  public final class HungerBar {
      public static final int MAX = 20, DRAIN_TICKS = 2400, STARVE_TICKS = 80;
      public static final float STARVE_DAMAGE = 5f;
      public record Result(State next, float damage) {}
      public record State(int hunger, int drainTimer, int starveTimer) {
          public static State full() { return new State(MAX, 0, 0); }
          public State feed(int amount) { return new State(Math.min(MAX, hunger + amount), drainTimer, 0); }
          public boolean starving() { return hunger == 0; }
          public Result tick() {
              if (hunger > 0) {
                  int t = drainTimer + 1;
                  return new Result(t >= DRAIN_TICKS ? new State(hunger - 1, 0, 0) : new State(hunger, t, 0), 0f);
              }
              int s = starveTimer + 1;
              return s >= STARVE_TICKS ? new Result(new State(0, 0, 0), STARVE_DAMAGE)
                                       : new Result(new State(0, 0, s), 0f);
          }
      }
      public static int feedAmount(BondLogic.FoodTier tier) { return tier == BondLogic.FoodTier.PREMIUM ? 8 : 4; }
  }
  ```
- [ ] **Step 4: Run** `./gradlew test`. Expected: PASS.

---

