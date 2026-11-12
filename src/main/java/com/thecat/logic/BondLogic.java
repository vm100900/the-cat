package com.thecat.logic;

public final class BondLogic {
    public enum FoodTier { ORDINARY, PREMIUM }

    private BondLogic() {}

    public static int gain(FoodTier t) { return t == FoodTier.PREMIUM ? 1 : 0; }
}
