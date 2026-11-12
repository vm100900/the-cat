package com.thecat.compat;

import java.lang.reflect.Method;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;

/**
 * Bridges the configured-feature API change between Minecraft 26.2 and 26.3.
 * <ul>
 * <li>26.2: configured features live in {@code Registries.CONFIGURED_FEATURE} as {@code ConfiguredFeature<?, ?>},
 * {@code TreeFeatures.SPRUCE} is a {@code ResourceKey<ConfiguredFeature<?, ?>>}.</li>
 * <li>26.3: {@code ConfiguredFeature} is gone; configured features are {@code Feature} values in
 * {@code Registries.FEATURE}, {@code TreeFeatures.SPRUCE} is a {@code ResourceKey<Feature>}.</li>
 * </ul>
 * Both expose {@code boolean place(WorldGenLevel, ChunkGenerator, RandomSource, BlockPos)}. The registry key is
 * chosen once at class load; {@code place} is resolved reflectively on the looked-up value.
 */
public final class TreeFeatureCompat {
	private TreeFeatureCompat() {}

	/** The registry holding configured features on the running Minecraft version. */
	private static final ResourceKey<? extends Registry<?>> CONFIGURED_FEATURE_REGISTRY = resolveRegistry();

	private static ResourceKey<? extends Registry<?>> resolveRegistry() {
		try {
			// 26.2 and older
			return (ResourceKey<? extends Registry<?>>) Registries.class.getField("CONFIGURED_FEATURE").get(null);
		} catch (NoSuchFieldException e) {
			try {
				// 26.3: Registries.FEATURE holds the configured features
				return (ResourceKey<? extends Registry<?>>) Registries.class.getField("FEATURE").get(null);
			} catch (ReflectiveOperationException e2) {
				throw new IllegalStateException("thecat: no configured-feature registry found", e2);
			}
		} catch (IllegalAccessException e) {
			throw new IllegalStateException("thecat: cannot read Registries.CONFIGURED_FEATURE", e);
		}
	}

	/** Looks up a configured feature by key; null when it is not registered. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static Object lookup(ServerLevel level, ResourceKey<?> key) {
		Registry registry = level.registryAccess().lookupOrThrow((ResourceKey) CONFIGURED_FEATURE_REGISTRY);
		return registry.getValue((ResourceKey) key);
	}

	/** Places a configured feature obtained from {@link #lookup}. */
	public static boolean place(Object feature, WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos pos) {
		try {
			Method m = feature.getClass().getMethod("place", WorldGenLevel.class, ChunkGenerator.class, RandomSource.class, BlockPos.class);
			return (boolean) m.invoke(feature, level, generator, random, pos);
		} catch (java.lang.reflect.InvocationTargetException e) {
			if (e.getCause() instanceof RuntimeException r) throw r;
			if (e.getCause() instanceof Error err) throw err;
			throw new IllegalStateException(e.getCause());
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("thecat: configured feature has no place(...) method: " + feature.getClass(), e);
		}
	}
}
