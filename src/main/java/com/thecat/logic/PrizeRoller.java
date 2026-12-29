package com.thecat.logic;

import java.util.List;
import java.util.random.RandomGenerator;

/** Weighted sleep prize roller with bond-gated tiers. Pure Java. */
public final class PrizeRoller {
    public record PrizeEntry(String itemId, int baseWeight, int tier, int count) {
        public PrizeEntry(String itemId, int baseWeight, int tier) { this(itemId, baseWeight, tier, 1); }
    }

    private PrizeRoller() {}

    /** Minimum cat bond required before a prize of {@code tier} can be rolled. */
    public static int minBondForTier(int tier) {
        if (tier <= 0) return 0;
        if (tier == 1) return 10;
        if (tier == 2) return 30;
        return 80;
    }

    /** Effective weight of an entry at {@code bond}; returns 0 until {@link #minBondForTier} is reached. */
    public static long weight(PrizeEntry e, int bond) {
        if (bond < minBondForTier(e.tier())) return 0L;
        return (long) e.baseWeight() * (1 + (long) Math.max(0, bond) * e.tier());
    }

    public static PrizeEntry roll(List<PrizeEntry> pool, int bond, RandomGenerator rng) {
        long total = 0;
        for (var e : pool) total += weight(e, bond);
        if (total <= 0) {
            for (var e : pool) total += e.baseWeight();
            long pick = (long) (rng.nextDouble() * total);
            for (var e : pool) { pick -= e.baseWeight(); if (pick < 0) return e; }
            return pool.get(pool.size() - 1);
        }
        long pick = (long) (rng.nextDouble() * total);
        for (var e : pool) { pick -= weight(e, bond); if (pick < 0) return e; }
        return pool.get(pool.size() - 1);
    }
}
