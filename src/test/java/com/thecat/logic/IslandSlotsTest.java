package com.thecat.logic;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class IslandSlotsTest {
    private static final int P = IslandSlots.ISLAND_SPACING;

    @Test void constants() {
        assertEquals(64, IslandSlots.ISLAND_SPACING);
        assertEquals(StarterLayout.ISLAND, IslandSlots.ISLAND_WIDTH);
        assertEquals(39, IslandSlots.ISLAND_GAP);
        assertTrue(IslandSlots.pitchSeparatesBoxes());
    }

    @Test void slotZeroIsTheBase() {
        assertArrayEquals(new int[]{0, 0}, IslandSlots.offset(0));
        assertEquals(0, IslandSlots.slotAt(0, 0));
    }

    @Test void firstEightSurroundSlotZeroAtOnePitch() {
        Set<String> seen = new HashSet<>();
        for (int s = 1; s <= 8; s++) {
            int[] o = IslandSlots.offset(s);
            assertEquals(P, Math.max(Math.abs(o[0]), Math.abs(o[1])), "slot " + s);
            seen.add(o[0] + "," + o[1]);
        }
        assertEquals(8, seen.size(), "all 8 neighbours including diagonals");
        assertTrue(seen.contains(P + "," + P) && seen.contains(-P + "," + -P) && seen.contains(P + "," + -P) && seen.contains(-P + "," + P));
    }

    @Test void uniqueAdjacentAndInverse() {
        Set<String> seen = new HashSet<>();
        int[] prev = null;
        for (int s = 0; s < 200; s++) {
            int[] o = IslandSlots.offset(s);
            assertTrue(seen.add(o[0] + "," + o[1]), "duplicate offset at slot " + s);
            assertEquals(s, IslandSlots.slotAt(o[0], o[1]), "inverse of slot " + s);
            if (prev != null)
                assertEquals(P, Math.abs(o[0] - prev[0]) + Math.abs(o[1] - prev[1]), "slot " + s + " not edge-adjacent to " + (s - 1));
            prev = o;
        }
        assertEquals(-1, IslandSlots.slotAt(1, 0));
        assertEquals(-1, IslandSlots.slotAt(0, P / 2));
    }

    @Test void minimumDistanceIsThePitchAndBoxesNeverOverlap() {
        double min = Double.MAX_VALUE;
        for (int a = 0; a < 200; a++)
            for (int b = a + 1; b < 200; b++) {
                int[] x = IslandSlots.offset(a), y = IslandSlots.offset(b);
                min = Math.min(min, Math.hypot(x[0] - y[0], x[1] - y[1]));
                assertFalse(IslandSlots.boxesOverlap(x[0], x[1], y[0], y[1]), a + " vs " + b);
            }
        assertEquals(P, min, 1e-9);
    }

    @Test void overlap() {
        assertTrue(IslandSlots.boxesOverlap(0, 0, 24, 24));
        assertFalse(IslandSlots.boxesOverlap(0, 0, 25, 0));
    }

    @Test void respawnDecision() {
        assertFalse(IslandRespawn.moveToOwnIsland(false, true, false, true), "no island: untouched");
        assertTrue(IslandRespawn.moveToOwnIsland(true, true, false, false), "void landing (unsafe)");
        assertFalse(IslandRespawn.moveToOwnIsland(true, false, true, true), "on own island");
        assertTrue(IslandRespawn.moveToOwnIsland(true, false, false, true), "fell back to the world spawn");
        assertFalse(IslandRespawn.moveToOwnIsland(true, false, false, false), "bed elsewhere");
    }
}
