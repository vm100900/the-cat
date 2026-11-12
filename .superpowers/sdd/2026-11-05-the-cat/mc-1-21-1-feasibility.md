# The Cat: feasibility of a Minecraft 1.21.1 port (read-only study)

Date: 2026-11-09. We read the user's "1.12.1" as **1.21.1**, because Fabric does not exist for 1.12.x. We changed no mod source files. All experiments ran in `/tmp/thecat-1211-study`.

## Verdict
**Go, with reductions.** About 23 of the 46 main source files are pure Java and can be shared unchanged (all of `com.thecat.logic.*`). 20 files need non-mechanical rework. 3 need only renames.

## 1. Toolchain (proven: `./gradlew build` passes)
| Item | Version | Evidence |
|---|---|---|
| Gradle | 9.3.1 (taken from the existing `~/.gradle/wrapper/dists`) | the build passed |
| Loom | `fabric-loom` **1.11.8**. This is the old plugin id, not `net.fabricmc.fabric-loom`. | the build passed. Maven metadata shows 1.11.8 as the newest 1.11 release |
| Mappings | `loom.officialMojangMappings()` | the mapped jar was produced |
| Minecraft | 1.21.1 (obfuscated, remapped by Loom) | |
| Fabric Loader | 0.16.14 was used. meta.fabricmc.net lists 0.20.1 as the newest loader for 1.21.1. | |
| Fabric API | **0.116.17+1.21.1** (newest in maven-metadata) | |
| Java | bytecode `release = 21`. The build ran on JDK 25. | |

Note: the earlier guess of "0.102.0" for Fabric API is outdated. Use 0.116.17.

**JDK 21: not installed.** `java_home -V` shows 26, 23, 17 and 11. Homebrew has openjdk@11 and openjdk@22 through 26. Compiling with `--release 21` on JDK 25 works. For the run and gametest tasks, Loom will use whichever JDK runs Gradle (25), and 1.21.1 normally starts on newer JDKs. To match a real 1.21.1 player setup, install a JDK 21 (for example `brew install openjdk@21`). The ported mod's `fabric.mod.json` should declare `"java": ">=21"`.

Commands:
```
cd /tmp/thecat-1211-study
export JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home
./gradlew build --no-daemon      # passes, with ApiProbe/ClientProbe/GtProbe compiled
```
The `build.gradle` uses: `minecraft "com.mojang:minecraft:1.21.1"`, `mappings loom.officialMojangMappings()`, `modImplementation` for the loader and Fabric API, and `options.release = 21`.

## 2. API gap inventory (checked against the mapped 1.21.1 jar)
Evidence came from two sources. First, we checked whether classes exist in the jar with `unzip -l`. Second, the probe files `src/main/java/probe/{ApiProbe,ClientProbe,GtProbe}.java` compile against 1.21.1. The 1.21.1 shapes listed below were all confirmed by compiling.

