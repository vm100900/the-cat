package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static com.thecat.logic.CatEmergePose.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatEmergePoseTest {
    private static final float EPS = 1e-5F;

    @Test void startIsTheBuriedClawPose() {
        assertEquals(-REACH, frontLegXRot(0F, true), EPS, "right paw reaching forward-up");
        assertEquals(-REACH, frontLegXRot(0F, false), EPS, "left paw reaching forward-up");
        assertEquals(-HEAD_TILT, headXRot(0F), EPS);
        assertEquals(BODY_PITCH_DEG, bodyPitchDegrees(0F), EPS);
        assertTrue(BODY_PITCH_DEG >= 25F && BODY_PITCH_DEG <= 35F);
        float h = 0.875F;
        assertEquals(-h, verticalOffset(0F, h), EPS, "fully buried");
    }

    @Test void endIsTheNeutralPose() {
        assertEquals(0F, frontLegXRot(1F, true));
        assertEquals(0F, frontLegXRot(1F, false));
        assertEquals(0F, headXRot(1F));
        assertEquals(0F, bodyPitchDegrees(1F), EPS);
        assertEquals(0F, settleBob(1F), EPS);
        assertEquals(0F, verticalOffset(1F, 0.875F));
    }

    @Test void oscillatorIsPeriodic() {
        assertEquals(16F, CLAW_PERIOD);
        for (float t = 0F; t < 80F; t += 0.37F) {
            assertEquals(oscillator(t), oscillator(t + CLAW_PERIOD), 1e-4F, "t=" + t);
            assertTrue(Math.abs(oscillator(t)) <= 1F);
        }
        assertEquals(1F, oscillator(CLAW_PERIOD / 4F), 1e-5F);
        assertEquals(-1F, oscillator(CLAW_PERIOD * 3F / 4F), 1e-5F);
    }

    @Test void legSwingOppositePhaseBoundedAndPeriodicUnderConstantEnvelope() {
        boolean sawSwing = false;
        for (int i = 0; i <= 1000; i++) {
            float p = i / 1000F;
            float r = legSwing(p, true), l = legSwing(p, false);
            assertEquals(-r, l, EPS, "opposite phase at " + p);
            assertTrue(Math.abs(r) <= CLAW_AMPLITUDE + EPS, "bounded at " + p);
            assertEquals(CLAW_AMPLITUDE * clawEnvelope(p) * oscillator(ticks(p)), r, EPS);
            if (Math.abs(r) > CLAW_AMPLITUDE * 0.9F) sawSwing = true;
        }
        assertTrue(sawSwing, "swing reaches near full amplitude");
        // In the full-envelope window the swing repeats every CLAW_PERIOD ticks.
        float pp = CLAW_PERIOD / CatEmerge.EMERGE_TICKS;
        for (float p = CLAW_FULL; p + pp <= CLAW_FADE; p += 0.01F) {
            assertEquals(legSwing(p, true), legSwing(p + pp, true), 1e-4F, "period at " + p);
        }
    }

    @Test void clawGrowsThenDecaysToZeroByClawEnd() {
        assertEquals(CLAW_START_ENVELOPE, clawEnvelope(0F), EPS);
        assertEquals(1F, clawEnvelope(CLAW_FULL), EPS);
        float prev = -1F;
        for (float p = 0F; p <= CLAW_FULL; p += 0.01F) { assertTrue(clawEnvelope(p) >= prev - EPS); prev = clawEnvelope(p); }
        prev = 2F;
        for (float p = CLAW_FADE; p <= 1F; p += 0.01F) { assertTrue(clawEnvelope(p) <= prev + EPS); prev = clawEnvelope(p); }
        assertTrue(CLAW_END >= 0.65F && CLAW_END <= 0.75F);
        for (float p = CLAW_END; p <= 1F; p += 0.01F) {
            assertEquals(0F, legSwing(p, true));
            assertEquals(0F, frontLegXRot(p, true));
            assertEquals(0F, frontLegXRot(p, false));
        }
    }

    @Test void pitchAndHeadMonotoneTowardsZero() {
        float pitch = Float.MAX_VALUE, head = Float.MAX_VALUE, reach = Float.MAX_VALUE;
        for (int i = 0; i <= 1000; i++) {
            float p = i / 1000F;
            assertTrue(Math.abs(bodyPitchDegrees(p)) <= pitch + EPS, "pitch grew at " + p);
            assertTrue(Math.abs(headXRot(p)) <= head + EPS, "head grew at " + p);
            assertTrue(reach(p) <= reach + EPS);
            assertTrue(headXRot(p) <= 0F, "head tilts up, never down");
            pitch = Math.abs(bodyPitchDegrees(p)); head = Math.abs(headXRot(p)); reach = reach(p);
        }
    }

    @Test void settleBobOnlyInTheLastFifteenPercent() {
        float min = 0F;
        for (int i = 0; i <= 1000; i++) {
            float p = i / 1000F;
            float b = settleBob(p);
            assertTrue(b <= 0F && b >= -SETTLE_DEPTH - EPS);
            if (p <= SETTLE_START) assertEquals(0F, b);
            min = Math.min(min, b);
            float o = verticalOffset(p, 0.875F);
            assertTrue(o <= 0F && o >= -0.875F - EPS, "offset at " + p);
        }
        assertEquals(-SETTLE_DEPTH, min, 1e-3F, "a visible dip happens");
        assertEquals(0.85F, SETTLE_START, EPS);
    }

    @Test void allAnglesFinite() {
        float[] ps = {-1F, 0F, 0.1F, 0.5F, 0.7F, 0.85F, 0.99F, 1F, 2F, Float.NaN};
        for (float p : ps) {
            for (float v : new float[]{frontLegXRot(p, true), frontLegXRot(p, false), headXRot(p), bodyPitchDegrees(p),
                    settleBob(p), verticalOffset(p, 0.875F), legSwing(p, true), clawEnvelope(p)}) {
                assertTrue(Float.isFinite(v), "non-finite at " + p);
            }
        }
    }
}
