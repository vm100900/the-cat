package com.thecat;

import com.thecat.entity.HostileDogEntity;
import com.thecat.entity.SpecialCatEntity;
import com.thecat.event.SleepPrizeHandler;
import com.thecat.event.StarterKitHandler;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public class TheCatMod implements ModInitializer {
	public static final String MOD_ID = "thecat";
	public static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(MOD_ID);

	private static final ResourceKey<EntityType<?>> SPECIAL_CAT_KEY =
		ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(MOD_ID, "special_cat"));

	public static final EntityType<SpecialCatEntity> SPECIAL_CAT = Registry.register(
		BuiltInRegistries.ENTITY_TYPE, SPECIAL_CAT_KEY,
		EntityType.Builder.of(SpecialCatEntity::new, MobCategory.CREATURE)
			.sized(0.6F, 0.7F)
			.noLootTable()
			.build(SPECIAL_CAT_KEY));

	private static final ResourceKey<EntityType<?>> HOSTILE_DOG_KEY =
		ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(MOD_ID, "hostile_dog"));

	public static final EntityType<HostileDogEntity> HOSTILE_DOG = Registry.register(
		BuiltInRegistries.ENTITY_TYPE, HOSTILE_DOG_KEY,
		EntityType.Builder.of(HostileDogEntity::new, MobCategory.CREATURE)
			.sized(0.6F, 0.85F)
			.noLootTable()
			.build(HOSTILE_DOG_KEY));

	private static final ResourceKey<EntityType<?>> BLOODLINE_CAT_KEY =
		ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(MOD_ID, "bloodline_cat"));

	/** Mortal vanilla-looking cats that carry the bloodline after the special cat dies (size as vanilla cat). */
	public static final EntityType<com.thecat.entity.BloodlineCatEntity> BLOODLINE_CAT = Registry.register(
		BuiltInRegistries.ENTITY_TYPE, BLOODLINE_CAT_KEY,
		EntityType.Builder.of(com.thecat.entity.BloodlineCatEntity::new, MobCategory.CREATURE)
			.sized(0.6F, 0.7F)
			.clientTrackingRange(8)
			.build(BLOODLINE_CAT_KEY));

	/** 'Zz' particle above the sleeping dog (client provider in TheCatClient, sprite in assets/thecat/particles/sleep_z.json). */
	public static final net.minecraft.core.particles.SimpleParticleType SLEEP_Z = Registry.register(
		BuiltInRegistries.PARTICLE_TYPE, Identifier.fromNamespaceAndPath(MOD_ID, "sleep_z"),
		net.fabricmc.fabric.api.particle.v1.FabricParticleTypes.simple());

	@Override
	public void onInitialize() {
		com.thecat.block.ModBlocks.init();
		FabricDefaultAttributeRegistry.register(SPECIAL_CAT, SpecialCatEntity.createSpecialCatAttributes());
		FabricDefaultAttributeRegistry.register(HOSTILE_DOG, HostileDogEntity.createHostileDogAttributes());
		FabricDefaultAttributeRegistry.register(BLOODLINE_CAT, net.minecraft.world.entity.animal.feline.Cat.createAttributes());
		SleepPrizeHandler.register();
		StarterKitHandler.register();
		com.thecat.event.BloodlineHandler.register();
		com.thecat.event.IslandRegistry.register();
	}
}
