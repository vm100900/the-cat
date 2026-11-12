# Raw-items-only wildcard: report

Status: DONE_WITH_CONCERNS (all tests pass; there are some rule-vs-intent cases listed under Discrepancies).

## Result
- The final wildcard list has **477 items** (the registry has 1658 entries including air). The full sorted list is in `raw-wildcard-items.txt`, written by the gametest `sleepPrizeWildcardRawItems` (test-only code).
- WILDCARD_CHANCE (0.02), `WildcardPrize.isWildcard/pick`, the weighted pool, enchanted book handling and "no prize from a hostile cat" are unchanged.

## Real 26.3 APIs used (adapter `com.thecat.event.RawItemSource`)
- Recipes: `MinecraftServer#getRecipeManager().getRecipes()` (`RecipeHolder<?>`), filtered to `recipe.getType() == RecipeType.CRAFTING`. This covers shaped, shapeless, transmute, decorated pot and the special recipes; smelting, blasting, smoking, campfire, stonecutting and smithing are other types and are ignored.
  - Slots: `Recipe#placementInfo().ingredients()`, and each `Ingredient#items()` (tag ingredients are already expanded to their member items). For non-placeable recipes (`PlacementInfo#isImpossibleToPlace`) the slots come from `ShapedCraftingRecipeDisplay`/`ShapelessCraftingRecipeDisplay#ingredients()`.
  - Results: `Recipe#display()` -> `RecipeDisplay#result().resolveForStacks(SlotDisplayContext.fromLevel(server.overworld()))` (item and count).
- Log tag: `ItemTags.LOGS` (`minecraft:logs`) via `BuiltInRegistries.ITEM.wrapAsHolder(item).is(...)`.
- Creative tabs: `BuiltInRegistries.CREATIVE_MODE_TAB` entries with `CreativeModeTab.Type.CATEGORY`, skipping `CreativeModeTabs.OP_BLOCKS` and `CreativeModeTabs.SPAWN_EGGS`. Each tab's private `displayItemsGenerator` is read by reflection and run with `new CreativeModeTab.ItemDisplayParameters(server.getWorldData().enabledFeatures(), false, server.registryAccess())` into a private collector. This avoids `CreativeModeTabs.tryRebuildTabContents`, which would change the shared static tab contents that the client screen uses. Items added to tabs only through Fabric's `ItemGroupEvents` are not seen. That is fine for vanilla, and this mod adds no tab items.
- Events (`SleepPrizeHandler.register`): `ServerLifecycleEvents.SERVER_STARTED` builds the list (recipes and tags are loaded by then; the old code used SERVER_STARTING). `END_DATA_PACK_RELOAD` rebuilds it when the reload succeeds, and `SERVER_STOPPED` clears it. If a caller asks before SERVER_STARTED (for example a gametest), the list is built lazily.
- Failure: if the build throws or the list comes out empty, `SleepPrizeHandler.buildWildcardItems` logs an error and stores an empty list. `createPrize` then treats a wildcard hit as a miss and rolls the normal pool. There is no fallback to the full registry.

## Pure logic (`com.thecat.logic.RawItemFilter`)
- Graph: an edge goes from every ingredient alternative to the recipe result. SCCs are found with an iterative Tarjan.
- Crafted vs raw: a recipe is **external** to its result's SCC when every slot can be filled with an item outside that SCC. An SCC is **crafted** if any recipe producing any of its members is external, and then all its members are excluded. A cycle with no raw member (for example all wool colours, which are fed by string) is therefore excluded entirely. Otherwise the SCC is raw. This rule keeps copper raw: 26.3 has `copper_ingot` from `waxed_copper_block`, and the waxed block is made from `copper_block` + honeycomb, which puts it inside the copper cycle. Honeycomb alone cannot make it, so the recipe is not external.
- Base unit (one item per raw SCC):
  1. A one-member SCC keeps that member.
  2. Otherwise, a member is *unpacked* when a recipe produces it with count > 1 and that recipe's only in-SCC slot holds a different member (its source). The candidates are unpacked members with at least one source that is not itself unpacked. In practice this is the largest unit you get by unpacking a storage block: ingot (not nugget, not block), diamond (not block).
  3. If there is a tie or no candidate, pick the fewest crafting recipes producing the member.
  4. If still tied, pick the lexicographically smallest id.
- Final list = base units ∩ survival tab items − `NOT_SURVIVAL`/`infested_*` − `SPECIAL_CRAFTED` − `minecraft:logs` members − `NAMED_EXCLUSIONS` (`minecraft:stone`, `minecraft:cobblestone`, `minecraft:obsidian`, kept in one constant set next to `LOG_TAG`).

## Explicit non-survival exclusions (`RawItemFilter.NOT_SURVIVAL`, plus prefix `minecraft:infested_`)
| id | reason |
|---|---|
| bedrock, reinforced_deepslate, end_portal_frame | unbreakable in survival |
| spawner, trial_spawner, vault | drop nothing, even with silk touch |
| budding_amethyst | drops nothing, even with silk touch |
| infested_* | silk touch gives the plain block, never the infested item |
| farmland, dirt_path | drop dirt, even with silk touch |
| chorus_plant | drops chorus fruit, never itself |
| frogspawn | cannot be picked up |
| petrified_oak_slab | legacy item with no survival source |
| written_book, filled_map | need components a default stack lacks (and are crafted or written) |
| knowledge_book | technical (in no tab anyway) |
| player_head | no survival source (charged creepers drop mob heads, not player heads) |
| suspicious_sand, suspicious_gravel | break into nothing, even with silk touch |
| potion, splash_potion, lingering_potion, tipped_arrow | a default stack has no contents ("uncraftable" potion) |

