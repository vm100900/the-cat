# Dog curled-up sleep pose and 'Zz' particle: report

Status: DONE_WITH_CONCERNS. The build is green. Nothing was looked at in a client because this machine has no display, so I could not see either the curl or the Z.

## Real 26.3 API used
I read the names from the 26.3 merged jar, using `javap` and Vineflower on the class files. No sources jar exists.
- Model: `net.minecraft.client.model.animal.wolf.AdultWolfModel.createBodyLayer()` provided the pivots and boxes below. The parts I pose are `head`, `body`, `upper_body` (the mane), `right_hind_leg`, `left_hind_leg`, `right_front_leg`, `left_front_leg` and `tail` (a child `real_tail`).
- Particle type: `FabricParticleTypes.simple()` (fabric-particles-v1 5.0.28), registered with `Registry.register(BuiltInRegistries.PARTICLE_TYPE, Identifier.fromNamespaceAndPath("thecat","sleep_z"), ...)` in `TheCatMod.SLEEP_Z`.
- Client factory:
  - In 26.3 this is `net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry.getInstance().register(type, PendingParticleProvider)`. The old `ParticleFactoryRegistry` does not exist.
  - I register `SleepZParticle.Provider::new` (a `SpriteSet` to `ParticleProvider<SimpleParticleType>`) in `TheCatClient`.
  - The particle extends `SingleQuadParticle` and uses `Layer.TRANSLUCENT`.
- Particle definition: `assets/thecat/particles/sleep_z.json` contains `{"textures":["thecat:sleep_z"]}`, which maps to `assets/thecat/textures/particle/sleep_z.png`. This is the same scheme vanilla uses for `assets/minecraft/particles/note.json`.
- Server send: `ServerLevel.sendParticles(TheCatMod.SLEEP_Z, x, y, z, 0, scale, 0, 0, 1.0)`.
  - With count 0, the offset times the speed reaches the provider as xAux.
  - xAux carries the size factor: 1.0 (small) or 1.6 (big), alternating each interval.

## Geometry constants (copied into DogSleepPose)
Units are model pixels, +y is down, and the ground is at y 24.

| Part | Pivot | Box or point |
|---|---|---|
| Head | (-1, 13.5, -7) | box (-2,-3,-2, 6x6x4); snout tip at local (1, 1.5, -5) |
| Body | (0, 14, 2), xRot PI/2 | box (-3,-2,-3, 6x9x6) |
| Mane | (-1, 14, -3), xRot PI/2 | box (-3,-3,-3, 8x6x7) |
| Legs | hind (-2.5 / 0.5, 16, 7); front (-2.5 / 0.5, 16, -4) | box (0,0,-1, 2x8x2) |
| Tail | (-1, 12, 8), xRot PI/5 | tip at local (1, 8, 0) |

Kinematics:
- A point's position is pivot + offset + Rz·Ry·Rx·local, the same order as ModelPart's `rotationZYX`.
- Helpers: `transform`, `lowestY`, `snoutTip`, `tailTip`, `bellyY`, `legLowestY` and `blendedPose`.

## Final pose
Each entry is offset (dx, dy, dz) in pixels, then the absolute rotation (xRot, yRot, zRot) in radians.

| Part | Offset | Rotation | Notes |
|---|---|---|---|
| Body and mane | (0, 6, 0) | (PI/2 - 0.08, 0, 0.15) | lowered, slight pitch, rolled onto the right side |
| Head | (-3.5, 5.5, 5) | (0.3, 2.27, 0.2) | turned back about 130 degrees along the right flank, chin down |
| Front legs | (0, 6.5, 0) | (PI/2, ±0.15, 0) | folded back under the chest |
| Hind legs | (0, 6.5, 0) | (-PI/2, ±0.3, 0) | tucked forward under the hips |
| Tail | (-1.5, 9, -1) | (PI/2, -2.4, 0) | on the ground, swept forward along the right flank |

Breathing (0.35 px, 4 s period) and the 10-tick smoothstep blend are unchanged.

## Computed measurements

| Measurement | Neutral | Curled |
|---|---|---|
| Snout tip | (0, 15, -12) | (-8.96, 21.07, 0.02) |
| Tail tip | (0, 18.47, 12.70) | (-8.64, 21.0, 1.78) |
| Snout to tail distance | 24.95 | 1.78 (7%) |
| Belly (lowest torso point) | y 17 | y 23.96 (clearance 0.04 px) |
| Lowest leg point | y 24 | y 23.5 (all four legs) |

