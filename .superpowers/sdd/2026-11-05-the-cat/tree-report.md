# Starter tree report

Tree (offsets from build origin sx,sy,sz): trunk base x sx-7, z sz-3, on grass (y sy); logs y sy+1..sy+7 (7 x minecraft:spruce_log, axis y).
Leaves (minecraft:spruce_leaves, persistent=true, waterlogged=false, distance = Manhattan distance to nearest log, 1..7): layers (dy, radius) = (2,3),(3,3),(4,2),(5,2),(6,1),(7,1),(8,0); corners trimmed (|dx|+|dz| <= r+1), trunk column excluded. 36+36+20+20+8+8+1 = 129 leaves. Properties confirmed from the 26.3 merged jar via javap: LeavesBlock.DISTANCE/PERSISTENT/WATERLOGGED, RotatedPillarBlock.AXIS.
Clearance: x -10..-4, z -6..0 vs player (0,0), cat (-1,1), chest (1,-1): >= 3 blocks horizontally; dog block x 4..6; island edge -12..12 (2+ margin).
Placement: StarterKitHandler.buildTree, after the dog block, same BULK_FLAGS, only into air/fluid/replaceable cells.

Files changed: StarterLayout.java (TREE_* constants, trunkCells, leafCells, leafDistance), StarterKitHandler.java (buildTree, chest without saplings, slots 0..4), GuideBook.java (tree mentioned, no saplings), GuideBookTest.java, new StarterTreeTest.java (6 tests), StarterGameTest.java (chest exactly 5 stacks and content set, no saplings, trunk/leaf assertions, grass-walkable check exempts the trunk column, clear/box heights extended), spec and plan docs.

Tests: `JAVA_HOME=.../openjdk@25/... ./gradlew build --rerun-tasks` -> BUILD SUCCESSFUL; 59 unit tests (53 + 6 new) pass, 18/18 gametests pass.

Cannot verify without a client: how the tree looks, leaf rendering/texture, whether the cone shape looks natural, and real normal-world terrain interplay (trees clipped by terrain, only gametested in the void path).
