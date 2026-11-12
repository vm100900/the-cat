package com.thecat.logic;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * Pure world-level island book (no Minecraft imports): the base origin (saved once, when slot 0 is allocated, so it
 * never drifts when the world spawn later moves), the next free slot index and, per player UUID string, the slot and
 * the island origin (grass layer centre). A player keeps their slot forever; freed slots are never reused (the next
 * index only grows).
 * <p>
 * Serialised as {@code v=1;base=x,y,z;next=n;p=uuid:slot:x,y,z|uuid:slot:x,y,z...}.
 */
public final class IslandSlotBook {
    /** One player's island: grid slot and build origin (sx, sy, sz); the standing cell is (x, y + 1, z). */
    public record Entry(int slot, int x, int y, int z) {
        public int standX() { return x; }
        public int standY() { return y + 1; }
        public int standZ() { return z; }
    }

    private boolean hasBase;
    private int bx, by, bz;
    private int next;
    private final TreeMap<String, Entry> entries = new TreeMap<>();

    public boolean hasBase() { return hasBase; }
    public int baseX() { return bx; }
    public int baseY() { return by; }
    public int baseZ() { return bz; }
    public int nextSlot() { return next; }
    public Map<String, Entry> entries() { return Collections.unmodifiableMap(entries); }
    public Entry get(String owner) { return owner == null ? null : entries.get(owner); }
    public boolean has(String owner) { return get(owner) != null; }

    /** Grid point (x, y, z) of a slot: base + IslandSlots.offset(slot), at the base y. Requires a base. */
    public int[] gridPoint(int slot) {
        if (!hasBase) throw new IllegalStateException("no base origin yet");
        int[] o = IslandSlots.offset(slot);
        return new int[]{bx + o[0], by, bz + o[1]};
    }

    /**
     * The owner's entry; on the first call allocates the next slot (saving the base from {@code base*} if this is the
     * first allocation) with the grid point as its provisional origin. Rejoin returns the same entry. Throws
     * IllegalStateException if the new island box would overlap another one (never happens on the grid).
     */
    public Entry allocate(String owner, int baseX, int baseY, int baseZ) {
        Entry e = get(owner);
        if (e != null) return e;
        validOwner(owner);
        if (!hasBase) { hasBase = true; bx = baseX; by = baseY; bz = baseZ; }
        int slot = next;
        int[] g = gridPoint(slot);
        checkNoOverlap(owner, g[0], g[2]);
        next = slot + 1;
        e = new Entry(slot, g[0], g[1], g[2]);
        entries.put(owner, e);
        return e;
    }

    /**
     * Records an island built before slots existed (old saves): the owner takes the next slot index (so that grid
     * point is never handed out again) but keeps the origin where the island already is. No overlap check: the old
     * build is where it is.
     */
    public Entry adoptLegacy(String owner, int x, int y, int z, int baseX, int baseY, int baseZ) {
        Entry e = get(owner);
        if (e != null) return e;
        validOwner(owner);
        if (!hasBase) { hasBase = true; bx = baseX; by = baseY; bz = baseZ; }
        e = new Entry(next++, x, y, z);
        entries.put(owner, e);
        return e;
    }

    /** Sets an owner's final origin (the void layout at the grid point: the fixed island height); keeps the slot. Throws if the box would overlap another. */
    public Entry setOrigin(String owner, int x, int y, int z) {
        Entry e = get(owner);
        if (e == null) throw new IllegalArgumentException("no slot for " + owner);
        checkNoOverlap(owner, x, z);
        Entry moved = new Entry(e.slot(), x, y, z);
        entries.put(owner, moved);
        return moved;
    }

    /** Throws when an island centred on (x, z) would share a column with another owner's island. */
    public void checkNoOverlap(String owner, int x, int z) {
        for (Map.Entry<String, Entry> o : entries.entrySet()) {
            if (o.getKey().equals(owner)) continue;
            if (IslandSlots.boxesOverlap(x, z, o.getValue().x(), o.getValue().z()))
                throw new IllegalStateException("island of " + owner + " at " + x + "," + z + " would overlap the island of "
                    + o.getKey() + " at " + o.getValue().x() + "," + o.getValue().z());
        }
    }

    /** Stores an entry as given (tests, migrations); the next slot index moves past it. No overlap check. */
    public void put(String owner, Entry e) {
        validOwner(owner);
        entries.put(owner, e);
        if (e.slot() >= next) next = e.slot() + 1;
    }

    /** Removes an owner's entry (tests); the slot index is not handed out again. */
    public boolean remove(String owner) { return owner != null && entries.remove(owner) != null; }

    private static void validOwner(String owner) {
        if (owner == null || owner.isBlank() || owner.contains(":") || owner.contains("|") || owner.contains(";"))
            throw new IllegalArgumentException("bad owner id: " + owner);
    }

    // ---- serialisation ----

    public String serialize() {
        StringBuilder b = new StringBuilder("v=1");
        if (hasBase) b.append(";base=").append(bx).append(',').append(by).append(',').append(bz);
        b.append(";next=").append(next);
        b.append(";p=");
        boolean first = true;
        for (Map.Entry<String, Entry> e : entries.entrySet()) {
            if (!first) b.append('|');
            first = false;
            Entry v = e.getValue();
            b.append(e.getKey()).append(':').append(v.slot()).append(':').append(v.x()).append(',').append(v.y()).append(',').append(v.z());
        }
        return b.toString();
    }

    /** Parses {@link #serialize()} output; unknown keys are ignored, malformed values throw IllegalArgumentException. */
    public static IslandSlotBook parse(String s) {
        IslandSlotBook book = new IslandSlotBook();
        if (s == null || s.isBlank()) return book;
        for (String part : s.split(";")) {
            int eq = part.indexOf('=');
            if (eq < 0) throw new IllegalArgumentException("bad island book entry: " + part);
            String k = part.substring(0, eq), v = part.substring(eq + 1);
            switch (k) {
                case "base" -> {
                    int[] c = xyz(v);
                    book.hasBase = true; book.bx = c[0]; book.by = c[1]; book.bz = c[2];
                }
                case "next" -> book.next = Integer.parseInt(v);
                case "p" -> {
                    if (v.isEmpty()) break;
                    for (String item : v.split("\\|")) {
                        String[] f = item.split(":");
                        if (f.length != 3) throw new IllegalArgumentException("bad island entry: " + item);
                        int[] c = xyz(f[2]);
                        book.entries.put(f[0], new Entry(Integer.parseInt(f[1]), c[0], c[1], c[2]));
                    }
                }
                default -> { }
            }
        }
        for (Entry e : book.entries.values())
            if (e.slot() >= book.next) book.next = e.slot() + 1; // never hand out a taken slot
        return book;
    }

    private static int[] xyz(String v) {
        String[] c = v.split(",");
        if (c.length != 3) throw new IllegalArgumentException("bad position: " + v);
        return new int[]{Integer.parseInt(c[0]), Integer.parseInt(c[1]), Integer.parseInt(c[2])};
    }

    public IslandSlotBook copy() { return parse(serialize()); }

    @Override public boolean equals(Object o) { return o instanceof IslandSlotBook b && b.serialize().equals(serialize()); }
    @Override public int hashCode() { return serialize().hashCode(); }
    @Override public String toString() { return serialize(); }
}
