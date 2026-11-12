package com.thecat.logic;

import java.util.List;
import java.util.random.RandomGenerator;

public final class PrizeRoller {
    public record PrizeEntry(String itemId, int baseWeight, int tier, int count) {
        public PrizeEntry(String itemId, int baseWeight, int tier) { this(itemId, baseWeight, tier, 1); }
    }

    private PrizeRoller() {}

    public static PrizeEntry roll(List<PrizeEntry> pool, int bond, RandomGenerator rng) {
        long total = 0;
        for (var e : pool) total += weight(e, bond);
        long pick = (long) (rng.nextDouble() * total);
        for (var e : pool) { pick -= weight(e, bond); if (pick < 0) return e; }
        return pool.get(pool.size() - 1);
    }

    public static long weight(PrizeEntry e, int bond) { return (long) e.baseWeight() * (1 + (long) bond * e.tier()); }
}
