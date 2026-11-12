package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SleepZTimingTest {
	@Test void emitsEveryTwentyTicksOnlyWhileAsleep() {
		int count = 0;
		for (int t = 0; t < 200; t++) {
			assertFalse(SleepZTiming.shouldEmit(t, false));
			if (SleepZTiming.shouldEmit(t, true)) { assertEquals(0, t % 20); count++; }
		}
		assertEquals(10, count);
	}

	@Test void alternatesSmallAndBig() {
		assertEquals(SleepZTiming.SMALL_SCALE, SleepZTiming.scaleFor(0));
		assertEquals(SleepZTiming.BIG_SCALE, SleepZTiming.scaleFor(20));
		assertEquals(SleepZTiming.SMALL_SCALE, SleepZTiming.scaleFor(40));
		assertTrue(SleepZTiming.BIG_SCALE > SleepZTiming.SMALL_SCALE);
	}
}
