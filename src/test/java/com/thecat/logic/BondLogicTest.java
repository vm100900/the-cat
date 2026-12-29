package com.thecat.logic;

import com.thecat.logic.BondLogic.FoodTier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BondLogicTest {
    @Test void foodTiersHaveRankedBondGains() {
        assertEquals(1, BondLogic.gain(FoodTier.RAW_FISH));
        assertEquals(2, BondLogic.gain(FoodTier.COOKED_FISH));
        assertEquals(4, BondLogic.gain(FoodTier.GOLDEN_CARROT));
        assertEquals(8, BondLogic.gain(FoodTier.GOLDEN_APPLE));
        assertEquals(16, BondLogic.gain(FoodTier.ENCHANTED_APPLE));
    }

    @Test void dailyCapPreventsSpammingLowTierFood() {
        long day = 5L;
        var first = BondLogic.gainForDay(FoodTier.RAW_FISH, day, Long.MIN_VALUE, 0);
        assertEquals(1, first.delta());
        assertEquals(1, first.gainedToday());
        assertEquals(day, first.bondDay());

        var spamFish = BondLogic.gainForDay(FoodTier.RAW_FISH, day, first.bondDay(), first.gainedToday());
        assertEquals(0, spamFish.delta());
        assertEquals(1, spamFish.gainedToday());

        // Upgrading to better food on the same day only grants the difference up to that food's cap.
        var upgradeCooked = BondLogic.gainForDay(FoodTier.COOKED_FISH, day, spamFish.bondDay(), spamFish.gainedToday());
        assertEquals(1, upgradeCooked.delta());
        assertEquals(2, upgradeCooked.gainedToday());

        var upgradeCarrot = BondLogic.gainForDay(FoodTier.GOLDEN_CARROT, day, upgradeCooked.bondDay(), upgradeCooked.gainedToday());
        assertEquals(2, upgradeCarrot.delta());
        assertEquals(4, upgradeCarrot.gainedToday());

        // Lower tier after higher tier grants 0 and keeps the higher cap used today.
        var downgradeFish = BondLogic.gainForDay(FoodTier.RAW_FISH, day, upgradeCarrot.bondDay(), upgradeCarrot.gainedToday());
        assertEquals(0, downgradeFish.delta());
        assertEquals(4, downgradeFish.gainedToday());
    }

    @Test void nextDayResetsDailyCapWhileBackwardsTimeDoesNot() {
        var nextDay = BondLogic.gainForDay(FoodTier.GOLDEN_APPLE, 6L, 5L, 16);
        assertEquals(8, nextDay.delta());
        assertEquals(8, nextDay.gainedToday());
        assertEquals(6L, nextDay.bondDay());

        // Moving day backwards (/time set) does not reset today's progress.
        var back = BondLogic.gainForDay(FoodTier.GOLDEN_APPLE, 4L, 6L, 8);
        assertEquals(0, back.delta());
        assertEquals(8, back.gainedToday());
        assertEquals(4L, back.bondDay());
    }
}
