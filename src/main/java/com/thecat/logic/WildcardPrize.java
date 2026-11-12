package com.thecat.logic;

/** Sleep prize wildcard: a small chance that the prize is any registered item instead of a pool roll. Pure Java. */
public final class WildcardPrize {
    public static final double WILDCARD_CHANCE = 0.02;

    private WildcardPrize() {}

    /** True when a uniform roll in [0, 1) hits the wildcard. */
    public static boolean isWildcard(double roll) {
        return roll < WILDCARD_CHANCE;
    }

    /** Uniform index in [0, size) from a roll in [0, 1); clamped so it is never out of bounds. */
    public static int pick(int size, double roll) {
        if (size <= 0) throw new IllegalArgumentException("size must be positive: " + size);
        int i = (int) (roll * size);
        return Math.max(0, Math.min(size - 1, i));
    }
}
