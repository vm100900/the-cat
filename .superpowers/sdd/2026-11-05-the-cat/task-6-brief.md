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

### Task 6: Hostile dog entity and chewing

**Files:** Create `entity/HostileDogEntity.java`, `goal/ChewBlockGoal.java`; Modify `TheCatMod.java`.

**Interfaces:** Consumes `ChewRules.ticksToBreak`. Produces `HostileDogEntity` with `boolean isCalm()`, `void calm(int ticks)`; registers `TheCatMod.HOSTILE_DOG`.

> **Verify against 26.3 sources first** (same caveat as Task 5): base class `Wolf`, goal registration, leash handling and block-breaking calls.

- [ ] **Step 1:** Subclass `Wolf`. Add a target goal for `SpecialCatEntity` that ignores the vanilla rule that wolves skip cats, and a melee goal that deals damage to the cat.
- [ ] **Step 2: Calm.** On interaction with a bone: consume it, set `calmTicks = 1200`, clear the target. While `calmTicks > 0` the goals and chewing are disabled; decrement each tick.
- [ ] **Step 3: ChewBlockGoal.** While the dog has a target and a block blocks the path, track progress on that block each tick. When progress reaches `ChewRules.ticksToBreak(id)`, break it with `level.destroyBlock(pos, false)`. Reset progress when the target block changes. Skip immune blocks.
- [ ] **Step 4: Leash.** Keep the vanilla leash. While leashed, add a melee goal targeting the leash holder so he hits the player.
- [ ] **Step 5: Run client.** Summon the dog and cat. Confirm: the dog chases the cat, breaks dirt much faster than stone, never breaks obsidian, a bone calms him for about 60 s, a leashed dog hits the player.

---

