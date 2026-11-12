package com.thecat.logic;

public final class DamageRules {
    public enum Kind { DOG, VOID, STARVATION, OTHER }

    private DamageRules() {}

    public static boolean allows(Kind kind, boolean hostile) {
        return switch (kind) {
            case VOID -> false;
            case DOG, STARVATION -> true;
            case OTHER -> hostile;
        };
    }
}
