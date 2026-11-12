package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatHostilityRulesTest {
    @Test void onlyAHostileCatTreatsItsOwnerAsAnEnemy() {
        assertTrue(CatHostilityRules.ownerIsEnemy(true, true));
        assertFalse(CatHostilityRules.ownerIsEnemy(false, true));
        assertFalse(CatHostilityRules.ownerIsEnemy(true, false));
        assertFalse(CatHostilityRules.ownerIsEnemy(false, false));
    }
    @Test void hostileCatMayNotSit() {
        assertFalse(CatHostilityRules.maySit(true));
        assertTrue(CatHostilityRules.maySit(false));
    }
}
