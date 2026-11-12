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

### Task 5: Special cat entity

**Files:** Create `entity/SpecialCatEntity.java`; Modify `TheCatMod.java` (register entity type and attributes).

**Interfaces:** Consumes `DamageRules.allows`, `BondLogic.gain`, `HungerLogic.*`. Produces `SpecialCatEntity` with `int getBond()`, `boolean isHostileToday()`, `void feed(ItemStack)`, persisted fields `bond`, `lastFedDay`, `hostileUntilDay` (NBT/ValueIO), and `TheCatMod.SPECIAL_CAT` entity type.

> **Verify against 26.3 sources first.** Entity, damage, goal and save-data APIs changed across recent releases. Before writing, open the 26.3 decompiled `Cat`, `Wolf`, `LivingEntity#hurt` (or its current name) and the save/load methods, and use their real signatures. The behavior below is the requirement; the method names are the expected shape.

- [ ] **Step 1:** Subclass vanilla `Cat` so it keeps cat models, taming and sleep behavior. Register with `FabricEntityTypeBuilder` or the 26.3 equivalent, plus default attributes `MAX_HEALTH = 500`.
- [ ] **Step 2: Damage filter.** In the damage hook, classify the source into `DamageRules.Kind` (dog entity -> DOG, `FELL_OUT_OF_WORLD` -> VOID, the mod's own starvation source -> STARVATION, else OTHER) and ignore the hit when `!DamageRules.allows(kind, isHostileToday())`. Player attacks, mobs, lava and `/kill` are all OTHER, so they only hurt the cat while it is hostile.
- [ ] **Step 3: Teleport-back.** In `tick()`, if `getY() < level.getMinY() - 8`, or the cat is inside solid blocks, or its owner is in another dimension, or the owner is more than 64 blocks away, and the 100-tick cooldown is zero, teleport it next to the owner and reset the fall distance and cooldown.
- [ ] **Step 4: Regeneration.** If no dog within 16 blocks or the dog is calmed, and the hunger bar is above 0, heal 1 HP every 20 ticks.
- [ ] **Step 5: Feeding.** In the interaction hook, if the held item is in `food_tiers.json`, add `BondLogic.gain(tier)` to bond, refill hunger with `hungerState = hungerState.feed(HungerBar.feedAmount(tier))`, set `lastFedDay = level.getDayTime() / 24000`, and consume one item.
- [ ] **Step 5b: Hunger bar.** Persist `hungerState` (hunger, drainTimer, starveTimer). Each tick call `hungerState.tick()`, store `next`, and when `damage > 0` hurt the cat with a custom starvation damage source so the filter classifies it as STARVATION.
- [ ] **Step 6: Hunger.** Each tick, when the day number changes, set `hostileUntilDay = HungerLogic.onDayStart(day, lastFedDay, hostileUntilDay, level.getRandom().nextDouble())`. When `HungerLogic.isHostile(...)` is true, add a target goal for the owner player and a melee attack goal; remove them when it becomes false.
- [ ] **Step 7: Death.** On any death (dog, starvation, or anything while hostile), spawn two vanilla `Cat` entities at the position, and do not drop the special cat.
- [ ] **Step 8: Build and run** `./gradlew build runClient`. In a creative world with `/summon thecat:special_cat`, confirm: lava, void and `/kill` do not hurt it, and it teleports back from `/tp ~ -200 ~`.

---

