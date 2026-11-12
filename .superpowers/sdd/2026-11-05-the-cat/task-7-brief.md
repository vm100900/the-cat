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

### Task 7: Sleep prize and starter kit

**Files:** Create `event/SleepPrizeHandler.java`, `event/StarterKitHandler.java`; Modify `TheCatMod.java` to register both.

**Interfaces:** Consumes `PrizeRoller.roll`, `SpecialCatEntity.getBond()` and `isHostileToday()`, `HungerLogic.canGivePrize`. Loads `prize_pool.json` into `List<PrizeEntry>`.

- [ ] **Step 1: Sleep prize.** Hook the player wake-up event (Fabric `EntitySleepEvents.STOP_SLEEPING` or `ALLOW_...` equivalent in 26.3, verify the name). Find the player's `SpecialCatEntity` within 32 blocks. If found and `HungerLogic.canGivePrize(cat.isHostileToday())`, roll with `PrizeRoller.roll(pool, cat.getBond(), level.getRandom())` and drop the item in front of the bed.
- [ ] **Step 2: Starter kit.** On `ServerPlayConnectionEvents.JOIN`, if the player lacks a persistent `thecat_started` flag: at the spawn point, build a 5x5x5 dirt cube with a 3x3x3 air interior (clear anything in the way), teleport the player inside, spawn the cat (tamed to the player) inside, and place a chest in the interior with a lava bucket, water bucket and fishing rod. Roll `level.getRandom().nextDouble() < 0.5` once; if true, also add 2 gravel and a wooden hoe to the chest. Against one outer wall of the cube, build a 3x3x3 solid dirt block with its center replaced by air, spawn the dog in that center, then set the flag.
- [ ] **Step 3: Run client.** Join a new world: confirm the dirt cube with the cat and chest appears once, the dog is walled in beside it and chews out, roughly half of new worlds have the gravel and hoe in the chest, and rejoining spawns nothing more. Sleep: confirm a prize drops. Feed golden carrots over several days and confirm rarer prizes show up more often. Skip feeding over several days and confirm that roughly half the missed days turn the cat hostile until the next day (no prize while hostile), and the others leave it calm.

---

