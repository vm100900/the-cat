package com.thecat.logic;

import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

/**
 * Pure per-player bloodline ledger (no Minecraft imports): whether the special cat lives, the ids (UUID strings) of
 * the living bloodline cats, the island build origin, the number of island resets, the once-only extinction trigger
 * and a pending death for an owner who was offline when the bloodline ended.
 * <p>
 * Extinct = special cat dead and no bloodline cat alive. {@link #tryFireExtinction()} returns true exactly once per
 * extinction; {@link #resetAfterRemake()} re-arms it with a new living special cat.
 * <p>
 * Serialised as one line of {@code key=value} pairs separated by ';' (see {@link #serialize()} / {@link #parse}).
 */
public final class BloodlineLedger {
    private boolean specialAlive = true;
    private final TreeSet<String> bloodline = new TreeSet<>();
    private boolean fired;
    private boolean pendingDeath;
    private boolean hasOrigin;
    private int ox, oy, oz;
    private boolean voidWorld;
    private int resets;
    private ResetStage stage = ResetStage.NONE;
    private int attempts;

    /**
     * Progress of a running island reset, persisted so a failed or interrupted reset resumes from the stage it reached:
     * PENDING (trigger fired, nothing done), KILLED (owner killed or marked to die), CLEARED (old island deleted).
     * NONE = no reset running; set again only by {@link #resetAfterRemake()} once the rebuild fully succeeded.
     */
    public enum ResetStage { NONE, PENDING, KILLED, CLEARED }

    public BloodlineLedger() {}

    /** A fresh ledger for a newly built island: special cat alive, no bloodline, trigger armed. */
    public static BloodlineLedger forIsland(int x, int y, int z, boolean voidWorld) {
        BloodlineLedger l = new BloodlineLedger();
        l.setOrigin(x, y, z, voidWorld);
        return l;
    }

    public boolean specialAlive() { return specialAlive; }
    public Set<String> bloodline() { return Collections.unmodifiableSet(bloodline); }
    public boolean extinctionFired() { return fired; }
    public boolean pendingDeath() { return pendingDeath; }
    public boolean hasOrigin() { return hasOrigin; }
    public int originX() { return ox; }
    public int originY() { return oy; }
    public int originZ() { return oz; }
    public boolean voidWorld() { return voidWorld; }
    public int resets() { return resets; }
    public ResetStage resetStage() { return stage; }
    public boolean resetPending() { return stage != ResetStage.NONE; }
    /** Failed reset attempts since the trigger fired (0 when none failed). */
    public int resetAttempts() { return attempts; }

    /** Records the stage a running reset has reached; NONE is reserved for {@link #resetAfterRemake()}. */
    public void advanceReset(ResetStage next) {
        if (next == ResetStage.NONE) throw new IllegalArgumentException("use resetAfterRemake to finish a reset");
        if (next.ordinal() < stage.ordinal()) throw new IllegalArgumentException("reset stage cannot go back: " + stage + " -> " + next);
        stage = next;
    }

    public void recordFailedAttempt() { attempts++; }

    public void setOrigin(int x, int y, int z, boolean voidWorld) {
        this.ox = x; this.oy = y; this.oz = z; this.voidWorld = voidWorld; this.hasOrigin = true;
    }

    public void markSpecialAlive() { specialAlive = true; }
    public void markSpecialDied() { specialAlive = false; }

    /** Adds a living bloodline cat; false if the id is blank or already present. */
    public boolean addBloodline(String id) {
        if (id == null || id.isBlank() || id.contains(",") || id.contains(";")) return false;
        return bloodline.add(id);
    }

    /** Removes a bloodline cat; idempotent (false when it was not present). */
    public boolean removeBloodline(String id) { return id != null && bloodline.remove(id); }

    public boolean isExtinct() { return !specialAlive && bloodline.isEmpty(); }

    /** True exactly once while extinct, until {@link #resetAfterRemake()} re-arms the trigger. */
    public boolean tryFireExtinction() {
        if (!isExtinct() || fired) return false;
        fired = true;
        stage = ResetStage.PENDING;
        attempts = 0;
        return true;
    }

    /** After the island is remade: new living special cat, empty bloodline, trigger re-armed, one more reset counted. */
    public void resetAfterRemake() {
        specialAlive = true;
        bloodline.clear();
        fired = false;
        stage = ResetStage.NONE;
        attempts = 0;
        resets++;
    }

    public void setPendingDeath(boolean pending) { pendingDeath = pending; }

    // ---- serialisation ----

    public String serialize() {
        StringBuilder b = new StringBuilder("v=1");
        b.append(";alive=").append(specialAlive ? 1 : 0);
        b.append(";fired=").append(fired ? 1 : 0);
        b.append(";pending=").append(pendingDeath ? 1 : 0);
        b.append(";resets=").append(resets);
        if (stage != ResetStage.NONE) b.append(";stage=").append(stage.name()).append(";tries=").append(attempts);
        if (hasOrigin) b.append(";origin=").append(ox).append(',').append(oy).append(',').append(oz)
            .append(";void=").append(voidWorld ? 1 : 0);
        b.append(";cats=").append(String.join(",", bloodline));
        return b.toString();
    }

    /** Parses {@link #serialize()} output; unknown keys are ignored, malformed values throw IllegalArgumentException. */
    public static BloodlineLedger parse(String s) {
        BloodlineLedger l = new BloodlineLedger();
        if (s == null || s.isBlank()) return l;
        for (String part : s.split(";")) {
            int eq = part.indexOf('=');
            if (eq < 0) throw new IllegalArgumentException("bad ledger entry: " + part);
            String k = part.substring(0, eq), v = part.substring(eq + 1);
            switch (k) {
                case "alive" -> l.specialAlive = flag(v);
                case "fired" -> l.fired = flag(v);
                case "pending" -> l.pendingDeath = flag(v);
                case "resets" -> l.resets = Integer.parseInt(v);
                case "stage" -> {
                    try { l.stage = ResetStage.valueOf(v); }
                    catch (IllegalArgumentException e) { throw new IllegalArgumentException("bad stage: " + v, e); }
                }
                case "tries" -> l.attempts = Integer.parseInt(v);
                case "void" -> l.voidWorld = flag(v);
                case "origin" -> {
                    String[] c = v.split(",");
                    if (c.length != 3) throw new IllegalArgumentException("bad origin: " + v);
                    l.setOrigin(Integer.parseInt(c[0]), Integer.parseInt(c[1]), Integer.parseInt(c[2]), l.voidWorld);
                }
                case "cats" -> { for (String id : v.split(",")) if (!id.isBlank()) l.bloodline.add(id); }
                default -> { }
            }
        }
        return l;
    }

    private static boolean flag(String v) {
        if (v.equals("1")) return true;
        if (v.equals("0")) return false;
        throw new IllegalArgumentException("bad flag: " + v);
    }

    public BloodlineLedger copy() { return parse(serialize()); }

    @Override public boolean equals(Object o) { return o instanceof BloodlineLedger l && l.serialize().equals(serialize()); }
    @Override public int hashCode() { return serialize().hashCode(); }
    @Override public String toString() { return serialize(); }
}
