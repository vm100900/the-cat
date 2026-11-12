package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ChewMemoryTest {
    private static final String DIRT = "minecraft:dirt", STONE = "minecraft:stone";

    @Test void progressIsKeptPerPositionWhileTheBlockIsUnchanged() {
        ChewMemory m = new ChewMemory();
        for (int i = 0; i < 150; i++) m.advance(1L, DIRT);
        for (int i = 0; i < 70; i++) m.advance(2L, STONE); // switched target
        assertEquals(150, m.progress(1L, DIRT), "progress on the first block lost when switching");
        assertEquals(151, m.advance(1L, DIRT), "resumes where it stopped");
        assertEquals(70, m.progress(2L, STONE));
    }

    @Test void aDifferentBlockAtThePositionStartsFromZero() {
        ChewMemory m = new ChewMemory();
        for (int i = 0; i < 99; i++) m.advance(5L, DIRT);
        assertEquals(0, m.progress(5L, STONE), "progress reported for a changed block");
        assertEquals(1, m.advance(5L, STONE), "changed block kept old progress");
        assertEquals(0, m.progress(5L, DIRT));
    }

    @Test void forgetDropsTheEntry() {
        ChewMemory m = new ChewMemory();
        m.advance(3L, DIRT);
        m.forget(3L);
        assertEquals(0, m.size());
        assertEquals(1, m.advance(3L, DIRT));
    }

    @Test void atMostSixteenPositionsOldestEvicted() {
        ChewMemory m = new ChewMemory();
        for (long p = 0; p < ChewMemory.MAX_ENTRIES; p++) m.advance(p, DIRT);
        m.advance(0L, DIRT); // 0 is now the most recent; 1 is the oldest
        m.advance(100L, DIRT);
        assertEquals(ChewMemory.MAX_ENTRIES, m.size());
        assertEquals(0, m.progress(1L), "oldest entry not evicted");
        assertEquals(2, m.progress(0L), "recently chewed entry evicted");
        assertEquals(1, m.progress(100L));
        assertEquals(16, ChewMemory.MAX_ENTRIES);
    }

    @Test void serialiseRoundTripKeepsOrderAndValues() {
        ChewMemory m = new ChewMemory();
        for (int i = 0; i < 42; i++) m.advance(-123456789L, "thecat:dog_pen_dirt");
        m.advance(7L, DIRT);
        ChewMemory r = ChewMemory.parse(m.serialize());
        assertEquals(m.serialize(), r.serialize());
        assertEquals(42, r.progress(-123456789L, "thecat:dog_pen_dirt"));
        assertEquals(0, ChewMemory.parse("").size());
        assertEquals(1, ChewMemory.parse("garbage;1,minecraft:dirt,5;x,y,z").size(), "malformed entries skipped");
    }

    @Test void unknownIdFromOldSavesIsAdopted() {
        ChewMemory m = new ChewMemory();
        m.put(9L, "", 30);
        assertEquals(30, m.progress(9L, DIRT));
        assertEquals(31, m.advance(9L, DIRT));
        assertEquals(DIRT, m.blockId(9L));
        assertNull(m.blockId(10L));
    }
}
