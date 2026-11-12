package com.thecat.client.mixin;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Client-only: lets HostileDogRenderer swap the private final adult model WolfRenderer hardcodes. */
@Mixin(AgeableMobRenderer.class)
public interface AgeableMobRendererAccessor {
	@Mutable
	@Accessor("adultModel")
	void thecat$setAdultModel(EntityModel<?> model);
}
