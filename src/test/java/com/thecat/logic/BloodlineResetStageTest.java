package com.thecat.logic;

import com.thecat.logic.BloodlineLedger.ResetStage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The persisted, resumable reset state of the ledger (stage reached and failed attempts). */
class BloodlineResetStageTest {
    private static BloodlineLedger extinct() {
        BloodlineLedger l = BloodlineLedger.forIsland(1, 64, -3, true);
        l.markSpecialDied();
        return l;
    }

    @Test void firingStartsAPendingResetThatSurvivesASaveAndLoad() {
        BloodlineLedger l = extinct();
        assertFalse(l.resetPending());
        assertTrue(l.tryFireExtinction());
        assertEquals(ResetStage.PENDING, l.resetStage());
        l.advanceReset(ResetStage.KILLED);
        l.recordFailedAttempt();
        BloodlineLedger r = BloodlineLedger.parse(l.serialize());
        assertEquals(ResetStage.KILLED, r.resetStage());
        assertEquals(1, r.resetAttempts());
        assertTrue(r.extinctionFired() && !r.specialAlive(), "trigger or death lost: " + r);
        assertEquals(l, r);
    }

    @Test void onlyTheFinishedRebuildRearmsTheTrigger() {
        BloodlineLedger l = extinct();
        l.tryFireExtinction();
        l.advanceReset(ResetStage.KILLED);
        l.advanceReset(ResetStage.CLEARED);
        assertFalse(l.specialAlive(), "special cat marked alive before the rebuild");
        assertTrue(l.extinctionFired());
        l.recordFailedAttempt();
        l.resetAfterRemake();
        assertEquals(ResetStage.NONE, l.resetStage());
        assertEquals(0, l.resetAttempts());
        assertTrue(l.specialAlive() && l.bloodline().isEmpty() && !l.extinctionFired());
        assertEquals(1, l.resets());
        assertFalse(l.serialize().contains("stage="), "finished reset still serialises a stage");
    }

    @Test void stagesNeverGoBackAndNoneIsReserved() {
        BloodlineLedger l = extinct();
        l.tryFireExtinction();
        l.advanceReset(ResetStage.CLEARED);
        assertThrows(IllegalArgumentException.class, () -> l.advanceReset(ResetStage.KILLED));
        assertThrows(IllegalArgumentException.class, () -> l.advanceReset(ResetStage.NONE));
        l.advanceReset(ResetStage.CLEARED); // same stage again is fine (idempotent retry)
    }

    @Test void oldLedgersWithoutAStageParseAsNoReset() {
        BloodlineLedger l = BloodlineLedger.parse("v=1;alive=1;fired=0;pending=0;resets=2;origin=1,2,3;void=1;cats=");
        assertEquals(ResetStage.NONE, l.resetStage());
        assertThrows(IllegalArgumentException.class, () -> BloodlineLedger.parse("v=1;stage=HALF"));
    }
}
