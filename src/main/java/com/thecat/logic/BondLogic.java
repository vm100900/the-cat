package com.thecat.logic;

/** Food tiers and daily-capped bond growth: better foods allow higher daily bond progress. Pure Java. */
public final class BondLogic {
    public enum FoodTier {
        RAW_FISH(1),
        COOKED_FISH(2),
        GOLDEN_CARROT(4),
        GOLDEN_APPLE(8),
        ENCHANTED_APPLE(16);

        private final int dailyBondCap;

        FoodTier(int dailyBondCap) { this.dailyBondCap = dailyBondCap; }

        public int dailyBondCap() { return dailyBondCap; }
    }

    /** Outcome of applying one feeding toward today's bond cap. */
    public record DailyBondResult(int delta, long bondDay, int gainedToday) {}

    private BondLogic() {}

    /** Daily bond cap for a food tier. */
    public static int gain(FoodTier t) { return t.dailyBondCap(); }

    /**
     * Computes bond gained on {@code day}: each day resets the daily tally when advancing forward, and each food
     * can only push today's gained bond up to {@link #gain(FoodTier)}. Moving the clock backwards preserves today's
     * already-gained amount so time resets cannot bypass the daily cap.
     */
    public static DailyBondResult gainForDay(FoodTier tier, long day, long lastBondDay, int gainedToday) {
        int used = day > lastBondDay ? 0 : Math.max(0, gainedToday);
        int cap = gain(tier);
        int delta = Math.max(0, cap - used);
        return new DailyBondResult(delta, day, Math.max(used, cap));
    }
}
