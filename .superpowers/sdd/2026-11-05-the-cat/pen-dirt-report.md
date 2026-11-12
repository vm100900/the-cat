# Dog Pen Dirt report

## Verified 26.3 API names and paths
Checked with javap against `~/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft/minecraft-merged-deobf/26.3/minecraft-merged-deobf-26.3.jar`, and against the vanilla files inside it:
- `BlockBehaviour.Properties.ofFullCopy(BlockBehaviour)` and `Properties.setId(ResourceKey<Block>)`. The key is set before `new Block(...)`.
- Registration uses `Registry.register(BuiltInRegistries.BLOCK, ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(...)), block)`.
- Drop paths: `Block.getDrops(state, ServerLevel, pos, BlockEntity[, Entity, ItemInstance])`, `Block.dropResources(...)`, `Level.destroyBlock(pos, boolean)`.
- Block tag path: `data/minecraft/tags/block/mineable/shovel.json`. Vanilla has this exact file. `BlockTags.MINEABLE_WITH_SHOVEL`.
- Loot table path: `data/<ns>/loot_table/blocks/<id>.json`. Vanilla has `data/minecraft/loot_table/blocks/dirt.json`. Vanilla blocks with no drops (cake, fire, frogspawn) use only `{"type":"minecraft:block","random_sequence":...}`.
- Blockstate and model: `assets/minecraft/blockstates/dirt.json` (4 random y-rotations) and `models/block/dirt.json` (cube_all, texture `minecraft:block/dirt`). Both are copied.

## Files
New:
- `src/main/java/com/thecat/block/ModBlocks.java` registers `thecat:dog_pen_dirt` as a full copy of dirt's properties. It has no BlockItem.
- `src/main/resources/assets/thecat/blockstates/dog_pen_dirt.json` uses the `minecraft:block/dirt` model with the same rotations as vanilla.
- `src/main/resources/assets/thecat/models/block/dog_pen_dirt.json` is cube_all with the dirt texture. The blockstate points at the vanilla model directly, so this file is there for completeness.
- `src/main/resources/data/thecat/loot_table/blocks/dog_pen_dirt.json` has `pools: []`.
- `src/main/resources/data/minecraft/tags/block/mineable/shovel.json` uses `replace:false`.

Changed:
- TheCatMod: `ModBlocks.init()`.
- en_us.json: `block.thecat.dog_pen_dirt`.
- ChewRules: `PEN_DIRT_ID`, `PEN_DIRT_TICKS = 6000`.
- StarterLayout: `isDogHollow`, `isDogPenCell`, `dogPenCells()`.
- StarterKitHandler: `buildDogCell` places pen dirt. The base and ring are unchanged.
- GuideBook: pages 1-2 and `penMinutes()`.
- Tests: ChewRulesTest, StarterLayoutGeometryTest, GuideBookTest, StarterGameTest, DogGameTest.
- Docs: the spec's first-spawn section and chew-times line, and the plan's global constraint.

## Chew arithmetic
Pen block 6000 + cube wall (vanilla dirt) 400 = 6400 ticks, which is 5 min 20 s of chewing. The book shows this as "about 5 min 20 s".

ChewBlockGoal has a single break call, `level.destroyBlock(current, false)`. The stair and level paths both only pick `current`/`stairStep`, so no path drops anything. The empty loot table also covers explosions and player breaks.

## Tests
Command: `JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks`. Result: BUILD SUCCESSFUL. 53 unit tests passed (50 before, plus 3 new: `dogPenDirtTakesFiveMinutes`, `dogPenCellsAre26SolidDogBlockCellsApartFromCubeAndRing`, `dogCellPageNoLongerPromisesUnderAMinute`), 0 failures. 18 gametests passed (16 before, plus `dogChewsPenDirtSlowly` and `dogPenDirtNeverDrops`).

New gametests:
- `dogPenDirtNeverDrops` checks that `asItem()==AIR`, that no item is registered under the id, the shovel tag, and the dirt hardness. It confirms `getDrops` is empty, with and without a shovel. It then breaks blocks with `destroyBlock(false)`, `destroyBlock(true)` and `dropResources`, and finds 0 item entities. A vanilla dirt control does drop.
- `dogChewsPenDirtSlowly` confirms the dog targets a pen block, and that all pen blocks are intact at tick 600.

## Notes and what cannot be verified without a client
- With no block item, creative pick-block on the block gives nothing, and the block does not appear in creative tabs or `/give`. It can still be placed with `/setblock`. Nothing errored in the headless run.
- Not verified: how it looks in game (the texture and model loading cleanly, with no missing-texture block), and a real survival player breaking it with no drop and the dirt dig sound. The server-side loot path is covered by the gametest.
