package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HungerLogicTest {
    @Test void fedYesterdayStaysCalm() {
        assertEquals(-1, HungerLogic.onDayStart(5, 4, -1, 0.0));
        assertFalse(HungerLogic.isHostile(5, 4, -1));
    }
    @Test void unfedLowRollBecomesHostileUntilFollowingDay() {
        long until = HungerLogic.onDayStart(5, 3, -1, 0.54);   // missed day 4, roll under 0.55
        assertEquals(6, until);
        assertTrue(HungerLogic.isHostile(5, 3, until));
        assertFalse(HungerLogic.isHostile(6, 3, until));
    }
    @Test void unfedHighRollStaysCalm() {
        assertEquals(-1, HungerLogic.onDayStart(5, 3, -1, 0.55));
        assertFalse(HungerLogic.isHostile(5, 3, -1));
    }
    @Test void unfedHostileRateIsAboutFiftyFivePercent() {
        var rng = new java.util.Random(3);
        int hostile = 0;
        for (int i = 0; i < 20000; i++)
            if (HungerLogic.onDayStart(5, 3, -1, rng.nextDouble()) > 5) hostile++;
        assertEquals(0.55, hostile / 20000.0, 0.02);
    }
    @Test void hostileCatGivesNoPrize() { assertFalse(HungerLogic.canGivePrize(true)); }
}
