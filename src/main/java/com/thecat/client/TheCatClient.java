package com.thecat.client;

import com.thecat.TheCatMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class TheCatClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRendererRegistry.register(TheCatMod.SPECIAL_CAT, SpecialCatRenderer::new);
		EntityRendererRegistry.register(TheCatMod.HOSTILE_DOG, HostileDogRenderer::new);
		EntityRendererRegistry.register(TheCatMod.BLOODLINE_CAT, net.minecraft.client.renderer.entity.CatRenderer::new);
		net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry.getInstance()
			.register(TheCatMod.SLEEP_Z, SleepZParticle.Provider::new);
	}
}
