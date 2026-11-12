package com.thecat.logic;

import com.thecat.logic.PrizeRoller.PrizeEntry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrizeRollerTest {
    static final List<PrizeEntry> POOL = List.of(
        new PrizeEntry("minecraft:string", 100, 0),
        new PrizeEntry("minecraft:diamond", 5, 2));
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
    @Test void samePoolAlwaysUsed() {
        var rng = new java.util.Random(1);
        for (int i = 0; i < 1000; i++)
            assertTrue(POOL.contains(PrizeRoller.roll(POOL, 50, rng)));
    }
    @Test void highBondRollsRareMoreOften() {
        int low = 0, high = 0;
        var r1 = new java.util.Random(7); var r2 = new java.util.Random(7);
        for (int i = 0; i < 20000; i++) {
            if (PrizeRoller.roll(POOL, 0, r1).tier() == 2) low++;
            if (PrizeRoller.roll(POOL, 50, r2).tier() == 2) high++;
        }
        assertTrue(high > low * 5);
    }
}
