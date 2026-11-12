# Hostile dog sleeping animation: report

Status: DONE_WITH_CONCERNS. It builds and every test passes. Nothing was looked at in a running client, because this machine has no display.

## Real 26.3 API used
I checked every name with `javap` against `~/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft/minecraft-merged-deobf/26.3/minecraft-merged-deobf-26.3.jar`. No names were guessed.
- Synced data:
  - `SynchedEntityData.defineId(Class<? extends SyncedDataHolder>, EntityDataSerializer<T>)`
  - `EntityDataSerializers.BOOLEAN`
  - `defineSynchedData(SynchedEntityData.Builder)` with `builder.define(accessor, value)`
  - `entityData.get/set`
- Render state: `WolfRenderState extends LivingEntityRenderState`. It has the public fields `isSitting` and `ageInTicks`, which the base state provides. My `HostileDogRenderState extends WolfRenderState` adds `sleepProgress`.
- Renderer: `WolfRenderer extends AgeableMobRenderer<Wolf, WolfRenderState, WolfModel>`. I overrode `createRenderState()` and `extractRenderState(Wolf, WolfRenderState, float partialTick)`.
  - The `WolfRenderer` constructor hardcodes `new AdultWolfModel(ctx.bakeLayer(ModelLayers.WOLF))` into the private final field `AgeableMobRenderer.adultModel`. On every submit, `AgeableMobRenderer.submit` copies adultModel or babyModel into `LivingEntityRenderer.model`, which is protected.
  - To use my own model I added a client-only mixin accessor: `AgeableMobRendererAccessor`, using `@Mutable @Accessor("adultModel")`. It is registered in `thecat.client.mixins.json` under the `"client"` section only.
- Model: `WolfModel.setupAnim(WolfRenderState)`. The base `Model.setupAnim` calls `resetPose()` first. The parts `head`, `body`, `rightHindLeg`, `leftHindLeg`, `rightFrontLeg`, `leftFrontLeg` and `tail` are protected fields. The mane is found with `root.getChild("upper_body")`.
  - `HostileDogModel extends AdultWolfModel` calls `super.setupAnim` and then blends each part toward its lying-pose target.
  - The renderer sets `isSitting = false` whenever the progress is above 0, so the blend always starts from the standing pose.
- Registration: Fabric `EntityRendererRegistry.register(TheCatMod.HOSTILE_DOG, HostileDogRenderer::new)` in `TheCatClient`. This is the same deprecated registry the previous implementer used, and it works.

## Pose numbers (`com.thecat.logic.DogSleepPose`)
Units:
- Offsets are in model pixels and are added to the standing pivot. +y points down, and the ground is at y 24.
- Rotations are in radians. They are absolute targets that the part's current angle is lerped toward.

| Part | Change | Why |
|---|---|---|
| Body and mane | dy +6, xRot PI/2 | The body box bottom moves from 17 to 23, one pixel above the ground, and stays horizontal. |
| Head | dy +5.5, dz -1, xRot 0.2, yRot 0.3, zRot 0.2 | The head bottom moves from 16.5 to 22, which rests it on the paws. The chin tips down and the head turns and tilts slightly. |
| Front legs | dy +7, xRot -PI/2, yRot ±0.1 | The legs stretch forward flat. The 2 px leg spans y 22 to 24 and reaches to z -12, under the head and muzzle. |
| Hind legs | dx ∓0.5, dy +7, dz -2, xRot -PI/2, yRot ±0.45 | The legs fold forward under the belly and splay outward. |
| Tail | dy +6, xRot 1.25, yRot 0.35 | The tail is lowered and laid back along the ground, swept to one side. |

Animation timing:
- Breathing is `0.35 * sin(2π * ageInTicks / 80)` px, a 4 s period. It is applied to the body and mane, and at 0.5x to the head.
- The transition is a 10-tick counter on the client entity. `HostileDogEntity.tick()` updates it on the client from the synced flag. It is interpolated with the render partial tick and eased with smoothstep, and this works both into and out of the pose.

Ears: the vanilla ears are cubes inside `real_head`, not separate parts, so they cannot be relaxed on their own. They follow the head. This part of the request was not done.

## Server changes
- `DATA_ASLEEP` is synced. It is updated in `sleep(int)`, when the countdown in `tick()` reaches 0, and in `readAdditionalSaveData`.
- `isAsleepSynced()` and `getSleepPoseProgress(float)` were added.
- The cloud particle now rises at head height (y + 0.75), 0.55 blocks in front of the body along `yBodyRot`. It is still sent with `sendParticles` every 20 ticks.
- Sleep logic, sitting pose, goals, immortality and rescue are unchanged.

## Files changed
New:
- src/main/java/com/thecat/logic/DogSleepPose.java
- src/test/java/com/thecat/logic/DogSleepPoseTest.java (7 tests)
- src/main/java/com/thecat/client/HostileDogRenderer.java
- src/main/java/com/thecat/client/HostileDogModel.java
- src/main/java/com/thecat/client/HostileDogRenderState.java
- src/main/java/com/thecat/client/mixin/AgeableMobRendererAccessor.java
- src/main/resources/thecat.client.mixins.json

Edited:
- src/main/java/com/thecat/entity/HostileDogEntity.java
- src/main/java/com/thecat/client/TheCatClient.java
- src/main/resources/fabric.mod.json (adds `mixins`)
- src/gametest/java/com/thecat/DogGameTest.java (new test `syncedAsleepFlagFollowsSleepAndReload`)
- the spec and plan docs (one line each)

## Tests
`JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks` gives BUILD SUCCESSFUL:
- 82 unit tests, 0 failures (75 before + 7 new).
- "All 26 required tests passed" (25 gametests before + 1 new).

The new gametest checks that the flag:
- is false at spawn;
- is true after a bone through the real `mobInteract` path;
- is true on a fresh dog loaded through `saveWithoutId` → `TagValueOutput` / `TagValueInput` → `load`, with sleepTicks restored;
- stays true while asleep and is false after the timer runs out;
- follows `sleep(100)` and `sleep(0)`.

This only checks the synced value on the server side. No client-side check was possible headlessly, and none was faked.

Dedicated server safety: `grep` finds no `net.minecraft.client` or `com.thecat.client` reference outside `com/thecat/client/`. The mixin is only in the `client` mixin section, and the renderer is only registered from the client entrypoint. The gametest server (a headless server run) started and passed with the new mixin config. `runClient` was not started.

## Not verified (no display)
- The actual look of the lying pose, and whether the parts really line up: the head on the paws, legs not clipping through the body or the ground, the tail position.
- Whether the breathing reads well, and whether the 10-tick transition looks smooth.
- The collar layer reuses the parent model, so it should follow the pose. The wolf armor layer uses its own model and would stay in the vanilla pose (this dog has no armor).
- The baby model is left vanilla, so it shows no lying pose.
- Whether the mixin accessor applies at client runtime. It compiles and loads fine in the server run, but `client` mixins are not applied there.

## Concern found
The spec says the old `calmTicks` key "is still read", but `readAdditionalSaveData` only reads `sleepTicks`, and nothing in src mentions `calmTicks`. This was already the case before my change. I left it as it is because the task said persistence behaviour must not change.