- Every curled leg is at or above the belly line.
- In the curled pose the lowest point of the head box is y 22.5.

## Sitting override
- `HostileDogRenderer.extractRenderState` sets `isSitting = false` whenever the sleep progress is above 0. The curled pose therefore fully replaces the vanilla sitting pose on the client, and it blends from the standing pose.
- When he wakes, the progress counts down over 10 ticks and the model blends back.
- The server still calls `setInSittingPose(true)`.

## Old save key
`readAdditionalSaveData` now reads `in.getIntOr("sleepTicks", in.getIntOr("calmTicks", 0))`. Only `sleepTicks` is written.

## PNG
`sleep_z.png` is an original 8x8 RGBA image: a pale-blue letter Z (#E6F2FF) on a transparent background. I wrote it with a small Python script, `/tmp/pngmk/mk.py`, using only the standard library (`zlib` and `struct`). It is not copied from any Mojang texture.

## Files
New:
- src/main/java/com/thecat/logic/SleepZTiming.java
- src/main/java/com/thecat/client/SleepZParticle.java
- src/test/java/com/thecat/logic/SleepZTimingTest.java
- src/main/resources/assets/thecat/particles/sleep_z.json
- src/main/resources/assets/thecat/textures/particle/sleep_z.png

Edited:
- src/main/java/com/thecat/logic/DogSleepPose.java (constants, pose and kinematics)
- src/main/java/com/thecat/TheCatMod.java (`SLEEP_Z`)
- src/main/java/com/thecat/client/TheCatClient.java (provider registration)
- src/main/java/com/thecat/entity/HostileDogEntity.java (Z send replaces CLOUD at the same 20-tick cadence, the `getSleepZSent()` counter, the calmTicks read)
- src/test/java/com/thecat/logic/DogSleepPoseTest.java
- src/gametest/java/com/thecat/DogGameTest.java (two new tests)
- the spec and plan docs

`HostileDogModel` is unchanged. It already applies the `DogSleepPose` constants to every part.

No build configuration was needed. The resources under src/main/resources are packaged automatically, and the jar contains `assets/thecat/particles/sleep_z.json` and `assets/thecat/textures/particle/sleep_z.png`.

## Tests
Command: `JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks` gives BUILD SUCCESSFUL.

Unit tests: 89, 0 failures (82 before, +7).
- I replaced `bodyIsLowered` because it only checked that dy > 4, which a sitting-like pose also passes.
- New tests in its place:
  - `neutralKinematicsMatchVanillaGeometry`
  - `curledSnoutMeetsTail` (distance < 40% of neutral)
  - `headTurnedBackAndDown` (yaw 100 to 150 degrees, pitch down)
  - `bellyIsOnTheGround` (clearance ≤ 3, tilted)
  - `legsAreTucked` (legs ≤ belly + 0.5)
  - `blendedPoseEndpoints` (0 equals neutral, 1 equals curled)
- New in `SleepZTimingTest`: two tests for the cadence (every 20 ticks, only while asleep) and the small/big alternation.
- All other pose tests are kept: blend, clamp, monotone, breathing and transition.

Gametests: "All 28 required tests passed" (26 before, +2).
- `sleepingDogSendsSleepZParticles`: the type is registered as `thecat:sleep_z`. A sleeping dog makes 3 or 4 sends in 61 ticks through the real tick path, and an awake dog makes 0.
- `oldCalmTicksKeyIsRead`: goes through the real save/load path. `calmTicks` 321 becomes sleepTicks 321, and the dog is asleep. The re-save has `sleepTicks` and no `calmTicks`. `sleepTicks` wins when both keys are present.

## Not verified (no client)
- How the curl actually looks on screen:
  - whether boxes clip into each other (the head and tail meet on the right flank and partly overlap the body; the folded legs sit inside the body box);
  - whether the collar layer follows the pose;
  - whether the 2.27 rad yaw or the -2.4 rad tail sweep pass through the body visibly while blending.
- The Z particle on screen:
  - whether the sprite loads and stitches into the particle atlas;
  - how big it looks (base quadSize 0.12, growing to 2x, and 1.6x for the big variant);
  - the drift, the fade and the translucency.
- Whether the client provider registration takes effect at runtime. It compiles, but the gametest server does not run client entrypoints.
- The server-side counter shows that `sendParticles` is called. Whether a client receives the packet was not observed.
