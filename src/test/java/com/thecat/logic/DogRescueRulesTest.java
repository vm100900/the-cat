package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DogRescueRulesTest {
    @Test void belowWorldUsesMinYMinusEight() {
        assertFalse(DogRescueRules.belowWorld(-72.0, -64));
        assertTrue(DogRescueRules.belowWorld(-72.01, -64));
        assertTrue(DogRescueRules.belowWorld(-9.0, 0));
        assertFalse(DogRescueRules.belowWorld(-8.0, 0));
    }
    @Test void rescueNeedsCooldownOverAndFallOrStuck() {
        assertTrue(DogRescueRules.shouldRescue(0, -100, -64, false));
        assertTrue(DogRescueRules.shouldRescue(0, 70, -64, true));
        assertFalse(DogRescueRules.shouldRescue(0, 70, -64, false));
        assertFalse(DogRescueRules.shouldRescue(1, -100, -64, true));
        assertEquals(100, DogRescueRules.RESCUE_COOLDOWN);
    }
}
