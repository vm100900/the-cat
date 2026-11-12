# Cat emerge 2: 4 s warden-style claw-up and heavier dirt

Status: DONE_WITH_CONCERNS. The build is green. There is no display on this machine, so runClient was never started and the animation was never seen.

## Real 26.3 API used (javap on the merged 26.3 jar)
- Model: `net.minecraft.client.model.animal.feline.AdultCatModel` extends `AdultFelineModel<CatRenderState>` extends `AbstractFelineModel`. Its protected parts are `head`, `body`, `leftFrontLeg`, `rightFrontLeg`, `leftHindLeg`, `rightHindLeg`, `tail1` and `tail2`. The layer names are `left_front_leg` and `right_front_leg`, both pivoted at (±1.2, 14.1, -5); hind legs (±1.1, 18, 5); head (0, 15, -9); body xRot PI/2.
- Rotation conventions: `setupAnim` sets the absolute leg `xRot` to `Mth.cos(walkPos*0.6662 [+PI]) * speed` and `head.xRot = state.xRot * DEG`. Model +y points down and the nose points to -z. My pose adds deltas after `super.setupAnim`, so walking, sitting and lying stay vanilla whenever the cat is not emerging.
- Renderer: `CatRenderer` extends `AgeableMobRenderer`, whose `adultModel` is private final. The existing `AgeableMobRendererAccessor` mixin (`thecat$setAdultModel`) swaps it, the same way the dog renderer does.
- Collar: vanilla `CatCollarLayer` bakes its own `AdultCatModel` from `ModelLayers.CAT_COLLAR`, so it would not follow the pose. The renderer therefore clears `layers` and adds `SpecialCatCollarLayer`, a copy of the vanilla layer.
  - The copy uses `SpecialCatModel` on `CAT_COLLAR` and vanilla `BabyCatModel` on `CAT_BABY_COLLAR`.
  - It draws with the vanilla textures `textures/entity/cat/cat_collar(_baby).png` and the call `RenderLayer.coloredCutoutModelCopyLayerRender(model, tex, pose, collector, light, state, collarColor.getTextureDiffuseColor(), 1)`, the same as vanilla.
- Body pitch: in `setupRotations`, after `super`, I call `PoseStack.rotateDegrees(Axis.XP, pitch)` around a pivot at z = +5/16 (the hind legs). `mulPose(Quaternionf)` does not exist in 26.3. A positive X rotation lifts -z, which is the nose.
- Rise: the emerge offset is still translated before the vanilla rotations, divided by `state.scale` as before. The 1.25 scale, name tag and aura use unchanged vanilla or server paths.
- Particles: `ServerLevel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, stateBelow), x, y, z, 0, vx, vy, vz, 1.0)`, one call per particle. With count 0 the offset is used as velocity.

## Final numbers
`CatEmerge`:
- `EMERGE_TICKS` = 80.
- Ring: `PARTICLE_INTERVAL` 2, `RING_RADIUS` 0.5, 4 to 6 particles per burst (4 + round(2·progress)).
- Speeds: outward 0.05 to 0.20, upward 0.05 to 0.15, both growing linearly with progress.
- Surface burst: 18 particles at `SURFACE_REMAINING` = 12 (progress 0.85). Its radius is 0.4, outward speed 0.24 and upward speed 0.225.
- `MAX_PARTICLES_PER_TICK` = 24. That is about 40 ring bursts plus the one surface burst, roughly 220 particles in total.

`CatEmergePose`. All values are deltas; p is the linear progress.

| Part | Behaviour |
|---|---|
| Front legs | `xRot += -(reach + swing)` |
| Reach | 1.2 rad (about 69 degrees) at p 0, smoothstep down to 0 at p 0.70 |
| Swing | 0.6 rad · envelope · sin(2π·t/16), with t = p·80 ticks; the left leg is the negative of the right |
| Swing envelope | 0.5 at p 0, rises to 1 by p 0.20, holds until p 0.45, eases to 0 at p 0.70 |
| Head | `xRot += -0.35` rad (about 20 degrees, nose up and back), smoothstep to 0 at p 0.85 |
| Body pitch | 30 degrees nose-up at p 0, smoothstep to 0 at p 1 |
| Settle bob | -0.06 · sin(π·(p-0.85)/0.15) blocks during the last 15% |
| Vertical offset | `CatEmerge.verticalOffset` (cubic ease-out × height) plus the settle bob; exactly 0 at p 1 |

## Files
New:
- src/main/java/com/thecat/logic/CatEmergePose.java
- src/main/java/com/thecat/client/SpecialCatModel.java
- src/main/java/com/thecat/client/SpecialCatCollarLayer.java
- src/test/java/com/thecat/logic/CatEmergePoseTest.java

Modified:
- src/main/java/com/thecat/logic/CatEmerge.java (80 ticks and the particle helpers)
- src/main/java/com/thecat/entity/SpecialCatEntity.java (ring and burst in `tickEmerge`, `emitRing`)
- src/main/java/com/thecat/client/SpecialCatRenderer.java
- src/main/java/com/thecat/client/SpecialCatRenderState.java
- src/test/java/com/thecat/logic/CatEmergeTest.java
- docs/superpowers/specs/2026-11-05-the-cat-design.md (cat section)
- docs/superpowers/plans/2026-11-05-the-cat.md (global constraints)

Unchanged:
- The rescue, invulnerability and immobility, persistence, the synced value, the start sound (WARDEN_EMERGE) and the final POOF.
- The GuideBook does not mention the duration, so it was not changed. The guide limit tests still pass.
- The gametests already read `CatEmerge.EMERGE_TICKS` and contain no magic 60. Their timings (maxTicks 200, the check that remaining ticks are above EMERGE_TICKS - 5, then shortening to 2) still hold, so they were not changed.

Common code: grep finds no `com.thecat.client` reference outside the client package. The dedicated-server gametests pass.

## Tests
Removed: none.

Changed: `CatEmergeTest.countdownAndParticles` now uses the constant instead of the literals 60 and 59, and asserts EMERGE_TICKS == 80.

Added:
- CatEmergeTest +3:
  - `ringCadenceAndCountsGrow`
  - `surfaceBurstOnceAtBreakingTheSurface` (exactly once, at progress 0.85, 15 to 20 particles, per-tick bound)
  - `particleSpeedsGrowWithProgress`
- CatEmergePoseTest +8:
  - The start is the buried claw pose and the end is the neutral pose.
  - The oscillator is periodic (16).
  - The legs are in opposite phase, bounded by the amplitude, and periodic in the constant-envelope window.
  - The envelope grows and then decays to 0 by p 0.70.
  - Pitch, head and reach shrink monotonically towards 0.
  - The settle bob only happens in the last 15%.
  - All values are finite for p in {-1, 0, ..., 2, NaN}.

Command: `JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks`. Result: BUILD SUCCESSFUL, 111 unit tests with 0 failures (100 + 11), and "All 31 required tests passed".

## Not verified (no client)
- What the claw animation actually looks like: whether 69 degrees of reach plus 34 degrees of swing on a 30-degree pitched body reads as clawing up or as flailing.
- Whether the paws or head poke through the ground block oddly while buried, and whether the pivot at the hind legs makes the rear sink visibly below the block.
- Whether the swapped collar layer renders exactly like vanilla. It is a straight copy of the vanilla code path, but I could not see it.
- The particle look: whether block particles with count 0 keep the outward direction after the vanilla randomisation of the terrain particle velocity, and how dense 18 particles look.
- Name tag, shadow and aura positions during the emerge.
