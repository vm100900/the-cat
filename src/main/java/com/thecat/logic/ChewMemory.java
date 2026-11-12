package com.thecat.logic;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure per-dog chew progress memory (no Minecraft imports). Progress on a block position is kept for as long as the
 * block there stays the same block id: stopping, switching to another block, sleeping and reloading never lose it.
 * It is dropped only when the block breaks or a different block is found at that position. At most
 * {@link #MAX_ENTRIES} positions are remembered; the least recently chewed one is evicted first.
 * <p>
 * Serialised as {@code pos,id,progress} entries joined by ';' in eviction order (oldest first). An empty id means
 * "unknown" (an old save that stored only a position and progress) and is adopted on the next chew of that position.
 */
public final class ChewMemory {
    public static final int MAX_ENTRIES = 16;

    private record Entry(String blockId, int progress) {}

    /** Insertion order = recency order (advance re-inserts), so the first key is the oldest. */
    private final LinkedHashMap<Long, Entry> entries = new LinkedHashMap<>();

    /** One more chew tick on {@code pos} holding {@code blockId}; returns the new total progress. */
    public int advance(long pos, String blockId) {
        Entry e = entries.remove(pos);
        int p = (e == null || !(e.blockId.isEmpty() || e.blockId.equals(blockId))) ? 1 : e.progress + 1;
        entries.put(pos, new Entry(blockId, p));
        while (entries.size() > MAX_ENTRIES) entries.remove(entries.keySet().iterator().next());
        return p;
    }

    /** Stored progress for {@code pos} if the stored block id matches (or is unknown), else 0. */
    public int progress(long pos, String blockId) {
        Entry e = entries.get(pos);
        return e == null || !(e.blockId.isEmpty() || e.blockId.equals(blockId)) ? 0 : e.progress;
    }

    /** Stored progress for {@code pos} regardless of block id (0 when absent). */
    public int progress(long pos) {
        Entry e = entries.get(pos);
        return e == null ? 0 : e.progress;
    }

    /** The stored block id for {@code pos}, or null when absent. */
    public String blockId(long pos) {
        Entry e = entries.get(pos);
        return e == null ? null : e.blockId;
    }

    public void forget(long pos) { entries.remove(pos); }

    public int size() { return entries.size(); }

    public Iterable<Long> positions() { return java.util.List.copyOf(entries.keySet()); }

    /** Seeds an entry (old saves: unknown id); ignored for non-positive progress. */
    public void put(long pos, String blockId, int progress) {
        if (progress <= 0) return;
        entries.remove(pos);
        entries.put(pos, new Entry(blockId == null ? "" : blockId, progress));
        while (entries.size() > MAX_ENTRIES) entries.remove(entries.keySet().iterator().next());
    }

    public String serialize() {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Long, Entry> e : entries.entrySet()) {
            if (b.length() > 0) b.append(';');
            b.append(e.getKey()).append(',').append(e.getValue().blockId).append(',').append(e.getValue().progress);
        }
        return b.toString();
    }

    /** Parses {@link #serialize()} output; malformed entries are skipped (chew progress is not worth failing a load). */
    public static ChewMemory parse(String s) {
        ChewMemory m = new ChewMemory();
        if (s == null || s.isBlank()) return m;
        for (String part : s.split(";")) {
            String[] f = part.split(",", -1);
            if (f.length != 3) continue;
            try {
                m.put(Long.parseLong(f[0]), f[1], Integer.parseInt(f[2]));
            } catch (NumberFormatException ignored) {
                // skip
            }
        }
        return m;
    }
}
