package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DamageRulesTest {
    @Test void calmOnlyDogAndStarvationCount() {
        assertTrue(DamageRules.allows(DamageRules.Kind.DOG, false));
        assertTrue(DamageRules.allows(DamageRules.Kind.STARVATION, false));
        assertFalse(DamageRules.allows(DamageRules.Kind.OTHER, false));
    }
    @Test void hostileTakesEverythingExceptVoid() {
        assertTrue(DamageRules.allows(DamageRules.Kind.OTHER, true));
        assertTrue(DamageRules.allows(DamageRules.Kind.DOG, true));
        assertFalse(DamageRules.allows(DamageRules.Kind.VOID, true));
        assertFalse(DamageRules.allows(DamageRules.Kind.VOID, false));
    }
}
