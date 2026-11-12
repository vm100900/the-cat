package com.thecat.logic;

/** Pure rules for the immortal hostile dog: damage filter and rescue (teleport-back) decision. */
public final class DogRescueRules {
    /** Ticks between rescues; same idea and value as the special cat's teleport cooldown. */
    public static final int RESCUE_COOLDOWN = 100;
    /** How far below the dimension's minimum Y the dog may fall before it is rescued. */
    public static final int BELOW_WORLD_MARGIN = 8;

    private DogRescueRules() {}

    /** The dog is immortal: no damage source of any kind is accepted. */
    public static boolean allowsDamage() {
        return false;
    }

    public static boolean belowWorld(double y, int minY) {
        return y < minY - BELOW_WORLD_MARGIN;
    }

    /**
     * A special cat the dog may be rescued to: one that is inside the world. A cat that has itself fallen below
     * minY (and is about to be rescued) would drop the dog straight back into the void.
     */
    public static boolean isRescueDestination(double catY, int minY) {
        return catY >= minY;
    }

    /** Rescue when the cooldown is over and the dog has fallen below the world or is stuck in a block. */
    public static boolean shouldRescue(int cooldown, double y, int minY, boolean stuck) {
        return cooldown <= 0 && (belowWorld(y, minY) || stuck);
    }
}
