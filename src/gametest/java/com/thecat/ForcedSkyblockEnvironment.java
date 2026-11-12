package com.thecat;

import com.mojang.serialization.MapCodec;
import com.thecat.event.SkyblockWorld;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;

/**
 * Test environment type {@code thecat:forced_skyblock}: while a batch of this environment runs, the mod's Skyblock gate
 * ({@link SkyblockWorld#isSkyblock}) is forced to true, and its teardown puts the previous value back (null = the real
 * detection). The gametest world itself is an ordinary flat world, so every other test sees the real, false gate.
 * The vanilla runner groups tests into batches by environment and runs batches one after another, so a forced batch
 * never overlaps a test that expects the real gate. Environments using it (src/gametest/resources/data/thecat/
 * test_environment): {@code thecat:forced_skyblock} (the existing island, bloodline and reset flows) and
 * {@code thecat:forced_skyblock_solo} (the real first-join build, which needs the world-level island book to itself).
 */
public record ForcedSkyblockEnvironment() implements TestEnvironmentDefinition<Boolean> {
	public static final MapCodec<ForcedSkyblockEnvironment> CODEC = MapCodec.unit(ForcedSkyblockEnvironment::new);

	static void register() {
		Registry.register(BuiltInRegistries.TEST_ENVIRONMENT_DEFINITION_TYPE,
			Identifier.fromNamespaceAndPath(TheCatMod.MOD_ID, "forced_skyblock"), CODEC);
	}

	@Override
	public Boolean setup(ServerLevel level) {
		Boolean before = SkyblockWorld.forcedForTest();
		SkyblockWorld.forceForTest(Boolean.TRUE);
		return before;
	}

	@Override
	public void teardown(ServerLevel level, Boolean before) {
		SkyblockWorld.forceForTest(before);
	}

	@Override
	public MapCodec<ForcedSkyblockEnvironment> codec() {
		return CODEC;
	}
}
