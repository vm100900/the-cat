package com.thecat.logic;

import com.thecat.logic.PrizeRoller.PrizeEntry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrizeRollerTest {
    static final List<PrizeEntry> POOL = List.of(
        new PrizeEntry("minecraft:string", 100, 0),
        new PrizeEntry("minecraft:gold_ingot", 30, 1),
        new PrizeEntry("minecraft:diamond", 10, 2),
        new PrizeEntry("minecraft:netherite_scrap", 4, 3));

    @Test void countIsCarriedAndDoesNotChangeWeights() {
        var wool = new PrizeEntry("minecraft:white_wool", 250, 0, 3);
        assertEquals(3, wool.count());
        assertEquals(1, new PrizeEntry("minecraft:string", 100, 0).count());
        var one = new PrizeEntry("minecraft:white_wool", 250, 0, 1);
        assertEquals(PrizeRoller.weight(one, 7), PrizeRoller.weight(wool, 7));
        var pool = List.of(new PrizeEntry("minecraft:string", 100, 0), wool);
        assertEquals(wool, PrizeRoller.roll(pool, 0, new java.util.Random() { @Override public double nextDouble() { return 0.99; } }));
        assertEquals(3, PrizeRoller.roll(pool, 0, new java.util.Random() { @Override public double nextDouble() { return 0.99; } }).count());
    }

    @Test void higherTiersRequireMinimumBond() {
        assertEquals(0, PrizeRoller.minBondForTier(0));
        assertEquals(10, PrizeRoller.minBondForTier(1));
        assertEquals(30, PrizeRoller.minBondForTier(2));
        assertEquals(80, PrizeRoller.minBondForTier(3));

        var rng = new java.util.Random(1);
        for (int i = 0; i < 2000; i++) {
            assertEquals("minecraft:string", PrizeRoller.roll(POOL, 0, rng).itemId());
            assertTrue(PrizeRoller.roll(POOL, 9, rng).tier() == 0);
            assertTrue(PrizeRoller.roll(POOL, 29, rng).tier() <= 1);
            assertTrue(PrizeRoller.roll(POOL, 79, rng).tier() <= 2);
        }
        assertEquals(0L, PrizeRoller.weight(POOL.get(1), 9));
        assertTrue(PrizeRoller.weight(POOL.get(1), 10) > 0);
        assertEquals(0L, PrizeRoller.weight(POOL.get(2), 29));
        assertTrue(PrizeRoller.weight(POOL.get(2), 30) > 0);
        assertEquals(0L, PrizeRoller.weight(POOL.get(3), 79));
        assertTrue(PrizeRoller.weight(POOL.get(3), 80) > 0);
    }

    @Test void highBondRollsRareMoreOften() {
        int mid = 0, high = 0;
        var r1 = new java.util.Random(7);
        var r2 = new java.util.Random(7);
        for (int i = 0; i < 20000; i++) {
            if (PrizeRoller.roll(POOL, 30, r1).tier() >= 2) mid++;
            if (PrizeRoller.roll(POOL, 120, r2).tier() >= 2) high++;
        }
        assertTrue(high > mid, "high=" + high + " mid=" + mid);
    }
}
