package com.thecat.logic;

import com.thecat.logic.BondLogic.FoodTier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HungerBarTest {
    @Test void startsFull() { assertEquals(20, HungerBar.State.full().hunger()); }
    @Test void drainsOnePointPerInterval() {
        var s = HungerBar.State.full();
        for (int i = 0; i < HungerBar.DRAIN_TICKS; i++) s = s.tick().next();
        assertEquals(19, s.hunger());
    }
    @Test void starvesWhenEmptyAndHurtsEveryInterval() {
        var s = new HungerBar.State(0, 0, 0);
        float total = 0;
        for (int i = 0; i < HungerBar.STARVE_TICKS * 3; i++) {
            var r = s.tick(); s = r.next(); total += r.damage();
        }
        assertEquals(3 * HungerBar.STARVE_DAMAGE, total);
        assertTrue(s.starving());
    }
    @Test void feedingAtZeroStopsDamageImmediately() {
        var s = new HungerBar.State(0, 0, HungerBar.STARVE_TICKS - 1).feed(4);
        assertFalse(s.starving());
        assertEquals(0f, s.tick().damage());
    }
    @Test void feedCapsAtMax() { assertEquals(20, HungerBar.State.full().feed(8).hunger()); }
    @Test void premiumFeedsMoreThanOrdinary() {
        assertEquals(4, HungerBar.feedAmount(FoodTier.ORDINARY));
        assertEquals(8, HungerBar.feedAmount(FoodTier.PREMIUM));
    }
}
