package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StarterLayoutVoidTest {
    @Test void voidLayoutFloatsAtFixedHeightOverSpawnColumn() {
        StarterLayout l = StarterLayout.voidLayout(7, -3, -64, 320);
        assertEquals(StarterLayout.VOID_FLOOR_Y, l.sy);
        assertEquals(new StarterLayout.Cell(7, 65, -3), l.player());
        assertTrue(l.isGrass(7, 64, -3), "spawn cell stands on the island grass");
        assertTrue(l.isGrass(l.cat().x(), l.cat().y() - 1, l.cat().z()));
        assertTrue(l.isGrass(l.chest().x(), l.chest().y() - 1, l.chest().z()));
        assertEquals(7 + StarterLayout.DOG_OFFSET_X, l.dogMinX());
    }

    @Test void voidLayoutClampsIntoShortDimensions() {
        assertEquals(1, StarterLayout.voidLayout(0, 0, 0, 3).sy, "min clamp wins in a tiny world");
        assertEquals(40 - StarterLayout.HEADROOM, StarterLayout.voidLayout(0, 0, 0, 40).sy);
        assertEquals(101, StarterLayout.voidLayout(0, 0, 100, 400).sy);
    }

    @Test void landingOverVoidIsUnsafe() {
        assertTrue(StarterLayout.isUnsafeLanding(false));
        StarterLayout l = StarterLayout.fromSpawnCell(0, 65, 0);
        assertFalse(l.isInIslandFootprint(13, 0), "beyond the island edge");
        assertFalse(l.isDirtBody(13, 63, 0));
        assertFalse(l.isGrass(13, 64, 0), "nothing under a landing past the edge, so it is unsafe");
        assertTrue(StarterLayout.isUnsafeLanding(l.isGrass(13, 64, 0)));
    }

    @Test void landingOnIslandGrassIsSafe() {
        StarterLayout l = StarterLayout.fromSpawnCell(0, 65, 0);
        assertEquals(64, l.sy);
        assertEquals(new StarterLayout.Cell(0, 65, 0), l.player(), "spawn is the standing cell");
        for (int[] f : new int[][]{{0, 0}, {-6, 0}, {-12, 12}, {12, -12}, {2, 2}}) {
            assertTrue(l.isGrass(f[0], 64, f[1]), "island grass under " + f[0] + "," + f[1]);
            assertFalse(StarterLayout.isUnsafeLanding(l.isGrass(f[0], 64, f[1])), "standing on the island");
        }
    }

    @Test void bedOnSolidGroundElsewhereIsLeftAlone() {
        assertFalse(StarterLayout.isUnsafeLanding(true), "bed on solid ground off the island");
    }
}
