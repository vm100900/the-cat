package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IslandSlotBookTest {
    @Test void allocationSavesTheBaseOnceAndKeepsSlots() {
        IslandSlotBook b = new IslandSlotBook();
        IslandSlotBook.Entry a = b.allocate("a", 100, 64, -50);
        assertEquals(new IslandSlotBook.Entry(0, 100, 64, -50), a);
        IslandSlotBook.Entry c = b.allocate("c", 9999, 0, 9999); // a moved world spawn is ignored
        int[] o = IslandSlots.offset(1);
        assertEquals(new IslandSlotBook.Entry(1, 100 + o[0], 64, -50 + o[1]), c);
        assertSame(a, b.allocate("a", 0, 0, 0), "rejoin keeps the slot");
        assertEquals(2, b.nextSlot());
        assertEquals(100, b.baseX());
    }

    @Test void freedSlotsAreNotReused() {
        IslandSlotBook b = new IslandSlotBook();
        b.allocate("a", 0, 64, 0);
        b.allocate("b", 0, 64, 0);
        assertTrue(b.remove("a"));
        assertEquals(2, b.allocate("c", 0, 64, 0).slot());
    }

    @Test void roundTrip() {
        IslandSlotBook b = new IslandSlotBook();
        for (int i = 0; i < 12; i++) b.allocate("00000000-0000-0000-0000-00000000000" + Integer.toHexString(i), -3, 70, 5);
        IslandSlotBook.Entry g = b.get("00000000-0000-0000-0000-000000000003");
        b.setOrigin("00000000-0000-0000-0000-000000000003", g.x() + 4, 71, g.z() - 2);
        IslandSlotBook p = IslandSlotBook.parse(b.serialize());
        assertEquals(b, p);
        assertEquals(b.nextSlot(), p.nextSlot());
        assertEquals(new IslandSlotBook.Entry(3, g.x() + 4, 71, g.z() - 2),
            p.get("00000000-0000-0000-0000-000000000003"));
        assertEquals(new IslandSlotBook(), IslandSlotBook.parse(null));
        assertEquals(new IslandSlotBook(), IslandSlotBook.parse(new IslandSlotBook().serialize()));
        assertThrows(IllegalArgumentException.class, () -> IslandSlotBook.parse("v=1;p=x:1"));
    }

    @Test void parseNeverHandsOutATakenSlot() {
        IslandSlotBook p = IslandSlotBook.parse("v=1;base=0,64,0;next=0;p=a:5:0,64,0");
        assertEquals(6, p.nextSlot());
    }

    @Test void overlapIsRejected() {
        IslandSlotBook b = new IslandSlotBook();
        b.allocate("a", 0, 64, 0);
        b.allocate("b", 0, 64, 0);
        IslandSlotBook.Entry e = b.get("b");
        assertThrows(IllegalStateException.class, () -> b.setOrigin("b", 10, 64, 0));
        assertEquals(e, b.get("b"), "rejected move leaves the entry");
        assertEquals(new IslandSlotBook.Entry(e.slot(), e.x(), 64, e.z()), b.setOrigin("b", e.x(), 64, e.z()),
            "the void layout's fixed height is stored at the grid point");
    }

    @Test void legacyAdoptionTakesASlotAtTheOldOrigin() {
        IslandSlotBook b = new IslandSlotBook();
        IslandSlotBook.Entry old = b.adoptLegacy("old", 3, 64, 4, 3, 64, 4);
        assertEquals(new IslandSlotBook.Entry(0, 3, 64, 4), old);
        assertEquals(1, b.allocate("new", 0, 0, 0).slot());
        assertEquals(3 + IslandSlots.offset(1)[0], b.get("new").x());
    }
}
