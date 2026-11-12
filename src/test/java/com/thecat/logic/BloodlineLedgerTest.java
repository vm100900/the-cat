package com.thecat.logic;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BloodlineLedgerTest {
    @Test void freshLedgerIsAliveArmedAndNotExtinct() {
        BloodlineLedger l = BloodlineLedger.forIsland(1, 64, -3, true);
        assertTrue(l.specialAlive());
        assertTrue(l.bloodline().isEmpty());
        assertFalse(l.isExtinct());
        assertFalse(l.tryFireExtinction());
        assertTrue(l.hasOrigin());
        assertEquals(0, l.resets());
    }

    @Test void deathFlowFiresOnlyWhenTheLastBloodlineCatDies() {
        BloodlineLedger l = BloodlineLedger.forIsland(0, 64, 0, true);
        l.markSpecialDied();
        assertTrue(l.addBloodline("a"));
        assertTrue(l.addBloodline("b"));
        assertFalse(l.isExtinct());
        assertFalse(l.tryFireExtinction());
        assertTrue(l.removeBloodline("a"));
        assertFalse(l.isExtinct());
        assertFalse(l.tryFireExtinction());
        assertTrue(l.removeBloodline("b"));
        assertTrue(l.isExtinct());
        assertTrue(l.tryFireExtinction());
    }

    @Test void duplicateRemovalIsIdempotent() {
        BloodlineLedger l = new BloodlineLedger();
        l.markSpecialDied();
        l.addBloodline("a");
        l.addBloodline("b");
        assertTrue(l.removeBloodline("a"));
        assertFalse(l.removeBloodline("a"));
        assertEquals(Set.of("b"), l.bloodline());
        assertFalse(l.isExtinct());
        assertFalse(l.removeBloodline("unknown"));
        assertFalse(l.removeBloodline(null));
    }

    @Test void duplicateAddAndBadIdsRejected() {
        BloodlineLedger l = new BloodlineLedger();
        assertTrue(l.addBloodline("a"));
        assertFalse(l.addBloodline("a"));
        assertFalse(l.addBloodline(""));
        assertFalse(l.addBloodline(null));
        assertFalse(l.addBloodline("x,y"));
        assertFalse(l.addBloodline("x;y"));
        assertEquals(1, l.bloodline().size());
    }

    @Test void extinctionFiresExactlyOnce() {
        BloodlineLedger l = new BloodlineLedger();
        l.markSpecialDied();
        assertTrue(l.tryFireExtinction());
        for (int i = 0; i < 5; i++) assertFalse(l.tryFireExtinction(), "fired again on call " + i);
        assertTrue(l.extinctionFired());
    }

    @Test void specialDeathWithZeroBloodlineIsExtinctImmediately() {
        BloodlineLedger l = new BloodlineLedger();
        l.markSpecialDied();
        assertTrue(l.isExtinct());
        assertTrue(l.tryFireExtinction());
    }

    @Test void aliveSpecialCatNeverExtinctEvenWithNoBloodline() {
        BloodlineLedger l = new BloodlineLedger();
        l.addBloodline("a");
        l.removeBloodline("a");
        assertFalse(l.isExtinct());
        assertFalse(l.tryFireExtinction());
    }

    @Test void resetRearmsAndCounts() {
        BloodlineLedger l = BloodlineLedger.forIsland(5, 64, 5, true);
        l.markSpecialDied();
        l.addBloodline("stale");
        l.removeBloodline("stale");
        assertTrue(l.tryFireExtinction());
        l.resetAfterRemake();
        assertTrue(l.specialAlive());
        assertTrue(l.bloodline().isEmpty());
        assertFalse(l.extinctionFired());
        assertEquals(1, l.resets());
        assertFalse(l.tryFireExtinction());
        // the second generation dies out too: fires once more
        l.markSpecialDied();
        l.addBloodline("c");
        l.removeBloodline("c");
        assertTrue(l.tryFireExtinction());
        assertFalse(l.tryFireExtinction());
        l.resetAfterRemake();
        assertEquals(2, l.resets());
        assertEquals(5, l.originX());
    }

    @Test void resetKeepsPendingDeathAndOrigin() {
        BloodlineLedger l = BloodlineLedger.forIsland(-7, 70, 9, false);
        l.markSpecialDied();
        l.tryFireExtinction();
        l.setPendingDeath(true);
        l.resetAfterRemake();
        assertTrue(l.pendingDeath());
        assertEquals(-7, l.originX());
        assertEquals(70, l.originY());
        assertEquals(9, l.originZ());
        assertFalse(l.voidWorld());
    }

    @Test void serializationRoundTrip() {
        BloodlineLedger l = BloodlineLedger.forIsland(-12, 64, 300, true);
        l.markSpecialDied();
        l.addBloodline("3f2504e0-4f89-11d3-9a0c-0305e82c3301");
        l.addBloodline("6ba7b810-9dad-11d1-80b4-00c04fd430c8");
        l.setPendingDeath(true);
        String s = l.serialize();
        BloodlineLedger back = BloodlineLedger.parse(s);
        assertEquals(l, back);
        assertEquals(s, back.serialize());
        assertFalse(back.specialAlive());
        assertEquals(2, back.bloodline().size());
        assertTrue(back.voidWorld());
        assertTrue(back.pendingDeath());
        assertEquals(300, back.originZ());

        BloodlineLedger fired = new BloodlineLedger();
        fired.markSpecialDied();
        fired.tryFireExtinction();
        BloodlineLedger fb = BloodlineLedger.parse(fired.serialize());
        assertTrue(fb.extinctionFired());
        assertFalse(fb.tryFireExtinction(), "trigger state must survive a save");
        assertFalse(fb.hasOrigin());

        BloodlineLedger copied = l.copy();
        copied.removeBloodline("3f2504e0-4f89-11d3-9a0c-0305e82c3301");
        assertEquals(2, l.bloodline().size(), "copy is independent");
    }

    @Test void parseRejectsMalformedAndAcceptsEmpty() {
        assertThrows(IllegalArgumentException.class, () -> BloodlineLedger.parse("alive=2"));
        assertThrows(IllegalArgumentException.class, () -> BloodlineLedger.parse("origin=1,2"));
        assertThrows(IllegalArgumentException.class, () -> BloodlineLedger.parse("garbage"));
        assertTrue(BloodlineLedger.parse("").specialAlive());
        assertTrue(BloodlineLedger.parse("v=1;future=x;cats=").bloodline().isEmpty());
    }
}
