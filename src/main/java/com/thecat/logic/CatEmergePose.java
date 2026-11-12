package com.thecat.logic;

/**
 * Minecraft-free claw-up pose of the emerging special cat (warden style). All functions take the linear emerge
 * progress p (0 = fully buried, 1 = done; see CatEmerge.progress) and return angles in radians or degrees using
 * the vanilla AdultFelineModel conventions: ModelPart xRot about +X with model +y down and the nose towards -z,
 * so a negative front-leg xRot delta swings the paw forward (and up past -PI/2), and a negative head xRot delta
 * lifts the nose. The body pitch is applied by the renderer as a PoseStack rotation (positive = nose up).
 */
public final class CatEmergePose {
    /** Claw stroke period in ticks. */
    public static final float CLAW_PERIOD = 16F;
    /** Front legs claw only up to this progress (then they are back to neutral). */
    public static final float CLAW_END = 0.70F;
    /** Swing amplitude envelope reaches 1 at this progress. */
    public static final float CLAW_FULL = 0.20F;
    /** Swing amplitude envelope starts easing out at this progress. */
    public static final float CLAW_FADE = 0.45F;
    /** Envelope value at progress 0 (claws already moving while buried). */
    public static final float CLAW_START_ENVELOPE = 0.5F;
    /** Maximum swing of one front leg around its reach angle (rad, about 34 degrees). */
    public static final float CLAW_AMPLITUDE = 0.6F;
    /** Constant forward-up reach of both front legs at progress 0 (rad, about 69 degrees). */
    public static final float REACH = 1.2F;
    /** Head tilt up and back at progress 0 (rad, about 20 degrees); gone at HEAD_END. */
    public static final float HEAD_TILT = 0.35F;
    public static final float HEAD_END = 0.85F;
    /** Body nose-up pitch at progress 0 in degrees; eases to 0 at progress 1. */
    public static final float BODY_PITCH_DEG = 30F;
    /** Settle bob: in the last 15% the model dips by up to SETTLE_DEPTH blocks and comes back. */
    public static final float SETTLE_START = 0.85F;
    public static final float SETTLE_DEPTH = 0.06F;

    private CatEmergePose() {}

    /** Pure periodic claw oscillator in [-1, 1] at emerge time t ticks (period CLAW_PERIOD). */
    public static float oscillator(float ticks) {
        return (float) Math.sin(2.0 * Math.PI * ticks / CLAW_PERIOD);
    }

    /** Swing amplitude envelope in [0, 1]: 0.5 at the start, 1 by 20%, easing out to 0 at 70%. */
    public static float clawEnvelope(float p) {
        float c = clamp(p);
        if (c >= CLAW_END) return 0F;
        if (c < CLAW_FULL) return CLAW_START_ENVELOPE + (1F - CLAW_START_ENVELOPE) * smooth(c / CLAW_FULL);
        if (c < CLAW_FADE) return 1F;
        return 1F - smooth((c - CLAW_FADE) / (CLAW_END - CLAW_FADE));
    }

    /** Emerge time in ticks for the oscillator. */
    public static float ticks(float p) {
        return clamp(p) * CatEmerge.EMERGE_TICKS;
    }

    /** Swing of one front leg (rad, bounded by CLAW_AMPLITUDE); the left leg is in opposite phase. */
    public static float legSwing(float p, boolean right) {
        float env = clawEnvelope(p);
        if (env == 0F) return 0F;
        float s = CLAW_AMPLITUDE * env * oscillator(ticks(p));
        return right ? s : -s;
    }

    /** Shared forward-up reach (rad, >= 0), REACH at 0 easing to 0 at CLAW_END. */
    public static float reach(float p) {
        float c = clamp(p);
        return c >= CLAW_END ? 0F : REACH * (1F - smooth(c / CLAW_END));
    }

    /** Front leg xRot delta added to the vanilla angle (<= 0 means forward/up). Zero from CLAW_END on. */
    public static float frontLegXRot(float p, boolean right) {
        if (clamp(p) >= CLAW_END) return 0F;
        return -(reach(p) + legSwing(p, right));
    }

    /** Head xRot delta (negative = nose up and back): -HEAD_TILT at 0, 0 from HEAD_END on. */
    public static float headXRot(float p) {
        float c = clamp(p);
        return c >= HEAD_END ? 0F : -HEAD_TILT * (1F - smooth(c / HEAD_END));
    }

    /** Body nose-up pitch in degrees, BODY_PITCH_DEG at 0, monotone down to 0 at 1. */
    public static float bodyPitchDegrees(float p) {
        return BODY_PITCH_DEG * (1F - smooth(clamp(p)));
    }

    /** Settle bob in blocks (<= 0): 0 before SETTLE_START and at 1, a half-sine dip in between. */
    public static float settleBob(float p) {
        float c = clamp(p);
        if (c <= SETTLE_START) return 0F;
        float s = (c - SETTLE_START) / (1F - SETTLE_START);
        return -SETTLE_DEPTH * (float) Math.sin(Math.PI * s);
    }

    /** Full model vertical offset in blocks: eased rise (CatEmerge.verticalOffset) plus the settle bob. */
    public static float verticalOffset(float p, float height) {
        float c = clamp(p);
        return c >= 1F ? 0F : CatEmerge.verticalOffset(c, height) + settleBob(c);
    }

    static float smooth(float t) {
        float c = clamp(t);
        return c * c * (3F - 2F * c);
    }

    private static float clamp(float v) {
        return v < 0F ? 0F : (v > 1F ? 1F : (Float.isNaN(v) ? 0F : v));
    }
}
