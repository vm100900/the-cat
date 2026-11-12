package com.thecat.logic;

/**
 * Pure geometry for the starter kit (no Minecraft imports). The island is only ever built in a Skyblock world
 * (see {@link SkyblockRules}): it floats in the void at the fixed height {@link #VOID_FLOOR_Y} at the player's own
 * island slot ({@link #voidLayout}), with nothing below it. There is no surface (normal-world) placement.
 * Given the build origin (sx, sy, sz), where sy is the grass surface layer: a skyblock-style island with a flat
 * grass surface at y = sy over x sx-12..sx+12, z sz-12..sz+12 (ISLAND_HALF = 12) minus the dog block footprint,
 * and a dirt body ISLAND_DEPTH = 10 deep (y sy-1..sy-10) under the whole 25x25. The player, cat and chest stand on
 * the grass at y = sy + 1 near the centre. The 3x3x3 dog block stands alone on the island: x sx+4..sx+6,
 * y sy..sy+2, z sz-1..sz+1, with its air centre at (sx+5, sy+1, sz); its 26 solid cells are the special dog pen
 * dirt ({@link #dogPenCells()}), and its bottom layer replaces the grass there.
 */
public final class StarterLayout {
    public record Cell(int x, int y, int z) {}

    public static final int DOG_CELL = 3;
    /** Gap between the island centre column and the dog block's -X face (dog block starts at sx + 4). */
    public static final int DOG_OFFSET_X = 4;
    /** Island half-width: the grass surface and dirt body span 2 * 12 + 1 = 25 blocks on each side. */
    public static final int ISLAND_HALF = 12;
    /** Island edge length (25). */
    public static final int ISLAND = 2 * ISLAND_HALF + 1;
    /** Dirt body depth under the grass surface (y sy-1 down to sy-10). */
    public static final int ISLAND_DEPTH = 10;
    /** Headroom kept above the surface when clamping the build height (dog block plus a standing player). */
    public static final int HEADROOM = DOG_CELL + 1;

    public final int sx, sy, sz;

    public StarterLayout(int sx, int sy, int sz) { this.sx = sx; this.sy = sy; this.sz = sz; }

    public int dogMinX() { return sx + DOG_OFFSET_X; }
    public int dogMinY() { return sy; }
    public int dogMinZ() { return sz - DOG_CELL / 2; }

    public boolean isInDogCell(int x, int y, int z) {
        return x >= dogMinX() && x < dogMinX() + DOG_CELL && z >= dogMinZ() && z < dogMinZ() + DOG_CELL
            && y >= sy && y < sy + DOG_CELL;
    }

    /** The dog's air cell (the hollow in the middle of the dog block). */
    public boolean isDogHollow(int x, int y, int z) {
        Cell d = dog();
        return x == d.x() && y == d.y() && z == d.z();
    }

    /** Solid dog-block cell (dog block minus the hollow): built from the special dog pen dirt, not vanilla dirt. */
    public boolean isDogPenCell(int x, int y, int z) {
        return isInDogCell(x, y, z) && !isDogHollow(x, y, z);
    }

    /** The 26 solid dog-block cells (3x3x3 minus the hollow), placed as thecat:dog_pen_dirt. */
    public java.util.List<Cell> dogPenCells() {
        java.util.List<Cell> out = new java.util.ArrayList<>();
        for (int x = dogMinX(); x < dogMinX() + DOG_CELL; x++)
            for (int y = dogMinY(); y < dogMinY() + DOG_CELL; y++)
                for (int z = dogMinZ(); z < dogMinZ() + DOG_CELL; z++)
                    if (isDogPenCell(x, y, z)) out.add(new Cell(x, y, z));
        return out;
    }

    /** Inside the island's 25x25 column footprint (any y). */
    public boolean isInIslandFootprint(int x, int z) {
        return Math.abs(x - sx) <= ISLAND_HALF && Math.abs(z - sz) <= ISLAND_HALF;
    }

    /** Grass surface cell: y = sy, inside the 25x25, outside the dog block footprint. */
    public boolean isGrass(int x, int y, int z) {
        return y == sy && isInIslandFootprint(x, z) && !isInDogCell(x, y, z);
    }

    /** Dirt body cell: y sy-1 .. sy-ISLAND_DEPTH under the whole 25x25 footprint (including under the dog block). */
    public boolean isDirtBody(int x, int y, int z) {
        return y < sy && y >= sy - ISLAND_DEPTH && isInIslandFootprint(x, z);
    }

    /** All grass surface cells (25x25 minus the 3x3 dog block footprint = 616). */
    public java.util.List<Cell> grassCells() {
        java.util.List<Cell> out = new java.util.ArrayList<>();
        for (int x = sx - ISLAND_HALF; x <= sx + ISLAND_HALF; x++)
            for (int z = sz - ISLAND_HALF; z <= sz + ISLAND_HALF; z++)
                if (isGrass(x, sy, z)) out.add(new Cell(x, sy, z));
        return out;
    }

    /** All dirt body cells (625 columns x ISLAND_DEPTH = 6250), top layer first. */
    public java.util.List<Cell> dirtBodyCells() { return dirtBodyCells(ISLAND_DEPTH); }

