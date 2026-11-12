# Room + grass ring change: report

Status: DONE

## Final coordinates (relative to build origin (sx, sy, sz); sy = cube bottom/floor layer; matches the code)
- Constants (StarterLayout): ROOM = 5, WALL = 1, CUBE = ROOM + 2*WALL = 7, RING_WIDTH = 3, DOG_CELL = 3 (CUBE_HALF 3, ROOM_HALF 2, RING_HALF 6).
- Cube: x -3..3, z -3..3, y 0..6 (343 cells). Interior (air): x -2..2, z -2..2, y 1..5 (125 cells). Roof landing: y 7 over x -3..3, z -3..3.
- Player (0,1,0); cat (-1,1,1); chest (1,1,-1). All distinct, on the interior floor (y 1).
- Dog block: x 4..6, y 0..2, z -1..1; hollow (5,1,0). Shares a face with the +X wall (x 3) at its middle; no overlap with the cube.
- Grass ring: y 0, x -6..6, z -6..6 minus the cube footprint (x,z -3..3) minus the dog block bottom (x 4..6, z -1..1) = 169 - 49 - 9 = 111 cells. Top flush with the interior floor top.
- Normal-world dirt base: y -1 under the full 13x13 (169 cells: cube + dog block + ring), filled only where air or water. Void world: no base.
- Dog chew path: (4,1,0) dog-block dirt, then (3,1,0) cube wall, then interior (2,1,0): 2 dirt blocks x 400 ticks = 800 ticks of chewing (unchanged).
- Void height unchanged (floor y 64, player y 65); clamp now uses maxY - 7.

## Files changed
- src/main/java/com/thecat/logic/StarterLayout.java (constants, 7-cube geometry, isRing/ringCells, 13x13 baseFootprint, 7x7 roof, dog via constants)
- src/main/java/com/thecat/event/StarterKitHandler.java (places grass ring after cube and dog block; base loop unchanged and still gated on !voidWorld)
- src/test/java/com/thecat/logic/StarterLayoutVoidTest.java (roof at y 71 / 7x7; ring landing safe)
- src/test/java/com/thecat/logic/StarterLayoutGeometryTest.java (new, 8 tests: constants, cube/interior extents, wall thickness per face, dog block position and no overlap, 2-block chew = 800 ticks, ring width/flushness/exclusions, player/cat/chest, base coverage)
- src/gametest/java/com/thecat/StarterGameTest.java (ring grass + walkable checks, 111-cell count, no blocks below the 13x13 in void mode, cleanup/entity box cover the ring, respawn: ring landing not moved, void beyond the ring moved)
- docs/superpowers/specs/2026-11-05-the-cat-design.md (first-spawn section)

## Tests
`JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks` -> BUILD SUCCESSFUL; 45 unit tests pass (37 baseline + 8 new, 0 failures), "All 15 required tests passed" (gametests). No tests deleted or weakened.

## Not verifiable without a client
- How the 7x7x7 cube and grass ring look in a real world (textures, lighting inside the bigger dark room, grass spreading/decaying under the cube shadow).
- Normal-world sites on uneven terrain: the 13x13 footprint is placed at the centre column's surface height, so on slopes the ring may cut into hills (leaving terrain above it) or overhang with a one-block dirt base only; trees/plants in the ring footprint are overwritten at y 0 but anything above stays.
- The actual dog chew timing in play (path logic from the hollow toward the player).
