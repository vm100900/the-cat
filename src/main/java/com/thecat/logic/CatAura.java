package com.thecat.logic;

/** Pure choice of the special cat's particle aura (no Minecraft imports). Priority: hostile > starving > calm. */
public final class CatAura {
    public enum Kind { CALM, HOSTILE, STARVING }

    /** Ticks between aura bursts. */
    public static final int INTERVAL_TICKS = 10;
    /** Particles per burst. */
    public static final int COUNT = 3;

    private CatAura() {}

    public static Kind choose(boolean hostile, boolean starving) {
        if (hostile) return Kind.HOSTILE;
        if (starving) return Kind.STARVING;
        return Kind.CALM;
    }
}
