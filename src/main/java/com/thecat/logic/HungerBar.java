package com.thecat.logic;

import com.thecat.logic.BondLogic.FoodTier;

public final class HungerBar {
    public static final int MAX = 20, DRAIN_TICKS = 2400, STARVE_TICKS = 80;
    public static final float STARVE_DAMAGE = 5f;

    private HungerBar() {}

    public record Result(State next, float damage) {}

    public record State(int hunger, int drainTimer, int starveTimer) {
        public static State full() { return new State(MAX, 0, 0); }

        public State feed(int amount) { return new State(Math.min(MAX, hunger + amount), drainTimer, 0); }

        public boolean starving() { return hunger == 0; }

        public Result tick() {
            if (hunger > 0) {
                int t = drainTimer + 1;
                return new Result(t >= DRAIN_TICKS ? new State(hunger - 1, 0, 0) : new State(hunger, t, 0), 0f);
            }
            int s = starveTimer + 1;
            return s >= STARVE_TICKS ? new Result(new State(0, 0, 0), STARVE_DAMAGE)
                                     : new Result(new State(0, 0, s), 0f);
        }
    }

    public static int feedAmount(FoodTier tier) {
        return switch (tier) {
            case RAW_FISH -> 4;
            case COOKED_FISH -> 6;
            case GOLDEN_CARROT, GOLDEN_APPLE, ENCHANTED_APPLE -> 8;
        };
    }
}
