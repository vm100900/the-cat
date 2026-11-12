package com.thecat.logic;

/**
 * Pure death-respawn decision for a player with their own island (no Minecraft imports). Only ever asked in a Skyblock
 * world (the island floats over the void), so there is no normal-world variant.
 * <ul>
 *   <li>No island yet: never touched.</li>
 *   <li>The landing has no ground within StarterLayout.SAFE_DROP (the void): to the own standing cell.</li>
 *   <li>Already on the own island: left alone.</li>
 *   <li>Respawn point is the personal island point (or none, e.g. the bed was lost) but the player landed elsewhere
 *       (vanilla fell back to the world spawn, which may be another player's island): to the own standing cell.</li>
 *   <li>Otherwise (a bed or anchor elsewhere, safe landing): left alone, vanilla behaviour.</li>
 * </ul>
 */
public final class IslandRespawn {
    private IslandRespawn() {}

    public static boolean moveToOwnIsland(boolean hasIsland, boolean unsafeLanding,
                                          boolean onOwnIsland, boolean personalOrNoRespawnPoint) {
        if (!hasIsland) return false;
        if (unsafeLanding) return true;
        if (onOwnIsland) return false;
        return personalOrNoRespawnPoint;
    }
}
