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

### Task 1: Project scaffold that builds and loads

**Files:** Create `settings.gradle`, `gradle.properties`, `build.gradle`, `src/main/resources/fabric.mod.json`, `src/main/java/com/thecat/TheCatMod.java`.

**Interfaces:** Produces `com.thecat.TheCatMod implements ModInitializer` with `public static final String MOD_ID = "thecat"`.

- [ ] **Step 1: Verify the toolchain versions exist.** Run:
  `curl -s https://meta.fabricmc.net/v2/versions/game | head -c 300` and confirm `26.3` is stable. Fetch `https://fabricmc.net/develop` or the Fabric example mod template for 26.3 and copy its exact `build.gradle` plugin id and dependency syntax (the unobfuscated setup differs from older Yarn-based templates). Loom 1.20.0-alpha.4 is the newest published; if the template pins another version, use the template's.
- [ ] **Step 2: Create `gradle.properties`:**
  ```
  org.gradle.jvmargs=-Xmx2G
  minecraft_version=26.3
  loader_version=0.20.1
  fabric_api_version=0.165.2+26.3
  mod_version=0.1.0
  ```
- [ ] **Step 3: Create `settings.gradle`, `build.gradle`** from the template in Step 1, adding JUnit 5:
  ```groovy
  dependencies {
      testImplementation platform('org.junit:junit-bom:5.11.0')
      testImplementation 'org.junit.jupiter:junit-jupiter'
      testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
  }
  test { useJUnitPlatform() }
  ```
- [ ] **Step 4: Create `fabric.mod.json`** with id `thecat`, version `${version}`, entrypoint `main: com.thecat.TheCatMod`, depends `fabricloader >=0.20.1`, `minecraft ~26.3`, `fabric-api *`, `java >=25` (confirm the Java floor in the template).
- [ ] **Step 5: Create `TheCatMod.java`:**
  ```java
  package com.thecat;
  import net.fabricmc.api.ModInitializer;
  public class TheCatMod implements ModInitializer {
      public static final String MOD_ID = "thecat";
      @Override public void onInitialize() {}
  }
  ```
- [ ] **Step 6: Build.** Run `gradle build` (generate the wrapper first with `gradle wrapper`). Expected: BUILD SUCCESSFUL. Then `./gradlew runClient`, confirm the game starts with the mod listed, and close it.

---

