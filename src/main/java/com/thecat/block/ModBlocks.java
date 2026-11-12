package com.thecat.block;

import com.thecat.TheCatMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * Mod blocks. {@code thecat:dog_pen_dirt}: the dog's starter cell. Looks, sounds and mines like vanilla dirt
 * (full copy of the dirt properties, vanilla dirt model), but the dog needs ChewRules.PEN_DIRT_TICKS to chew it,
 * it has no block item and its loot table (data/thecat/loot_table/blocks/dog_pen_dirt.json) is empty.
 */
public final class ModBlocks {
	public static final ResourceKey<Block> DOG_PEN_DIRT_KEY =
		ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(TheCatMod.MOD_ID, "dog_pen_dirt"));

	public static final Block DOG_PEN_DIRT = Registry.register(BuiltInRegistries.BLOCK, DOG_PEN_DIRT_KEY,
		new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.DIRT).setId(DOG_PEN_DIRT_KEY)));

	private ModBlocks() {}

	/** Forces class loading (registration) from the mod initializer. */
	public static void init() {}
}
