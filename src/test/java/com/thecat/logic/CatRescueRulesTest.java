package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatRescueRulesTest {
    @Test void belowWorldUsesMargin() {
        assertFalse(CatRescueRules.belowWorld(-72, -64));
        assertTrue(CatRescueRules.belowWorld(-72.01, -64));
        assertFalse(CatRescueRules.belowWorld(70, -64));
    }

    @Test void rescuesOnlyBelowWorldOrStuck() {
        assertTrue(CatRescueRules.shouldRescue(0, -100, -64, false));
        assertTrue(CatRescueRules.shouldRescue(0, 70, -64, true));
        assertFalse(CatRescueRules.shouldRescue(0, 70, -64, false), "a cat on solid ground is never moved");
    }

    @Test void cooldownBlocksRescue() {
        assertFalse(CatRescueRules.shouldRescue(1, -100, -64, true));
        assertTrue(CatRescueRules.shouldRescue(-1, -100, -64, false));
        assertEquals(100, CatRescueRules.RESCUE_COOLDOWN);
    }

    @Test void landingPrefersTheLayoutCatCell() {
        StarterLayout l = StarterLayout.fromSpawnCell(10, 66, -4);
        int[] first = CatRescueRules.LANDING_OFFSETS.get(0);
        assertEquals(l.cat().x(), l.player().x() + first[0]);
        assertEquals(l.cat().z(), l.player().z() + first[1]);
        assertEquals(l.cat().y(), l.player().y());
        for (int[] o : CatRescueRules.LANDING_OFFSETS) {
            assertFalse(l.player().x() + o[0] == l.chest().x() && l.player().z() + o[1] == l.chest().z(), "chest cell offered");
        }
        assertArrayEquals(new int[] {0, 0}, CatRescueRules.LANDING_OFFSETS.get(CatRescueRules.LANDING_OFFSETS.size() - 1));
    }

    @Test void pickLandingTakesFirstSafeOrFallsBackToStandingCell() {
        assertEquals(0, CatRescueRules.pickLanding(i -> true));
        assertEquals(2, CatRescueRules.pickLanding(i -> i >= 2));
        assertEquals(CatRescueRules.LANDING_OFFSETS.size() - 1, CatRescueRules.pickLanding(i -> false));
    }
}
