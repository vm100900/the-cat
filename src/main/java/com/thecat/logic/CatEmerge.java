package com.thecat.logic;

/**
 * Warden-style emerge after a rescue: for EMERGE_TICKS the cat rises out of the block it stands on. The server
 * counts remaining ticks down (synced to clients); the client turns them into an eased vertical model offset.
 */
public final class CatEmerge {
    /** Length of the emerge (4 s). Everything (server timer, client progress, tests) reads this. */
    public static final int EMERGE_TICKS = 80;
    /** Block crumble particle ring around the feet every this many ticks while emerging. */
    public static final int PARTICLE_INTERVAL = 2;
    /** Ring radius in blocks around the cat at ground level. */
    public static final double RING_RADIUS = 0.5;
    /** Particles per ring burst: RING_MIN at the start, RING_MAX near the end. */
    public static final int RING_MIN = 4;
    public static final int RING_MAX = 6;
    /** Progress at which the cat breaks the surface (one bigger burst). */
    public static final float SURFACE_PROGRESS = 0.85F;
    /** Remaining ticks of the surface tick (12 for 80 ticks). */
    public static final int SURFACE_REMAINING = Math.round(EMERGE_TICKS * (1F - SURFACE_PROGRESS));
    /** Particles in the surface burst. */
    public static final int SURFACE_BURST = 18;
    /** Upper bound of block particles sent in one tick (ring + surface burst). */
    public static final int MAX_PARTICLES_PER_TICK = RING_MAX + SURFACE_BURST;

    private CatEmerge() {}

    /** Linear 0..1 progress: 0 at the start (remaining = EMERGE_TICKS), 1 at the end (remaining = 0). */
    public static float progress(int remaining, float partialTick) {
        if (remaining <= 0) return 1F;
        float done = EMERGE_TICKS - remaining + partialTick;
        return clamp(done / EMERGE_TICKS);
    }

    /** Ease-out cubic: fast start, gentle arrival; bounded 0..1 for any input. */
    public static float easeOut(float t) {
        float c = clamp(t);
        float inv = 1F - c;
        return 1F - inv * inv * inv;
    }

    /** Vertical model offset in blocks: -height (fully buried) at progress 0, 0 at progress 1. */
    public static float verticalOffset(float progress, float height) {
        return -(1F - easeOut(progress)) * height;
    }

    /** One server tick of the countdown. */
    public static int step(int remaining) {
        return Math.max(0, remaining - 1);
    }

    public static boolean emitsParticles(int remaining) {
        return remaining > 0 && remaining % PARTICLE_INTERVAL == 0;
    }

    /** Ring particle count for this server tick (before the countdown step): 0 off-cadence, else 4..6. */
    public static int ringCount(int remaining) {
        if (!emitsParticles(remaining)) return 0;
        return RING_MIN + Math.round((RING_MAX - RING_MIN) * progress(remaining, 0F));
    }

    /** Surface burst count for this server tick: SURFACE_BURST exactly once, at SURFACE_REMAINING. */
    public static int surfaceBurst(int remaining) {
        return remaining == SURFACE_REMAINING ? SURFACE_BURST : 0;
    }

    /** Horizontal outward particle speed, growing with progress (0.05 .. 0.2). */
    public static double outwardSpeed(float progress) {
        return 0.05 + 0.15 * clamp(progress);
    }

    /** Upward particle speed, growing with progress (0.05 .. 0.15). */
    public static double upwardSpeed(float progress) {
        return 0.05 + 0.10 * clamp(progress);
    }

    private static float clamp(float v) {
        return v < 0F ? 0F : (v > 1F ? 1F : v);
    }
}