    /** Dirt body cells limited to {@code depth} layers (0..ISLAND_DEPTH), for dimensions whose min Y cuts the island. */
    public java.util.List<Cell> dirtBodyCells(int depth) {
        int d = Math.max(0, Math.min(ISLAND_DEPTH, depth));
        java.util.List<Cell> out = new java.util.ArrayList<>();
        for (int dy = 1; dy <= d; dy++)
            for (int x = sx - ISLAND_HALF; x <= sx + ISLAND_HALF; x++)
                for (int z = sz - ISLAND_HALF; z <= sz + ISLAND_HALF; z++)
                    out.add(new Cell(x, sy - dy, z));
        return out;
    }

    /** Dirt body depth that fits above the dimension floor: min(ISLAND_DEPTH, sy - minY), never negative. */
    public int islandDepthAbove(int minY) { return Math.max(0, Math.min(ISLAND_DEPTH, sy - minY)); }

    /**
     * Skyblock surface height: the island's grass layer sits at y = 64, so the cell where the player
     * stands is y = 65. Matches the vanilla sea level / classic spawn height.
     */
    public static final int VOID_FLOOR_Y = 64;

    /** Fixed-height layout at the world spawn column, clamped into [minY + 1, maxY - HEADROOM] for odd dimensions. */
    public static StarterLayout voidLayout(int spawnX, int spawnZ, int minY, int maxY) {
        int y = Math.max(minY + 1, Math.min(VOID_FLOOR_Y, maxY - HEADROOM));
        return new StarterLayout(spawnX, y, spawnZ);
    }

    /** Blocks checked below the feet for the void-respawn safety test. */
    public static final int SAFE_DROP = 3;

    /** The layout whose player cell (standing on the grass, sy + 1) is the given world spawn. */
    public static StarterLayout fromSpawnCell(int x, int y, int z) { return new StarterLayout(x, y - 1, z); }

    /**
     * Respawn landing is unsafe when no collidable block lies within SAFE_DROP blocks under the
     * feet (the player would fall into the void). The island grass and the dog block count as solid ground,
     * so standing anywhere on the island, or on a bed on solid ground elsewhere, is safe.
     */
    public static boolean isUnsafeLanding(boolean solidWithinSafeDrop) {
        return !solidWithinSafeDrop;
    }


    /**
     * Tree trunk base offset from the build origin: x sx-7, z sz-3, standing on the grass (trunk starts at sy + 1).
     * A vanilla spruce ({@code minecraft:spruce}, the feature a single spruce sapling grows) has foliage radius at
     * most 3, so its blocks stay within x sx-10..sx-4, z sz-6..sz: inside the island, 8+ columns from the dog pen
     * (x sx+4..sx+6) and 3+ columns from the player, cat and chest.
     */
    public static final int TREE_DX = -7;
    public static final int TREE_DZ = -3;
    /** Bounded number of growth attempts, each with its own derived seed. */
    public static final int TREE_ATTEMPTS = 8;

    public int treeX() { return sx + TREE_DX; }
    public int treeZ() { return sz + TREE_DZ; }

    /**
     * TREE_ATTEMPTS growth seeds derived from the world seed and this build origin: deterministic per world and
     * origin, and pairwise distinct (a bijective 64-bit mix of distinct inputs).
     */
    public long[] treeSeeds(long worldSeed) { return treeSeeds(worldSeed, 0); }

    /**
     * Seeds for the {@code resets}-th remake of the island at this origin (0 = the first build, identical to
     * {@link #treeSeeds(long)}). The reset count is mixed into the world seed so each remake grows a different tree.
     */
    public long[] treeSeeds(long worldSeed, int resets) {
        if (resets != 0) worldSeed = mix(worldSeed ^ mix(0xB10D11AEL + resets));
        long base = worldSeed ^ (sx * 0x9E3779B97F4A7C15L) ^ (sy * 0xC2B2AE3D27D4EB4FL) ^ (sz * 0x165667B19E3779F9L);
        long[] out = new long[TREE_ATTEMPTS];
        for (int i = 0; i < TREE_ATTEMPTS; i++) out[i] = mix(base + i * 0x9E3779B97F4A7C15L);
        return out;
    }

    /** SplitMix64 finaliser (a bijection on longs). */
    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /**
     * Height above the grass layer cleared when the island is deleted (bloodline reset): covers the dog pen (3),
     * the chest and any vanilla spruce (about 11 with foliage) with a wide margin.
     */
    public static final int TREE_CLEARANCE_HEIGHT = 24;

    /** Lowest cleared y: the bottom of the dirt body. */
    public int clearMinY() { return sy - ISLAND_DEPTH; }
    /** Highest cleared y (inclusive). */
    public int clearMaxY() { return sy + TREE_CLEARANCE_HEIGHT; }

    /** Inside the island deletion box: 25x25 footprint, y clearMinY..clearMaxY. */
    public boolean isInClearBox(int x, int y, int z) {
        return isInIslandFootprint(x, z) && y >= clearMinY() && y <= clearMaxY();
    }

    public Cell player() { return new Cell(sx, sy + 1, sz); }
    public Cell cat() { return new Cell(sx - 1, sy + 1, sz + 1); }
    public Cell chest() { return new Cell(sx + 1, sy + 1, sz - 1); }
    public Cell dog() { return new Cell(dogMinX() + DOG_CELL / 2, sy + 1, sz); }
}
