package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatEmergeTest {
    @Test void progressZeroAtStartOneAtEnd() {
        assertEquals(0F, CatEmerge.progress(CatEmerge.EMERGE_TICKS, 0F));
        assertEquals(1F, CatEmerge.progress(0, 0F));
        assertEquals(1F, CatEmerge.progress(0, 0.7F));
        assertEquals(0.5F, CatEmerge.progress(CatEmerge.EMERGE_TICKS / 2, 0F), 1e-6);
    }

    @Test void progressMonotoneOverTheTimeline() {
        float prev = -1F;
        for (int r = CatEmerge.EMERGE_TICKS; r >= 0; r--) {
            for (float pt = 0F; pt < 1F; pt += 0.25F) {
                float p = CatEmerge.progress(r, pt);
                assertTrue(p >= prev, "not monotone at " + r + "/" + pt);
                assertTrue(p >= 0F && p <= 1F);
                prev = p;
            }
        }
    }

    @Test void easingBoundedMonotoneAndEaseOut() {
        float prev = -1F;
        for (int i = -10; i <= 110; i++) {
            float e = CatEmerge.easeOut(i / 100F);
            assertTrue(e >= 0F && e <= 1F, "unbounded at " + i);
            assertTrue(e >= prev);
            prev = e;
        }
        assertEquals(0F, CatEmerge.easeOut(0F));
        assertEquals(1F, CatEmerge.easeOut(1F));
        assertTrue(CatEmerge.easeOut(0.5F) > 0.5F, "ease-out is ahead of linear");
    }

    @Test void offsetFullyBuriedAtStartAndZeroAtEnd() {
        float h = 0.875F;
        assertEquals(-h, CatEmerge.verticalOffset(0F, h), 1e-6);
        assertEquals(0F, CatEmerge.verticalOffset(1F, h), 1e-6);
        for (int i = 0; i <= 100; i++) {
            float o = CatEmerge.verticalOffset(i / 100F, h);
            assertTrue(o <= 0F && o >= -h);
        }
    }

    @Test void countdownAndParticles() {
        assertEquals(80, CatEmerge.EMERGE_TICKS, "emerge is 4 seconds");
        assertEquals(CatEmerge.EMERGE_TICKS - 1, CatEmerge.step(CatEmerge.EMERGE_TICKS));
        assertEquals(0, CatEmerge.step(0));
        assertTrue(CatEmerge.emitsParticles(CatEmerge.EMERGE_TICKS));
        assertFalse(CatEmerge.emitsParticles(CatEmerge.EMERGE_TICKS - 1));
        assertFalse(CatEmerge.emitsParticles(0));
        int n = 0;
        for (int r = CatEmerge.EMERGE_TICKS; r > 0; r--) if (CatEmerge.emitsParticles(r)) n++;
        assertEquals(CatEmerge.EMERGE_TICKS / CatEmerge.PARTICLE_INTERVAL, n);
    }

    @Test void ringCadenceAndCountsGrow() {
        int prev = 0;
        for (int r = CatEmerge.EMERGE_TICKS; r > 0; r--) {
            int n = CatEmerge.ringCount(r);
            if (r % 2 == 0) {
                assertTrue(n >= 4 && n <= 6, "ring count " + n + " at " + r);
                assertTrue(n >= prev, "ring count shrank at " + r);
                prev = n;
            } else {
                assertEquals(0, n, "off-cadence ring at " + r);
            }
        }
        assertEquals(4, CatEmerge.ringCount(CatEmerge.EMERGE_TICKS));
        assertEquals(6, CatEmerge.ringCount(2));
        assertEquals(0, CatEmerge.ringCount(0));
    }

    @Test void surfaceBurstOnceAtBreakingTheSurface() {
        int bursts = 0, total = 0;
        for (int r = CatEmerge.EMERGE_TICKS; r >= 0; r--) {
            int b = CatEmerge.surfaceBurst(r);
            if (b > 0) {
                bursts++;
                assertEquals(0.85F, CatEmerge.progress(r, 0F), 0.02F);
                assertTrue(b >= 15 && b <= 20);
            }
            int perTick = CatEmerge.ringCount(r) + b;
            assertTrue(perTick <= CatEmerge.MAX_PARTICLES_PER_TICK);
            total += perTick;
        }
        assertEquals(1, bursts);
        assertTrue(total <= CatEmerge.EMERGE_TICKS / 2 * 6 + 20, "total " + total);
    }

    @Test void particleSpeedsGrowWithProgress() {
        double po = -1, pu = -1;
        for (int i = 0; i <= 100; i++) {
            double o = CatEmerge.outwardSpeed(i / 100F), u = CatEmerge.upwardSpeed(i / 100F);
            assertTrue(o > 0 && u > 0 && o >= po && u >= pu);
            assertTrue(u < 0.2 && o <= 0.2, "speeds stay gentle");
            po = o; pu = u;
        }
        assertTrue(CatEmerge.outwardSpeed(1F) > CatEmerge.outwardSpeed(0F));
        assertTrue(CatEmerge.upwardSpeed(1F) > CatEmerge.upwardSpeed(0F));
    }
}
