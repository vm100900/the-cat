package com.thecat.logic;

import java.util.List;

/** Sleep prize wildcard: a small chance that the prize is a bond-ranked raw survival item instead of a pool roll. Pure Java. */
public final class WildcardPrize {
    public static final double WILDCARD_CHANCE = 0.02;

    private static final int[] TIER_BASE_WEIGHT = {100, 30, 10, 4};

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

    /**
     * Picks one item from tier buckets {@code byTier} (indexed 0..3): only tiers whose
     * {@link PrizeRoller#minBondForTier} is met by {@code bond} and whose bucket is non-empty can be rolled.
     * Eligible tiers are weighted by {@code TIER_BASE_WEIGHT[t] * (1 + bond * t)}, then an item is picked
     * uniformly within the chosen tier.
     */
    public static <T> T pickTiered(List<List<T>> byTier, int bond, double tierRoll, double itemRoll) {
        long total = 0;
        long[] weights = new long[byTier.size()];
        for (int t = 0; t < byTier.size(); t++) {
            if (byTier.get(t).isEmpty() || bond < PrizeRoller.minBondForTier(t)) continue;
            int base = t < TIER_BASE_WEIGHT.length ? TIER_BASE_WEIGHT[t] : 1;
            weights[t] = (long) base * (1 + (long) Math.max(0, bond) * t);
            total += weights[t];
        }
        int chosenTier = -1;
        if (total > 0) {
            long pick = Math.max(0L, Math.min(total - 1, (long) (tierRoll * total)));
            for (int t = 0; t < weights.length; t++) {
                if (weights[t] == 0) continue;
                pick -= weights[t];
                if (pick < 0) { chosenTier = t; break; }
            }
        }
        if (chosenTier < 0) {
            for (int t = 0; t < byTier.size(); t++) {
                if (!byTier.get(t).isEmpty()) { chosenTier = t; break; }
            }
        }
        if (chosenTier < 0) throw new IllegalArgumentException("all wildcard tier buckets are empty");
        List<T> bucket = byTier.get(chosenTier);
        return bucket.get(pick(bucket.size(), itemRoll));
    }
}