| Area | Mod today (26.x) | 1.21.1 | Grade |
|---|---|---|---|
| Identifiers | `Identifier` | `ResourceLocation.fromNamespaceAndPath` (`Identifier` is absent) | renamed |
| Entity types | `EntityTypes`, `EntityType.Builder.of(..).build(ResourceKey)` | `EntityTypes` is absent. `build(String)` compiles. | renamed |
| Attributes | `FabricDefaultAttributeRegistry` | same | same |
| Cat/Wolf subclasses | `animal.feline.Cat`, `animal.wolf.Wolf` | `animal.Cat`, `animal.Wolf` | moved |
| Goals | `registerGoals`, `MeleeAttackGoal`, `FollowOwnerGoal`, `NearestAttackableTargetGoal`, `TargetingConditions` | All present. `FollowOwnerGoal(mob, speed, start, stop)` and `TargetingConditions.forCombat().range()` compile. The targeting-condition predicate signatures differ (they have no ServerLevel parameter). | different (minor) |
| Damage | `hurtServer(ServerLevel, DamageSource, float)` | `hurt(DamageSource, float)` with `isInvulnerableTo` | different |
| Owner refs | `EntityReference` | absent. Use the owner UUID plus a level lookup. | absent |
| Save/load | `ValueInput`/`ValueOutput`, `TagValueInput/Output`, `ProblemReporter` | absent. Use `add/readAdditionalSaveData(CompoundTag)`. | different (3 entities, 2 handlers) |
| SynchedEntityData | `defineSynchedData(Builder)` | same 1.20.5+ builder form | same |
| Attachments | `AttachmentRegistry`/`AttachmentType` | present in Fabric API 0.116 (`builder().persistent(Codec).initializer().buildAndRegister`). Sync to clients is not available. | same (server-only use) |
| SavedData | 26.x codec-based `SavedDataType` | `SavedData.Factory(supplier, (tag, provider) -> ..., null)` plus `save(CompoundTag, HolderLookup.Provider)` and `computeIfAbsent(factory, name)` | different (IslandRegistry) |
| Events | `EntitySleepEvents`, `ServerPlayConnectionEvents`, `ServerLifecycleEvents`, `ServerPlayerEvents` | all present in 0.116 | same |
| Spawning | `EntitySpawnReason` | `MobSpawnType` (absent: `EntitySpawnReason`). `EntityType.create(Level)` | renamed |
| Teleport | `TeleportTransition` | absent. Use `teleportTo(ServerLevel, x, y, z, yaw, pitch)`. `DimensionTransition` exists. | renamed |
| Particles server side | `sendParticles(...)` | same (`ParticleOptions, x, y, z, count, dx, dy, dz, speed`) | same |
| Particle registration | `FabricParticleTypes.simple()` | same. Asset path `assets/thecat/particles/sleep_z.json` is the same. | same |
| Blocks | `BlockBehaviour.Properties` with `setId(ResourceKey)` | no `setId`. Register directly. | renamed |
| Data paths | `loot_table/`, `tags/block/` | 1.21 already uses singular paths: `loot_table`, `tags/block`, `damage_type` | same |
| Written book | `DataComponents.WRITTEN_BOOK_CONTENT`, `WrittenBookContent`, `Filterable` | present (1.20.5+) | same |
| Recipes (RawItemSource) | `RecipeDisplay`, `SlotDisplay`, `PlacementInfo`, `ContextMap` | all absent. Use `getRecipeManager().getRecipes()` / `getAllRecipesFor`, `Recipe.getIngredients()` and `getResultItem(registryAccess)`. The pure `RawItemFilter` stays the same. | different (rewrite the one adapter) |
| Creative tabs | `CreativeModeTabs` | present | same/minor |
| Enchantments | data-driven `Holder<Enchantment>`, `EnchantmentHelper` | 1.21 is already holder-based. `getItemEnchantmentLevel(Holder, stack)` compiles. | same |
| Heightmap/chunks/setBlock | `getHeight(Heightmap.Types..)`, flags | same | same |
| Day time | `getOverworldClockTime`-style clock | `getDayTime()` | renamed |
| World preset / flat | `worldgen/world_preset/skyblock.json`, tag `normal` | Same folder structure. The JSON schema must be checked against the 1.21.1 data, which has no 26.x-only fields. Validate by loading on a server. | different (data) |
| TreeFeatures compat | `TreeFeatureCompat` | `TreeFeatures` exists. Rewrite the shim for the 1.21.1 placement API. | different |
| Renderers | `AgeableMobRenderer`, `CatRenderState`/`WolfRenderState`, `extractRenderState`, `SubmitNodeCollector` | All absent. Use `CatRenderer`/`WolfRenderer` with `render(entity, yaw, pt, PoseStack, MultiBufferSource, light)` and `setupRotations(...)`. Models are `CatModel<Cat>`/`WolfModel<Wolf>` with `setupAnim(entity, ...)` and `prepareMobModel`. | absent: redesign |
| Models/layers | `AdultCatModel`, `BabyCatModel`, `AdultWolfModel`, `RenderLayer` (state-based) | single `CatModel`/`WolfModel`. `RenderLayer<Cat, CatModel<Cat>>` | different |
| Particle client | `SingleQuadParticle` | `TextureSheetParticle`, `ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT`, and a `ParticleProvider` lambda | different |
| Mixin accessor | `AgeableMobRendererAccessor` | target is absent. Drop it. | absent |
| Sounds | `SoundEvents`/`SoundSource` | same | same |
| Gametests | `net.fabricmc.fabric.api.gametest.v1.GameTest` (new framework, `fabricApi.configureTests`) | old framework: `FabricGameTest` + vanilla `@GameTest(template=EMPTY_STRUCTURE)` and the `fabric-gametest` entrypoint. `GameTestHelper` helper calls are mostly the same. There is no Loom `configureTests` (use a manual `gametest` run). Client gametests are not available in this Fabric API. | different (all 37 test-side files need the annotation and setup changes. JUnit tests of the logic run as they are.) |

