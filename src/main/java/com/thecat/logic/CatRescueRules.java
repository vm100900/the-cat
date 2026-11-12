package com.thecat.logic;

import java.util.List;

/**
 * Pure rescue rules for the special cat. The cat never follows or teleports to its owner: it is rescued only when
 * it falls below the world or is stuck inside blocks, and then it is put back on the island next to the world
 * spawn (the standing cell the starter kit sets), where it emerges from the ground (CatEmerge).
 */
public final class CatRescueRules {
    /** Ticks between rescues. */
    public static final int RESCUE_COOLDOWN = 100;
    /** How far below the dimension's minimum Y the cat may fall before it is rescued. */
    public static final int BELOW_WORLD_MARGIN = 8;

    /**
     * Candidate landing cells as (dx, dz) offsets from the standing cell (world spawn), same y, tried in order:
     * the starter layout's cat cell (StarterLayout#cat: origin -1, +1, the origin being the standing cell's
     * column), then the other neighbours of the standing cell that are not the chest cell (+1, -1), then the
     * standing cell itself as the last resort.
     */
    public static final List<int[]> LANDING_OFFSETS = List.of(
        new int[] {-1, 1}, new int[] {-1, 0}, new int[] {0, 1}, new int[] {1, 0}, new int[] {0, -1},
        new int[] {-1, -1}, new int[] {1, 1}, new int[] {0, 0});

    private CatRescueRules() {}

    public static boolean belowWorld(double y, int minY) {
        return y < minY - BELOW_WORLD_MARGIN;
    }

    /** Rescue when the cooldown is over and the cat has fallen below the world or is stuck in a block. */
    public static boolean shouldRescue(int cooldown, double y, int minY, boolean stuck) {
        return cooldown <= 0 && (belowWorld(y, minY) || stuck);
    }

    /** Index of the first landing offset accepted by {@code safe}, or the last (standing cell) if none is. */
    public static int pickLanding(java.util.function.IntPredicate safe) {
        for (int i = 0; i < LANDING_OFFSETS.size(); i++) if (safe.test(i)) return i;
        return LANDING_OFFSETS.size() - 1;
    }
}
