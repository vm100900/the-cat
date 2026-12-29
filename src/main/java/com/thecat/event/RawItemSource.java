package com.thecat.event;

import com.thecat.logic.RawItemFilter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Minecraft-facing adapter for {@link RawItemFilter}: reads the server's real crafting recipes
 * ({@code RecipeManager#getRecipes()} filtered to {@code RecipeType.CRAFTING}), the {@code minecraft:logs} item tag
 * and the vanilla creative tabs, and returns the raw wildcard items.
 */
public final class RawItemSource {
	private RawItemSource() {}

	public static List<Item> build(MinecraftServer server) {
		List<String> all = new ArrayList<>();
		Set<String> logs = new HashSet<>();
		for (Item item : BuiltInRegistries.ITEM) {
			if (item == Items.AIR) continue;
			String id = idOf(item);
			all.add(id);
			if (BuiltInRegistries.ITEM.wrapAsHolder(item).is(ItemTags.LOGS)) logs.add(id);
		}
		if (!ItemTags.LOGS.location().toString().equals(RawItemFilter.LOG_TAG))
			throw new IllegalStateException("log tag id mismatch: " + ItemTags.LOGS.location());
		List<RawItemFilter.Recipe> recipes = craftingRecipes(server);
		Set<String> survival = survivalTabItems(server);
		List<Item> out = new ArrayList<>();
		for (String id : RawItemFilter.select(all, recipes, survival, logs))
			out.add(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
		return List.copyOf(out);
	}

	static String idOf(Item item) { return BuiltInRegistries.ITEM.getKey(item).toString(); }

	/**
	 * Every recipe of type {@code RecipeType.CRAFTING} (shaped, shapeless, transmute, decorated pot, special ones)
	 * plus smithing-table upgrade recipes ({@link SmithingTransformRecipe}, e.g. diamond gear to netherite gear;
	 * cosmetic {@code SmithingTrimRecipe} is excluded so existing armor types stay untouched).
	 * Slots come from {@code Recipe#placementInfo().ingredients()} (an {@link Ingredient} expands its tag via
	 * {@code Ingredient#items()}); when a recipe is not placeable (special recipes) the slots come from its shaped or
	 * shapeless {@link RecipeDisplay}. Results come from {@code RecipeDisplay#result()} resolved with the overworld's
	 * {@code SlotDisplayContext}; a recipe without a resolvable result adds nothing.
	 */
	static List<RawItemFilter.Recipe> craftingRecipes(MinecraftServer server) {
		ContextMap ctx = SlotDisplayContext.fromLevel(server.overworld());
		List<RawItemFilter.Recipe> out = new ArrayList<>();
		for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
			Recipe<?> recipe = holder.value();
			if (recipe.getType() != RecipeType.CRAFTING && !(recipe instanceof SmithingTransformRecipe)) continue;
			List<Set<String>> placementSlots = null;
			PlacementInfo placement = recipe.placementInfo();
			if (!placement.isImpossibleToPlace()) {
				placementSlots = new ArrayList<>();
				for (Ingredient ing : placement.ingredients()) {
					Set<String> slot = new LinkedHashSet<>();
					ing.items().forEach(h -> slot.add(idOf(h.value())));
					if (!slot.isEmpty()) placementSlots.add(slot);
				}
			}
			for (RecipeDisplay display : recipe.display()) {
				List<Set<String>> slots = placementSlots;
				if (slots == null) {
					List<SlotDisplay> ds = display instanceof ShapedCraftingRecipeDisplay s ? s.ingredients()
						: display instanceof ShapelessCraftingRecipeDisplay s ? s.ingredients() : List.of();
					slots = new ArrayList<>();
					for (SlotDisplay d : ds) {
						Set<String> slot = new LinkedHashSet<>();
						for (ItemStack st : d.resolveForStacks(ctx)) if (!st.isEmpty()) slot.add(idOf(st.getItem()));
						if (!slot.isEmpty()) slots.add(slot);
					}
				}
				for (ItemStack res : display.result().resolveForStacks(ctx)) {
					if (res.isEmpty()) continue;
					out.add(new RawItemFilter.Recipe(slots, idOf(res.getItem()), res.getCount()));
				}
			}
		}
		return out;
	}

	/**
	 * Items shown in at least one vanilla creative tab other than {@code CreativeModeTabs.OP_BLOCKS} and
	 * {@code CreativeModeTabs.SPAWN_EGGS} (category tabs only; search, hotbar and inventory are skipped). Each tab's
	 * own {@code displayItemsGenerator} is run into a private collector, so the shared tab contents the client screen
	 * uses are never rebuilt or touched from the server thread.
	 */
	static Set<String> survivalTabItems(MinecraftServer server) {
		var tabs = BuiltInRegistries.CREATIVE_MODE_TAB;
		var params = new CreativeModeTab.ItemDisplayParameters(server.getWorldData().enabledFeatures(), false,
			server.registryAccess());
		Field gen;
		try {
			gen = CreativeModeTab.class.getDeclaredField("displayItemsGenerator");
			gen.setAccessible(true);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("CreativeModeTab.displayItemsGenerator not found", e);
		}
		Set<String> out = new HashSet<>();
		for (var entry : tabs.entrySet()) {
			var key = entry.getKey();
			CreativeModeTab tab = entry.getValue();
			if (tab.getType() != CreativeModeTab.Type.CATEGORY) continue;
			if (key.equals(CreativeModeTabs.OP_BLOCKS) || key.equals(CreativeModeTabs.SPAWN_EGGS)) continue;
			try {
				CreativeModeTab.DisplayItemsGenerator g = (CreativeModeTab.DisplayItemsGenerator) gen.get(tab);
				g.accept(params, (stack, vis) -> { if (!stack.isEmpty()) out.add(idOf(stack.getItem())); });
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
		if (out.isEmpty()) throw new IllegalStateException("no creative tab items found");
		return out;
	}
}
