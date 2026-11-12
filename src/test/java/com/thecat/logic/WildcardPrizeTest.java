package com.thecat.logic;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class WildcardPrizeTest {
    @Test void boundary() {
        assertEquals(0.02, WildcardPrize.WILDCARD_CHANCE);
        assertTrue(WildcardPrize.isWildcard(0.0));
        assertTrue(WildcardPrize.isWildcard(0.0199));
        assertFalse(WildcardPrize.isWildcard(0.02));
        assertFalse(WildcardPrize.isWildcard(0.5));
    }

    @Test void hitRateAboutTwoPercent() {
        Random rnd = new Random(7);
        int n = 200_000, hits = 0;
        for (int i = 0; i < n; i++) if (WildcardPrize.isWildcard(rnd.nextDouble())) hits++;
        assertEquals(0.02, hits / (double) n, 0.002);
    }

    @Test void neverOutOfBounds() {
        for (double r : new double[]{0.0, 0.5, 0.9999999999, Math.nextDown(1.0), 1.0, -0.1, 1.5}) {
            assertEquals(0, WildcardPrize.pick(1, r));
            int i = WildcardPrize.pick(1_500, r);
            assertTrue(i >= 0 && i < 1_500, "index " + i);
            int j = WildcardPrize.pick(Integer.MAX_VALUE, r);
            assertTrue(j >= 0 && j < Integer.MAX_VALUE, "index " + j);
        }
        assertEquals(1_499, WildcardPrize.pick(1_500, Math.nextDown(1.0)));
        assertThrows(IllegalArgumentException.class, () -> WildcardPrize.pick(0, 0.5));
    }

    @Test void picksCoverWholeRangeUniformly() {
        int size = 50, n = 200_000;
        int[] counts = new int[size];
        Random rnd = new Random(1234);
        for (int i = 0; i < n; i++) counts[WildcardPrize.pick(size, rnd.nextDouble())]++;
        double expected = n / (double) size;
        for (int k = 0; k < size; k++) {
            assertTrue(counts[k] > 0, "index " + k + " never picked");
            assertEquals(expected, counts[k], expected * 0.1, "index " + k);
        }
    }
}
