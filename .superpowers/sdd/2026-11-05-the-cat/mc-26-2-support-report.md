# Minecraft 26.2 + 26.3 support report

Status: DONE. One jar (`release/thecat-0.1.0-alpha.1.jar`) for both versions. Both versions are green.

## Toolchain
| | 26.3 (default) | 26.2 |
|---|---|---|
| Fabric API | 0.165.2+26.3 | 0.161.0+26.2 (the newest `+26.2` in maven-metadata.xml) |
| Loader | 0.20.1 | 0.20.1 (no change) |
| Loom | 1.20.0-alpha.4 | 1.20.0-alpha.4 (26.2 resolves; no change) |
| Gradle / Java | 9.8.2 / 25 | same |

The 26.2 build command:
`./gradlew build --rerun-tasks -Pminecraft_version=26.2 -Pfabric_api_version=0.161.0+26.2 -PbuildDirName=build-26.2 --project-cache-dir /tmp/thecat-gcache-26.2`
gradle.properties still defaults to 26.3.

## API differences (26.2 vs 26.3)
1. **Configured features.** 26.2 has `Registries.CONFIGURED_FEATURE` holding `ConfiguredFeature<?,?>`, and `TreeFeatures.SPRUCE` is a `ResourceKey<ConfiguredFeature<?,?>>`. 26.3 has no `ConfiguredFeature`: `Registries.FEATURE` holds `Feature` values and `TreeFeatures.SPRUCE` is a `ResourceKey<Feature>`. Both have `place(WorldGenLevel, ChunkGenerator, RandomSource, BlockPos)`.
   - Fix: new class `com.thecat.compat.TreeFeatureCompat`. It picks the registry key once at class load by reflecting on the `CONFIGURED_FEATURE` field, falling back to `FEATURE`. It looks the feature up through raw types and calls `place` reflectively.
   - Caller: `event/StarterKitHandler.growTree`.
2. **PoseStack rotation.** 26.2 has `PoseStack.mulPose(Quaternionfc)` and no `rotate`/`rotateDegrees`. 26.3 has `rotate(Quaternionfc)` and `rotateDegrees(Axis, float)` but no `mulPose(Quaternionfc)`.
   - Fix: new class `com.thecat.client.compat.PoseStackCompat`. It resolves a `MethodHandle` once at class load (`rotate`, else `mulPose`) and passes it `Axis.rotationDegrees(deg)`, which exists in both versions.
   - Caller: `client/SpecialCatRenderer.setupRotations`.
3. **Game data, not API.** The raw wildcard list is 471 items on 26.2 and 477 on 26.3. 26.3 adds poplar_sapling, orange/red/yellow_poplar_leaves, red_shrub and shelf_mushroom. The list is computed from the running game, so gameplay code is unchanged. Only the gametest pin `CatGameTest.RAW_WILDCARD_COUNT` now depends on the running Minecraft version.

No other compile errors or test failures came up. One source tree; no per-version source sets.

## One jar: the evidence
- **Classes are identical.** The jars built on 26.2 and on 26.3 contain byte-identical class files and resources. The only difference is the informational manifest line `Fabric-Minecraft-Version`. So each jar's bytecode is exactly what the compiler produced against the other version, with no NoSuchMethodError risk, client classes included.
- **Cross-version gametests.** I made a throwaway project at /tmp/thecat-xtest. It compiles src/gametest against the target version and puts the prebuilt mod jar on the classpath with `implementation files(jar)`.
  - The jar built on 26.3, run on Minecraft 26.2 with Fabric API 0.161.0: "All 65 required tests passed".
  - The jar built on 26.2, run on Minecraft 26.3 with Fabric API 0.165.2: "All 65 required tests passed".
  - The loader resolved `"minecraft": ">=26.2 <=26.3"` and `"fabric-api": ">=0.161.0"` on both versions, so the predicate is accepted at runtime.
- **The shipped jar.** The final release jar's content is identical to the 26.3 jar that was cross-tested.
- **Range syntax.** I used a space-separated string, which means AND in Fabric Loader. A JSON array means OR, so `[">=26.2", "<=26.3"]` would accept every version. `SupportedVersionsTest` parses the built fabric.mod.json with the loader's own `VersionPredicate.parse`. It checks that 26.2 and 26.3 are accepted and that 26.1.2, 26.4 and 27.0 are rejected.

