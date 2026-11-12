package com.thecat;

import com.thecat.event.StarterKitHandler;
import net.fabricmc.api.ModInitializer;

/**
 * Gametest-mod initializer (not a test class): turns off the first-join starter kit, which would otherwise build an
 * island at the world spawn for every in-level mock player (makeMockServerPlayerInLevel goes through the join event)
 * and bury tests placed there. Also registers the {@link ForcedSkyblockEnvironment} test environment type.
 */
public class GameTestSetup implements ModInitializer {
	@Override
	public void onInitialize() {
		StarterKitHandler.disableJoinKitForGameTests();
		ForcedSkyblockEnvironment.register();
	}
}
