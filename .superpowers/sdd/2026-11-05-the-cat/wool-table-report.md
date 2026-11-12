# Wool table report
Wool moved from tropical fish feeding to the sleep prize pool.

Files changed: SpecialCatEntity (roll, hook, WOOL_CHANCE path removed), PrizeRoller (PrizeEntry gains count, 3-arg constructor kept = count 1), SleepPrizeHandler (reads optional `count` 1..64, caps at max stack size, new createPrize overload with test-only pool roll), prize_pool.json (wool entry, last), GuideBook (WOOL_COUNT constant, new wool page text), GuideBookTest, PrizeRollerTest, DataFilesTest, CatGameTest, spec and plan docs.
Deleted: FeedingRewards.java, FeedingRewardsTest.java (tested only the removed 75% roll), gametest tropicalFishDropsThreeWhiteWool (relied on feedingRollOverride and asserted wool). Replaced by tropicalFishIsOrdinaryFoodWithoutWool (20 feedings: +4, no bond, no wool). The GuideBook assertion on "75% of the time" was replaced, not weakened.
Added: sleepPrizeWoolEntryGivesThreeWhiteWool gametest, wool share unit test (0.4..0.6), PrizeRoller count test, DataFilesTest count checks.
Wool share at bond 0: 250/509 = 49.1% (it drops with bond since other tiers grow).
Results: `./gradlew build --rerun-tasks` BUILD SUCCESSFUL; 23 gametests pass; unit tests below.
Not verifiable without a client: real sleep-wake drop in a bed, the book text on screen. Unknown item id failing at startup is unchanged code path (registry lookup throws), not newly exercised.
Unit tests: 75 pass, 0 fail (baseline 77; FeedingRewardsTest removed, 2 added). Gametests: 23 pass (baseline 22: one replaced, one added).
