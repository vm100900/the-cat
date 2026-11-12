# Wool / wildcard / leaf decay report (2026-11-06)

Status: DONE

## Real 26.3 APIs used
- Item registry iteration: `for (Item item : BuiltInRegistries.ITEM)` (Registry is Iterable), skipping `Items.AIR`; keys via `BuiltInRegistries.ITEM.getKey(item)`.
- Cache: `ServerLifecycleEvents.SERVER_STARTING` (Fabric lifecycle) rebuilds `SleepPrizeHandler.allItems` once per server start; lazy fallback if read earlier. Never rebuilt per roll (gametest checks the same list instance is returned).
- White wool: `Items.WOOL.white()` (26.3 has no `Items.WHITE_WOOL`; wool items are a `ColorCollection<Item>`). Id is `minecraft:white_wool`.
- Item drop: `new ItemEntity(ServerLevel, x, y + 0.5, z, ItemStack)` (this constructor sets vanilla's small random toss velocity), `setDefaultPickUpDelay()`, `ServerLevel.addFreshEntity`.
- Random: `ServerLevel.getRandom()` (RandomSource) for the wool roll, the wildcard roll and the wildcard pick.
- Enchanted book: unchanged `enchantBook` (EnchantmentHelper.updateEnchantments -> STORED_ENCHANTMENTS), now applied in `stackOf` so the wildcard path gets it too.

## Changes
1. Leaves decay: removed the persistent-leaf pass, `LeavesBlock` import, `StarterLayout.TREE_BOX_RADIUS`, `TREE_BOX_HEIGHT`, `isInTreeBox`. Position, seeds, 8 attempts and grass restore unchanged. Gametest `assertRealSpruce` now asserts leaves exist and `LeavesBlock.PERSISTENT` is false; the tree-bound check uses a test-local box (radius 4, height 14).
2. Wool: `minecraft:tropical_fish` added to the ordinary tier. New `logic/FeedingRewards` (`WOOL_CHANCE = 0.75`, `WOOL_COUNT = 3`, `woolCount(foodId, roll)`). `SpecialCatEntity.mobInteract` rolls once after each successful feed (calm or hostile) and drops one stack of 3 white wool. Test hook: `public static DoubleSupplier feedingRollOverride` (null in play; public because the gametest is in another package).
3. Wildcard: new `logic/WildcardPrize` (`WILDCARD_CHANCE = 0.02`, `isWildcard(roll)`, `pick(size, roll)` clamped). `SleepPrizeHandler.createPrize(level, bond, wildcardRoll)`, `stackOf(level, item)`, `allItems()`, `pool()` public. Pool path (PrizeRoller with bond) unchanged; hostile cats still get nothing (check happens before createPrize). Items that normally need components (potions, tipped arrows, maps, banners patterns, spawn eggs for nothing special, etc.) are given with default components only; that is by design.
4. Guide book: feeding page lists tropical fish; new WOOL page ("gives 3 wool 75% of the time: enough for a bed with planks"); sleep page adds "small 2% chance of any item in the game". 12 pages (test limit 8-12), all pages <= 256 chars and <= 14 lines (enforced by GuideBookTest).
5. Docs: spec (tree, sleep prize, feeding) and plan global constraints (tree, hunger, sleep prize) updated.

## Files changed
- src/main/java/com/thecat/event/StarterKitHandler.java
- src/main/java/com/thecat/logic/StarterLayout.java
- src/main/java/com/thecat/entity/SpecialCatEntity.java
- src/main/java/com/thecat/event/SleepPrizeHandler.java
- src/main/java/com/thecat/logic/GuideBook.java
- src/main/java/com/thecat/logic/FeedingRewards.java (new)
- src/main/java/com/thecat/logic/WildcardPrize.java (new)
- src/main/resources/data/thecat/food_tiers.json
- src/test/java/com/thecat/logic/{StarterTreeTest, GuideBookTest, DataFilesTest}.java
- src/test/java/com/thecat/logic/{FeedingRewardsTest, WildcardPrizeTest}.java (new)
- src/gametest/java/com/thecat/{StarterGameTest, CatGameTest}.java
- docs/superpowers/specs/2026-11-05-the-cat-design.md, docs/superpowers/plans/2026-11-05-the-cat.md

## Tests removed
- `StarterTreeTest.treeBoxInsideIslandAndClearOfDogPenPlayerCatChest` (only tested the removed tree box helper/constants). The gametest still checks every real log/leaf lies inside the island and off the dog pen/player/cat/chest.

## Registry sweep
- 1657 items swept (registry 1658 entries including air); 0 could not become a stack.

## Test results
`JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks` -> BUILD SUCCESSFUL; 66 unit tests, 0 failures (59 - 1 removed + 4 FeedingRewardsTest + 4 WildcardPrizeTest); 22/22 gametests passed (20 + tropicalFishDropsThreeWhiteWool + sleepPrizeWildcardCoversWholeRegistry).

## Not verifiable without a client
- Visual: wool toss arc and pickup feel, guide book page layout on screen, leaves visibly decaying over time after cutting the trunk (gametest checks only that leaves are not persistent; random-tick decay itself is vanilla behaviour, not observed).
- Real sleep-through-night flow with a wildcard drop by the bed (handler path tested via createPrize; the event wiring is unchanged).
- How odd technical items (e.g. debug stick, command blocks, light, structure void) behave once in a survival player's hands.
