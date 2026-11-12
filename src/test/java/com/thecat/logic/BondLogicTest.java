package com.thecat.logic;

import com.thecat.logic.BondLogic.FoodTier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BondLogicTest {
    @Test void ordinaryFoodGivesNoBond() { assertEquals(0, BondLogic.gain(FoodTier.ORDINARY)); }
    @Test void premiumFoodGivesBond() { assertEquals(1, BondLogic.gain(FoodTier.PREMIUM)); }
}
