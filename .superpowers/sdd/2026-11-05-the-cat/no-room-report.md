# No-room starter build: report

## Final geometry (offsets from build origin sx, sy, sz)
- No cube or room.
- Grass: y 0, x/z -12..12, minus the dog block footprint (x 4..6, z -1..1): 616 blocks. The old cube footprint (x/z -3..3) is now plain grass.
- Dirt body: y -1..-10 under the whole 25x25: 6250 blocks (unchanged).
- Dog pen block: x 4..6, y 0..2, z -1..1, 26 `thecat:dog_pen_dirt`, hollow (5,1,0) holds the dog. Bottom layer replaces grass. Stands alone.
- Player (0,1,0), cat (-1,1,1), chest (1,1,-1): distinct, standing on grass, inside the footprint, not touching the dog block. Chest contents unchanged.
- Dog escape: one pen block = 6000 ticks = 5 min (was 6400).
- World spawn/respawn (void build): the standing cell (0,1,0), i.e. y 65 in the void preset.
- Respawn safety: `StarterLayout.isUnsafeLanding(boolean solidWithinSafeDrop)` = no solid block within 3 below the feet. Roof case removed. Unsafe void respawns still teleport to the standing cell.
- New constants: `DOG_OFFSET_X = 4` (dog block start, was CUBE_HALF+1) and `HEADROOM = DOG_CELL + 1 = 4`, which replaces CUBE (7) in the height clamps (void layout `maxY - HEADROOM`, surface clamp). Behaviour only changes in dimensions under about 70 blocks tall.
- Removed: ROOM, WALL, CUBE, CUBE_HALF, ROOM_HALF, cubeMin{X,Y,Z}, isCubeInterior, isInCube, isOnRoof, the two-argument isUnsafeLanding, StarterKitHandler.buildCube.

## Cat and dog rescue
- Cat rescue (SpecialCatEntity.rescueIfNeeded) teleports to the owner (or the owner's own spot after a void fall). With the owner offline after a void fall it goes to overworld spawn + 1 block. None of these use the cube. The offline fallback now lands one block above the standing cell and drops 1 block onto the grass.
- Dog rescue (HostileDogEntity.rescue) goes to the nearest special cat, otherwise spawn + 1. Unchanged and not tied to the cube.

## Removed or replaced tests
Unit tests (55 before, 53 after):
- StarterLayoutGeometryTest.cubeSpansMinus3To3AndInteriorIs5x5x5: removed. It only tested the cube and interior.
- StarterLayoutGeometryTest.wallsAreOneBlockThickOnEveryFace: removed. It only tested the cube walls.
- StarterLayoutVoidTest.roofLandingIsUnsafeEvenThoughSolid: removed. The roof case no longer exists.
- Replaced or renamed (still cover the same thing, now for the island): constantsDescribeA7CubeWith5RoomAnd25x10Island -> constantsDescribe25x10IslandAndDogBlock; dogBlockAgainstMiddleOfPlusXWall -> dogBlockStandsAloneOnTheIsland; dogChewsTwoDirtBlocksToReachInterior -> dogChewsOnePenBlockToGetOut (6000 ticks); grassIs25x25FlushWithFloorAndSkipsCubeAndDog -> grassIsFull25x25MinusDogFootprint (616); playerCatChestDistinctOnInteriorFloor -> playerCatChestDistinctOnGrassNearCentre; bedOnSolidGroundOrInteriorIsLeftAlone -> landingOnIslandGrassIsSafe + bedOnSolidGroundElsewhereIsLeftAlone; landingOverVoidIsUnsafe now also checks a spot past the island edge. ChewRulesTest.starterBreakoutArithmetic now asserts 6000 (not 6400). GuideBookTest now checks the new wording and that "cube", "room", "wall takes" and "per block" are gone.
- Gametests (still 18): in StarterGameTest, removed the cube wall/interior loop, the cube-bottom branch, the "dog against +X wall" check and the roof-landing case. Added: grass count 616, dog entity in the hollow, chest on grass, cat on grass at its cell, spawn standing on grass and the player at spawn. A centre-grass landing (former cube footprint) is not moved. Renamed voidRespawnFixMovesUnsafeLandingsIntoTheCube -> voidRespawnFixMovesUnsafeLandingsToStandingCell. DogGameTest is unchanged (the chew tests).

## Guide book
- Page 1: grass island 25x25 with 10 blocks of dirt under it, your cat and this chest; the dog is sealed in a special dirt block (his pen) beside you.
- Page 2: takes him 5 min to chew out of (from PEN_DIRT_TICKS); use the saplings and gravel to wall him in (fences or blocks); he cannot be hurt, but blocks slow him down.
- Other pages unchanged.

## Files changed
- src/main/java/com/thecat/logic/StarterLayout.java
- src/main/java/com/thecat/event/StarterKitHandler.java
- src/main/java/com/thecat/logic/GuideBook.java
- src/test/java/com/thecat/logic/StarterLayoutGeometryTest.java, StarterLayoutVoidTest.java, GuideBookTest.java, ChewRulesTest.java
- src/gametest/java/com/thecat/StarterGameTest.java
- docs/superpowers/specs/2026-11-05-the-cat-design.md (first-spawn section)
- docs/superpowers/plans/2026-11-05-the-cat.md (global constraints line 22)

## Tests
`cd <repo> && JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks`: BUILD SUCCESSFUL. 53 unit tests, 0 failures. "All 18 required tests passed" (gametests).

## Needs a client to verify
- How the open island start looks and feels. Whether the player, cat and chest appear correctly on a real join in the Skyblock preset and in a normal world (including terrain-friendly placement on uneven ground).
- The dog actually chewing out after about 5 minutes in real play, and his pathing on the open island afterwards.
- A real death respawn in the void preset (bed and no-bed cases).
- How the guide book pages lay out on screen.
