# Starter island report (2026-11-05)

## Final geometry (origin sx, sy, sz = cube floor layer)
- Constants in `StarterLayout`: `ISLAND_HALF = 12`, `ISLAND = 25`, `ISLAND_DEPTH = 10`. `RING_WIDTH`, `RING_HALF`, `isRing`, `ringCells`, `baseFootprint` removed (dead).
- Cube unchanged: x -3..3, z -3..3, y 0..6; room x -2..2, z -2..2, y 1..5 (air).
- Dog pen block unchanged: x 4..6, y 0..2, z -1..1, `thecat:dog_pen_dirt`, hollow (5,1,0). Chew arithmetic unchanged (6000 + 400 ticks).
- Grass (`grassCells`, `isGrass`): y 0, x -12..12, z -12..12 minus the cube footprint (49) and dog footprint (9) = 567. Top flush with the room floor top.
- Dirt body (`dirtBodyCells`, `isDirtBody`): y -1..-10 under the whole 25x25 (cube and dog block included) = 6250.
- No overlap: grass, dirt body, dog pen and cube are disjoint (unit-tested); cube and dog are placed after the island but cover none of its cells.
- Depth clamp: `islandDepthAbove(minY) = clamp(sy - minY, 0, 10)`; `build` logs a warning when clamped.

## Void vs normal worlds
- Void: cube floor at y 64 (`VOID_FLOOR_Y`, existing clamp), all 567 + 6250 island cells placed unconditionally, nothing below y -10, world spawn moved to the interior as before.
- Normal: site search reads a 57x57 surface lava map (radius 16 + island half 12) once and checks each spiral candidate's whole 25x25 footprint with an O(1) prefix sum (`StarterLayout.firstLavaFreeOffset`, pure Java); bounded at 33x33 candidates; falls back to spawn with a warning. Site y = surface at the chosen centre. Grass and dirt only replace air, fluids or `canBeReplaced()` blocks; each dirt column stops at the first solid terrain block. The cube and dog block still overwrite their own cells as before.

## Performance
- Island, cube and dog pen placed with `Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS` (2 | 816): no neighbour updates, no shape updates, no drops, no onPlace. Client sync stays on (the player may already have those chunks), and the chunk holder batches changes into per-section packets once per tick, so no packet storm. Chest still uses flag 3 (block entity).
- Chunks under the island (2x2 to 3x3) are loaded once up front with `level.getChunk`.
- Everything runs once in the join handler; nothing per tick.

## Files changed
- src/main/java/com/thecat/logic/StarterLayout.java
- src/main/java/com/thecat/event/StarterKitHandler.java
- src/main/java/com/thecat/logic/GuideBook.java (page 1: "You start on a grass island, 25x25 with 10 blocks of dirt under it, ..." built from constants)
- src/test/java/com/thecat/logic/StarterLayoutGeometryTest.java (ring/base tests replaced by grass, dirt body, depth clamp, lava-footprint search tests)
- src/test/java/com/thecat/logic/StarterLayoutVoidTest.java
- src/test/java/com/thecat/logic/GuideBookTest.java
- src/gametest/java/com/thecat/StarterGameTest.java
- docs/superpowers/specs/2026-11-05-the-cat-design.md, docs/superpowers/plans/2026-11-05-the-cat.md

## Tests
`JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks` -> BUILD SUCCESSFUL; 55 unit tests, 0 failures (was 53: +3 new, the old base test folded into the dirt-body test); 18/18 gametests passed.
Gametests build in absolute world coordinates above the test box (the structure is much smaller than the island; `level.setBlock` with absolute positions is not clamped), via `StarterKitHandler.build(level, player, layout, true)` (explicit void mode still accepted). They check every grass cell (567), every dirt cell (6250), air for 5 layers below y -10 and around the 25x25 edge, cube and dog pen unchanged. The two starter tests use different heights (relative y 40 and 70) so their islands cannot overlap.

## Not verifiable without a client
- How the island looks; client sync of the batched updates.
- Lag on first join (about 7,200 block sets plus the 57x57 surface scan in normal worlds).
- A normal-world site on uneven terrain, water or near lava; the depth clamp in a real low-min-Y dimension.
