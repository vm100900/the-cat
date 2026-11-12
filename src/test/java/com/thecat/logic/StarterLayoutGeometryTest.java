package com.thecat.logic;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class StarterLayoutGeometryTest {
    private final StarterLayout l = new StarterLayout(0, 0, 0);

    @Test void constantsDescribe25x10IslandAndDogBlock() {
        assertEquals(4, StarterLayout.DOG_OFFSET_X);
        assertEquals(12, StarterLayout.ISLAND_HALF);
        assertEquals(25, StarterLayout.ISLAND);
        assertEquals(10, StarterLayout.ISLAND_DEPTH);
        assertEquals(3, StarterLayout.DOG_CELL);
    }

    @Test void dogBlockStandsAloneOnTheIsland() {
        assertEquals(4, l.dogMinX());
        assertEquals(0, l.dogMinY());
        assertEquals(-1, l.dogMinZ());
        assertEquals(new StarterLayout.Cell(5, 1, 0), l.dog());
        int n = 0;
        for (int x = -8; x <= 8; x++) for (int y = -2; y <= 9; y++) for (int z = -8; z <= 8; z++)
            if (l.isInDogCell(x, y, z)) {
                n++;
                assertTrue(x >= 4 && x <= 6 && y >= 0 && y <= 2 && Math.abs(z) <= 1);
                assertTrue(l.isInIslandFootprint(x, z));
            }
        assertEquals(27, n);
        assertTrue(l.isGrass(3, 0, 0), "plain grass beside the dog block's -X face");
        assertTrue(l.isGrass(7, 0, 0), "plain grass beside the dog block's +X face");
    }

    @Test void dogChewsOnePenBlockToGetOut() {
        // straight line -X from the dog's hollow: one dog pen dirt (4,1,0), then open air above the grass (3,1,0)
        StarterLayout.Cell d = l.dog();
        int solid = 0, ticks = 0, x = d.x() - 1;
        while (l.isInDogCell(x, d.y(), d.z())) {
            assertTrue(l.isDogPenCell(x, d.y(), d.z()));
            ticks += ChewRules.ticksToBreak(ChewRules.PEN_DIRT_ID);
            solid++; x--;
        }
        assertEquals(1, solid, "one special dog pen dirt block");
        assertTrue(l.isGrass(x, d.y() - 1, d.z()), "outside the pen is open air over grass");
        assertEquals(6000, ticks);
        assertEquals(ChewRules.PEN_DIRT_TICKS, ticks);
        assertEquals(5 * 60 * 20, ticks, "5 minutes");
    }

    @Test void dogPenCellsAre26SolidDogBlockCellsApartFromIsland() {
        List<StarterLayout.Cell> pen = l.dogPenCells();
        assertEquals(26, pen.size());
        Set<StarterLayout.Cell> set = new HashSet<>(pen);
        assertEquals(26, set.size());
        StarterLayout.Cell d = l.dog();
        assertFalse(set.contains(d), "hollow excluded");
        assertTrue(l.isDogHollow(d.x(), d.y(), d.z()));
        assertFalse(l.isDogPenCell(d.x(), d.y(), d.z()));
        Set<StarterLayout.Cell> grass = new HashSet<>(l.grassCells());
        Set<StarterLayout.Cell> body = new HashSet<>(l.dirtBodyCells());
        for (StarterLayout.Cell c : pen) {
            assertTrue(l.isInDogCell(c.x(), c.y(), c.z()));
            assertTrue(l.isDogPenCell(c.x(), c.y(), c.z()));
            assertFalse(l.isGrass(c.x(), c.y(), c.z()), "pen cell overlaps grass " + c);
            assertFalse(l.isDirtBody(c.x(), c.y(), c.z()), "pen cell overlaps dirt body " + c);
            assertFalse(grass.contains(c));
            assertFalse(body.contains(c));
        }
        int n = 0;
        for (int x = -8; x <= 8; x++) for (int y = -2; y <= 9; y++) for (int z = -8; z <= 8; z++) {
            boolean expected = l.isInDogCell(x, y, z) && !(x == d.x() && y == d.y() && z == d.z());
            assertEquals(expected, l.isDogPenCell(x, y, z), x + "," + y + "," + z);
            assertEquals(expected, set.contains(new StarterLayout.Cell(x, y, z)));
            if (expected) n++;
        }
        assertEquals(26, n);
        // shifted origin keeps the same shape
        StarterLayout o = new StarterLayout(100, 64, -50);
        assertEquals(26, o.dogPenCells().size());
        assertFalse(o.dogPenCells().contains(o.dog()));
    }

    @Test void grassIsFull25x25MinusDogFootprint() {
        List<StarterLayout.Cell> grass = l.grassCells();
        assertEquals(616, grass.size());
        assertEquals(StarterLayout.ISLAND * StarterLayout.ISLAND - StarterLayout.DOG_CELL * StarterLayout.DOG_CELL, grass.size());
        Set<StarterLayout.Cell> set = new HashSet<>(grass);
        assertEquals(grass.size(), set.size(), "no duplicate grass cells");
        for (StarterLayout.Cell c : grass) {
            assertEquals(l.sy, c.y());
            assertEquals(l.player().y() - 1, c.y(), "player stands on the grass");
            assertTrue(Math.abs(c.x()) <= 12 && Math.abs(c.z()) <= 12);
            assertFalse(l.isInDogCell(c.x(), c.y(), c.z()));
        }
        for (int x = -14; x <= 14; x++) for (int z = -14; z <= 14; z++) {
            boolean expected = Math.abs(x) <= 12 && Math.abs(z) <= 12 && !(x >= 4 && x <= 6 && Math.abs(z) <= 1);
            assertEquals(expected, set.contains(new StarterLayout.Cell(x, 0, z)), x + "," + z);
            assertEquals(expected, l.isGrass(x, 0, z), x + "," + z);
            assertFalse(l.isGrass(x, 1, z), "grass is one layer");
            assertFalse(l.isGrass(x, -1, z), "grass is one layer");
        }
        // the former cube footprint is ordinary grass now
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) assertTrue(l.isGrass(x, 0, z), x + "," + z);
        assertFalse(l.isGrass(13, 0, 0));
        assertFalse(l.isGrass(0, 0, -13));
        for (int i = 7; i <= 12; i++) assertTrue(l.isGrass(i, 0, 0), "+X beyond the dog block");
    }

    @Test void dirtBodyIs10DeepUnderWhole25x25() {
        List<StarterLayout.Cell> body = l.dirtBodyCells();
        assertEquals(6250, body.size());
        assertEquals(StarterLayout.ISLAND * StarterLayout.ISLAND * StarterLayout.ISLAND_DEPTH, body.size());
        Set<StarterLayout.Cell> set = new HashSet<>(body);
        assertEquals(body.size(), set.size(), "no duplicate dirt cells");
        for (StarterLayout.Cell c : body) {
            assertTrue(c.y() <= -1 && c.y() >= -StarterLayout.ISLAND_DEPTH, "depth " + c);
            assertTrue(Math.abs(c.x()) <= StarterLayout.ISLAND_HALF && Math.abs(c.z()) <= StarterLayout.ISLAND_HALF);
            assertTrue(l.isDirtBody(c.x(), c.y(), c.z()));
            assertFalse(l.isInDogCell(c.x(), c.y(), c.z()));
            assertFalse(l.isGrass(c.x(), c.y(), c.z()));
        }
        for (int x = -14; x <= 14; x++) for (int y = -13; y <= 8; y++) for (int z = -14; z <= 14; z++) {
            boolean expected = Math.abs(x) <= 12 && Math.abs(z) <= 12 && y >= -10 && y <= -1;
            assertEquals(expected, l.isDirtBody(x, y, z), x + "," + y + "," + z);
            assertEquals(expected, set.contains(new StarterLayout.Cell(x, y, z)));
        }
        // under the centre and under the dog block too
        assertTrue(set.contains(new StarterLayout.Cell(0, -1, 0)));
        assertTrue(set.contains(new StarterLayout.Cell(5, -1, 0)));
        assertTrue(set.contains(new StarterLayout.Cell(12, -10, -12)));
        // no cell in two lists: grass, dirt body, dog pen
        Set<StarterLayout.Cell> all = new HashSet<>();
        int n = 0;
        for (StarterLayout.Cell c : l.grassCells()) { all.add(c); n++; }
        for (StarterLayout.Cell c : body) { all.add(c); n++; }
        for (StarterLayout.Cell c : l.dogPenCells()) { all.add(c); n++; }
        assertEquals(n, all.size(), "duplicate cell across grass, dirt body and dog pen lists");
        assertEquals(616 + 6250 + 26, all.size());
    }

    @Test void islandDepthClampsAtDimensionMinY() {
        StarterLayout o = new StarterLayout(5, -60, 7);
        assertEquals(StarterLayout.ISLAND_DEPTH, o.islandDepthAbove(-64 - 10));
        assertEquals(StarterLayout.ISLAND_DEPTH, o.islandDepthAbove(-70));
        assertEquals(4, o.islandDepthAbove(-64));
        assertEquals(0, o.islandDepthAbove(-60));
        assertEquals(4 * 625, o.dirtBodyCells(o.islandDepthAbove(-64)).size());
        for (StarterLayout.Cell c : o.dirtBodyCells(o.islandDepthAbove(-64))) assertTrue(c.y() >= -64);
        assertEquals(0, o.dirtBodyCells(-3).size());
        assertEquals(6250, o.dirtBodyCells(99).size());
    }

    @Test void playerCatChestDistinctOnGrassNearCentre() {
        StarterLayout.Cell p = l.player(), c = l.cat(), ch = l.chest();
        assertEquals(new StarterLayout.Cell(0, 1, 0), p, "player at the centre");
        assertEquals(new StarterLayout.Cell(-1, 1, 1), c);
        assertEquals(new StarterLayout.Cell(1, 1, -1), ch);
        assertEquals(3, new HashSet<>(List.of(p, c, ch)).size());
        for (StarterLayout.Cell x : List.of(p, c, ch)) {
            assertEquals(l.sy + 1, x.y(), "standing on the grass");
            assertTrue(l.isGrass(x.x(), x.y() - 1, x.z()), "grass below " + x);
            assertTrue(l.isInIslandFootprint(x.x(), x.z()));
            assertFalse(l.isInDogCell(x.x(), x.y(), x.z()), "overlaps the dog block " + x);
            assertFalse(l.isInDogCell(x.x(), x.y() + 1, x.z()), "head in the dog block " + x);
            assertFalse(x.equals(l.dog()));
        }
    }
}
