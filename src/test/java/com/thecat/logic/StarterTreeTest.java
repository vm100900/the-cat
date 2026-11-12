package com.thecat.logic;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class StarterTreeTest {
    private final StarterLayout l = new StarterLayout(100, 64, -50);

    @Test void trunkStandsOnIslandGrassAtFixedOffset() {
        assertEquals(l.sx - 7, l.treeX());
        assertEquals(l.sz - 3, l.treeZ());
        assertTrue(l.isGrass(l.treeX(), l.sy, l.treeZ()), "trunk stands on grass");
        assertEquals(8, StarterLayout.TREE_ATTEMPTS);
    }

    @Test void treeSeedsAreDeterministicAndDistinct() {
        long[] a = l.treeSeeds(12345L), b = new StarterLayout(100, 64, -50).treeSeeds(12345L);
        assertEquals(StarterLayout.TREE_ATTEMPTS, a.length);
        assertArrayEquals(a, b);
        Set<Long> s = new HashSet<>();
        for (long v : a) s.add(v);
        assertEquals(a.length, s.size(), "seeds must be distinct");
    }

    @Test void treeSeedsDependOnWorldSeedAndOrigin() {
        long[] a = l.treeSeeds(12345L);
        assertFalse(Arrays.equals(a, l.treeSeeds(12346L)));
        assertFalse(Arrays.equals(a, new StarterLayout(101, 64, -50).treeSeeds(12345L)));
        assertFalse(Arrays.equals(a, new StarterLayout(100, 65, -50).treeSeeds(12345L)));
        assertFalse(Arrays.equals(a, new StarterLayout(100, 64, -49).treeSeeds(12345L)));
    }

    @Test void resetCountChangesTheSeedsAndZeroKeepsTheFirstBuild() {
        assertArrayEquals(l.treeSeeds(12345L), l.treeSeeds(12345L, 0));
        Set<Long> all = new HashSet<>();
        for (int r = 0; r < 6; r++) {
            long[] seeds = l.treeSeeds(12345L, r);
            assertArrayEquals(seeds, l.treeSeeds(12345L, r), "deterministic for reset " + r);
            for (long v : seeds) assertTrue(all.add(v), "seed repeated across resets at reset " + r);
        }
    }

    @Test void clearBoxCoversTheWholeIslandAndTree() {
        assertEquals(24, StarterLayout.TREE_CLEARANCE_HEIGHT);
        assertEquals(l.sy - StarterLayout.ISLAND_DEPTH, l.clearMinY());
        assertEquals(l.sy + 24, l.clearMaxY());
        for (StarterLayout.Cell c : l.grassCells()) assertTrue(l.isInClearBox(c.x(), c.y(), c.z()));
        for (StarterLayout.Cell c : l.dirtBodyCells()) assertTrue(l.isInClearBox(c.x(), c.y(), c.z()));
        for (StarterLayout.Cell c : l.dogPenCells()) assertTrue(l.isInClearBox(c.x(), c.y(), c.z()));
        for (StarterLayout.Cell c : List.of(l.chest(), l.cat(), l.dog(), l.player())) assertTrue(l.isInClearBox(c.x(), c.y(), c.z()));
        // any vanilla spruce: foliage radius <= 3 around the trunk, height well under 20
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++)
                for (int y = l.sy + 1; y <= l.sy + 20; y++)
                    assertTrue(l.isInClearBox(l.treeX() + dx, y, l.treeZ() + dz));
        assertFalse(l.isInClearBox(l.sx, l.clearMinY() - 1, l.sz));
        assertFalse(l.isInClearBox(l.sx, l.clearMaxY() + 1, l.sz));
        assertFalse(l.isInClearBox(l.sx + StarterLayout.ISLAND_HALF + 1, l.sy, l.sz));
    }
}