## Tests
- **26.3:** 3 of 3 `build --rerun-tasks` runs green. 156 unit tests and 65 of 65 gametests each run. 0 flakes. The final default build afterwards was also green (156 and 65).
- **26.2:** 3 of 3 runs green (plus 2 earlier green runs). 156 unit tests and 65 of 65 gametests each run. 0 flakes.
- **Cross-jar gametests:** 1 run each way, both 65 of 65.
- **New unit tests (151 to 156):**
  - `SupportedVersionsTest` (3 tests): the fabric.mod.json range must match gradle.properties `supported_minecraft_versions`, and `minecraft_version` must be in that list.
  - `compat/CompatAdaptersTest` (2 tests): the PoseStack adapter must match an Axis rotation, and the feature registry must resolve.
- **Earlier failure, not a mod problem:** one batch of 26.2 runs failed. My zsh loop passed the flags as a single word, so Gradle saw minecraft version "26.2 -Pfabric_api_version=...". I re-ran it properly and it was green.

## Build changes
- `-PbuildDirName` sets the build directory.
- The gametest run directory now lives under the build directory. Loom's default `build/run/gameTest` was shared between versions: a 26.2 run loaded the world saved by 26.3 and logged "Not a map" chunk errors.
- `processResources` fills `${minecraft_dependency}` and `${fabric_api_dependency}` in fabric.mod.json.

## Files changed
- gradle.properties: added `supported_minecraft_versions`, `minecraft_dependency` and `fabric_api_dependency`; the defaults are unchanged.
- build.gradle: `buildDirName`, the per-build-directory gameTest runDir, the resource expansion, and system properties for the test task.
- src/main/resources/fabric.mod.json: the minecraft and fabric-api dependencies now come from properties.
- New: src/main/java/com/thecat/compat/TreeFeatureCompat.java and src/main/java/com/thecat/client/compat/PoseStackCompat.java.
- Edited: src/main/java/com/thecat/event/StarterKitHandler.java and src/main/java/com/thecat/client/SpecialCatRenderer.java.
- src/gametest/java/com/thecat/CatGameTest.java: the wildcard count is now per version.
- New: src/test/java/com/thecat/SupportedVersionsTest.java and src/test/java/com/thecat/compat/CompatAdaptersTest.java.
- Docs: docs/release/{CHANGELOG.md, curseforge-description.md, release-checklist.md}, copied into release/. The spec got the 26.2 count and a "Supported Minecraft versions" section.
- Not edited: historical plans, briefs and reports that say 26.3.
- release/: the new jar and sources jar (same file names; the old ones were overwritten), plus a regenerated SHA256SUMS.txt. No icon was added to the jar.

## Final release/ SHA-256
```
dc6de06961c899032ef7e68ddccd16250f1559ae32c4f534f2436dafcabbbcc7  CHANGELOG.md
600e4ba5e5b1a5690e85648eec6e096a53f29b10443a5148620f1913cfa76e87  LICENSE
d6023a64c5ad627bb91a9ec78e17ee3c4ca51025cf2746005eeff052df945803  curseforge-description.md
b6edb247ad5b04f5e0f54806ed96cf9027500dbafa0945592c2a1504d3ce0353  icon-128.png
4298dd119312c001f9833ab888a8ea3fe13d23a79f05b5640f2c1a5648c5b144  logo-512.png
894363f31a280649777ce26454e67fda81e3704d9816d3383f99f82dee8c2edd  release-checklist.md
70d4c8ab9da6fdde1f9442c6cfbe83ce2d9a5888446cefd632d712a045db3f2e  thecat-0.1.0-alpha.1-sources.jar
15ec00331e94ef0bd38a4b8d2651868989279e3e431474b0fdcb967323e7aa4e  thecat-0.1.0-alpha.1.jar
```

## src/clientgametest
Left untouched. It compiles during `build` on both versions and does not break it. Nothing in `build` runs it, and it was never run.

## Not verified
- **Client at runtime.** No client was run on either version, so `PoseStackCompat` was never exercised in a real client. It is covered by the unit test on both versions and by the identical bytecode.
- **Production launch.** I did not start a dedicated server with the jar in a `mods` folder through the Fabric server launcher. The cross-version proof used Loom's dev runtime, where the jar sits on the classpath; dependency resolution is the same there.
- **Newer patches.** 26.3.x and 26.2.x patch releases are rejected by `<=26.3`, and 26.2.1 would be accepted but is untested.
- **CurseForge listing.** Not checked whether CurseForge lists 26.2 and 26.3; no network calls were made to CurseForge.
- **Shared dump file.** The gametest writes its wildcard dump to the fixed path build/thecat-gametest/raw-wildcard-items.txt for both versions, so the file holds whichever version ran last.
