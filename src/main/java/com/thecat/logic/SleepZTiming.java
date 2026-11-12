package com.thecat.logic;

/** Minecraft-free cadence for the sleeping dog's 'Zz' particles. */
public final class SleepZTiming {
	private SleepZTiming() {}

	/** Ticks between Z particles (same cadence as the old cloud particle). */
	public static final int INTERVAL_TICKS = 20;
	/** Size factors sent to the client: alternating small and big Z. */
	public static final double SMALL_SCALE = 1.0, BIG_SCALE = 1.6;

	/** True on every INTERVAL_TICKS-th tick, only while asleep. */
	public static boolean shouldEmit(int tickCount, boolean asleep) {
		return asleep && tickCount % INTERVAL_TICKS == 0;
	}

	/** Alternates small / big per emission. */
	public static double scaleFor(int tickCount) {
		return (Math.floorDiv(tickCount, INTERVAL_TICKS) & 1) == 0 ? SMALL_SCALE : BIG_SCALE;
	}
}