`SPECIAL_CRAFTED = {minecraft:firework_star}`: FireworkStarRecipe and FireworkStarFadeRecipe are crafting recipes that publish no display, so the data cannot show their result. Firework star is clearly crafted, so it is excluded. The other special recipes either produce items that are already crafted or excluded, or they have displays.

The enchanted book has no crafting recipe and is obtainable in survival, so it stays in the list and `stackOf` gives it a real enchantment, as before.

## Discrepancies / judgement calls (rule kept as specified)
- All required inclusions and exclusions held against the real 26.3 data. No assertion was dropped.
- Smithing results stay in the list, because the user's rule ignores smithing: netherite tools, armour, horse armour, nautilus armour and the spear. If they should go, add "smithing transform" recipes to the graph.
- Smelted items stay in the list, as intended (iron ingot is itself smelted). This includes glass, smooth stone, cooked meat, charcoal, brick, terracotta, glazed terracotta, green dye, dried kelp, cracked bricks, smooth sandstone and quartz, and popped chorus fruit.
- Items made by world interactions stay in the list: filled buckets (water, lava, milk, powder snow, fish, axolotl, tadpole), concrete, and the oxidised copper variants of crafted items (exposed/weathered/oxidized copper doors, chests, bars, golem statues and so on). They have no crafting recipe that produces them. Add them to `NAMED_EXCLUSIONS` if they are unwanted.
- **leather is excluded**: 26.3 has 4 rabbit hide -> leather, so leather is "crafted from other items" even though cows drop it. rabbit_hide stays in the list.
- honey: honey_bottle and honey_block form a raw SCC (the bottle needs the block plus glass bottles), so honey_bottle is kept.
- stripped_bamboo_block stays: it is not in `minecraft:logs` (bamboo uses `bamboo_blocks`) and comes from an axe, not a crafting recipe.

## Files changed
- new `src/main/java/com/thecat/logic/RawItemFilter.java`
- new `src/main/java/com/thecat/event/RawItemSource.java`
- `src/main/java/com/thecat/event/SleepPrizeHandler.java` (`allItems()` replaced by `wildcardItems(server)`; events; failure handling)
- `src/main/java/com/thecat/logic/GuideBook.java` (wildcard sentence; the sleep page intro was shortened to stay under 256 characters)
- new `src/test/java/com/thecat/logic/RawItemFilterTest.java` (10 tests)
- `src/test/java/com/thecat/logic/GuideBookTest.java` (new text asserted; old "any item in the game" asserted absent)
- `src/gametest/java/com/thecat/CatGameTest.java`: `sleepPrizeWildcardCoversWholeRegistry` was replaced by `sleepPrizeWildcardRawItems`. Membership assertions on the real data, the ItemStack sweep over the filtered list, enchanted book, forced hit inside the list, forced miss in the pool, and the dump.
- `docs/superpowers/specs/2026-11-05-the-cat-design.md` (sleep prize section), `docs/superpowers/plans/2026-11-05-the-cat.md` (global constraints)

Removed assertion: the old gametest's "list size == registry size - 1". It contradicts the new rule, so it was replaced by membership and exclusion checks plus a size sanity bound. Its other checks were kept in place: same-instance caching, no air, sweep, enchanted book, spread of picks and miss in the pool. No test method was removed without a replacement.

## Tests
`cd <repo> && JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks` -> BUILD SUCCESSFUL. 76 unit tests pass (66 + 10 new) and 22/22 gametests pass ("All 22 required tests passed"). The sweep covered 477 items with 0 failures.

## Not verifiable without a client
- The guide book page rendering and line wrapping in the book screen.
- That the integrated-server build does not disturb the client's creative inventory. It should not: the shared tab contents are never written, but this was only tested on a headless server.
- A real `/reload` in a live world (the reload hook compiles and is registered, but the gametest server does not exercise it), and the in-game drop by the bed.
- The empty or failed path (wildcard disabled) has no automated test, because forcing it needs a test hook in production code. It is checked by reading the code.

## Addendum: leather / rabbit hide override
User request: the pool must contain `minecraft:leather` and not `minecraft:rabbit_hide`. The crafting-recipe rule is unchanged. In `RawItemFilter`: new `INCLUDE_OVERRIDES` (`minecraft:leather`), added to the final list although 4 rabbit hide craft it, still subject to survival-obtainable, log, special-crafted and exclusion checks, and never duplicated (the result is a sorted set); `minecraft:rabbit_hide` added to `NAMED_EXCLUSIONS`. `select` gained an overload taking `includeOverrides` and `excluded`; the old signature uses the constants. New unit test `includeOverrideAddsLeatherAndExcludesRabbitHide` (77 unit tests); gametest membership now requires leather and forbids rabbit_hide. `raw-wildcard-items.txt` regenerated: 477 items (leather in, rabbit_hide out). Build: BUILD SUCCESSFUL, 77 unit tests, 22/22 gametests.