## 3. Plan
- **Structure:** create a separate sibling project `the_cat-1.21.1/` with its own Gradle build (Loom 1.11 and Loom 1.20 cannot share one build). Share `src/main/java/com/thecat/logic/**` (**23 files, no Minecraft imports**) and the logic unit tests through a Gradle `srcDir` pointing at the original tree. Architectury is not worth it for one extra version.
- **Rewrite (20 files, about 2,500 to 3,000 lines touched):** `entity/SpecialCatEntity`, `HostileDogEntity`, `BloodlineCatEntity`, `goal/ChewBlockGoal`, `event/IslandRegistry`, `RawItemSource`, `SleepPrizeHandler`, `BloodlineHandler`, `StarterKitHandler`, `compat/TreeFeatureCompat`, and all 10 client files: the two renderers, two models, two render states (delete them and fold their contents into the renderers), the collar layer, `SleepZParticle`, `PoseStackCompat`, and the mixin accessor (drop it).
- **Mechanical (3):** `TheCatMod`, `ModBlocks`, `TheCatClient`. The resources are mostly reusable. The world preset needs a check.
- **Risks, highest first:**
  1. The renderer and animation rewrite: the dog's curled sleep pose and the cat's emerge animation now have to read entity fields directly inside `setupAnim` and `setupRotations`.
  2. The `RawItemSource` recipe walk using the Ingredient API.
  3. SavedData and NBT persistence, including compatibility of old saves (not needed, since it is a new world line).
  4. Goal targeting predicates.
  5. Porting the gametests to the old framework.
- **Can be dropped or simplified:** client gametests, the mixin accessor, baby-model variants, the custom Z particle (vanilla particles could replace it).
- **Client-only checks:** poses and animations, the collar layer, the particle look, the world preset UI entry.

## 4. Recommendation and waves
Go, with reductions. Every gameplay API has a 1.21.1 equivalent, which the probes prove by compiling. The only "absent" items are the render-state pipeline and `EntityReference`, and both have well-known older patterns. The main cost is the client rewrite.

1. **Wave 1:** set up the project and share logic sources. Done when `build` and the logic JUnit tests pass.
2. **Wave 2:** registration: blocks, entity types, attributes, particles, data and resources. Done when a headless server boots and the registries load.
3. **Wave 3:** entities: save/load, damage, synched data, goals. Done when the old-framework gametests for spawning, immortality and the chew goal pass.
4. **Wave 4:** handlers: IslandRegistry SavedData, attachments, sleep prize, bloodline, starter kit, RawItemSource. Done when the gametests for those pass.
5. **Wave 5:** world preset and tree compat. Done when a server creates the skyblock world.
6. **Wave 6:** client renderers, models, layer, particle. Done with a manual client check.
7. **Wave 7:** port the remaining gametests and do release packaging (`fabric.mod.json`: minecraft `~1.21.1`, java `>=21`, fabric-api `>=0.116.17`).
