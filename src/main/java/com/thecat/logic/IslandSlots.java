package com.thecat.logic;

/**
 * Pure island grid (no Minecraft imports). Every player gets their own island slot: slot 0 sits at the base origin
 * (the world spawn column when the first island was built), later slots follow a square spiral on a grid whose pitch
 * is {@link #ISLAND_SPACING}. Consecutive slots are edge-adjacent grid cells, the first 8 slots surround slot 0
 * (diagonals included) and two distinct slots are never closer than one pitch.
 * <p>
 * Spiral order (grid cells): 0 (0,0), 1 (1,0), 2 (1,1), 3 (0,1), 4 (-1,1), 5 (-1,0), 6 (-1,-1), 7 (0,-1), 8 (1,-1),
 * 9 (2,-1), ... Ring k (k >= 1) starts at index (2k-1)^2 at cell (k, -(k-1)) and walks up, left, down, right.
 */
public final class IslandSlots {
    /** Grid pitch in blocks between neighbouring island centres. */
    public static final int ISLAND_SPACING = 64;
    /** Island edge length (StarterLayout.ISLAND, 25). */
    public static final int ISLAND_WIDTH = StarterLayout.ISLAND;
    /** Open space between two neighbouring islands (64 - 25 = 39 blocks): a buildable bridge. */
    public static final int ISLAND_GAP = ISLAND_SPACING - ISLAND_WIDTH;

    static {
        if (!pitchSeparatesBoxes()) throw new IllegalStateException("ISLAND_SPACING must exceed the island width");
    }

    private IslandSlots() {}

    /**
     * True when two islands on neighbouring grid points can never share a column: pitch > ISLAND_WIDTH - 1 (the island
     * boxes are ISLAND_WIDTH wide). Islands are always built exactly on their grid point (void worlds only).
     */
    public static boolean pitchSeparatesBoxes() {
        return ISLAND_SPACING > ISLAND_WIDTH - 1;
    }

    /** Grid cell (gx, gz) of a slot. */
    public static int[] cell(int slot) {
        if (slot < 0) throw new IllegalArgumentException("negative slot " + slot);
        if (slot == 0) return new int[]{0, 0};
        int k = ring(slot);
        int i = slot - (2 * k - 1) * (2 * k - 1); // 0 .. 8k-1 along the ring
        int x = k, z = -(k - 1);
        int up = 2 * k - 1;
        if (i < up) return new int[]{x, z + i};
        i -= up; z += up;               // now at (k, k)
        if (i < 2 * k) return new int[]{x - i, z};
        i -= 2 * k; x -= 2 * k;          // now at (-k, k)
        if (i < 2 * k) return new int[]{x, z - i};
        i -= 2 * k; z -= 2 * k;          // now at (-k, -k)
        return new int[]{x + i, z};      // i < 2k + 1 ends at (k, -k)
    }

    /** Ring of a slot: the smallest k with slot < (2k+1)^2. */
    static int ring(int slot) {
        int k = (int) Math.floor((Math.sqrt(slot + 1.0) - 1) / 2);
        while ((2L * k + 1) * (2L * k + 1) <= slot) k++;
        while (k > 0 && (2L * k - 1) * (2L * k - 1) > slot) k--;
        return k;
    }

    /** Block offset (dx, dz) of a slot's grid point from the base origin. */
    public static int[] offset(int slot) {
        int[] c = cell(slot);
        return new int[]{c[0] * ISLAND_SPACING, c[1] * ISLAND_SPACING};
    }

    /** Inverse of {@link #offset}: the slot whose grid point is (dx, dz), or -1 when it is not a grid point. */
    public static int slotAt(int dx, int dz) {
        if (Math.floorMod(dx, ISLAND_SPACING) != 0 || Math.floorMod(dz, ISLAND_SPACING) != 0) return -1;
        int gx = Math.floorDiv(dx, ISLAND_SPACING), gz = Math.floorDiv(dz, ISLAND_SPACING);
        int k = Math.max(Math.abs(gx), Math.abs(gz));
        if (k == 0) return 0;
        int start = (2 * k - 1) * (2 * k - 1);
        for (int s = start; s < (2 * k + 1) * (2 * k + 1); s++) {
            int[] c = cell(s);
            if (c[0] == gx && c[1] == gz) return s;
        }
        throw new IllegalStateException("grid cell not on its ring: " + gx + "," + gz);
    }

    /** True when two island boxes centred on columns (ax, az) and (bx, bz) share at least one column. */
    public static boolean boxesOverlap(int ax, int az, int bx, int bz) {
        return Math.abs(ax - bx) < ISLAND_WIDTH && Math.abs(az - bz) < ISLAND_WIDTH;
    }
}
