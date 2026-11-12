package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CatAuraTest {
    @Test void hostileBeatsStarvingBeatsCalm() {
        assertEquals(CatAura.Kind.CALM, CatAura.choose(false, false));
        assertEquals(CatAura.Kind.STARVING, CatAura.choose(false, true));
        assertEquals(CatAura.Kind.HOSTILE, CatAura.choose(true, false));
        assertEquals(CatAura.Kind.HOSTILE, CatAura.choose(true, true));
    }

    @Test void auraIsCheap() {
        assertEquals(10, CatAura.INTERVAL_TICKS);
        assertTrue(CatAura.COUNT > 0 && CatAura.COUNT <= 5);
    }
}
