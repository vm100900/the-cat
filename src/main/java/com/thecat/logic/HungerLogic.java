package com.thecat.logic;

public final class HungerLogic {
    public static final double HOSTILE_CHANCE = 0.55;

    private HungerLogic() {}

    public static long onDayStart(long today, long lastFedDay, long hostileUntilDay, double roll) {
        boolean missed = lastFedDay < today - 1;
        return (missed && roll < HOSTILE_CHANCE) ? today + 1 : hostileUntilDay;
    }

    public static boolean isHostile(long today, long lastFedDay, long hostileUntilDay) {
        return today < hostileUntilDay;
    }

    public static boolean canGivePrize(boolean hostile) { return !hostile; }
}
