package com.thecat.client;

import com.thecat.client.mixin.AgeableMobRendererAccessor;
import com.thecat.entity.HostileDogEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.WolfRenderer;
import net.minecraft.client.renderer.entity.state.WolfRenderState;
import net.minecraft.world.entity.animal.wolf.Wolf;

/**
 * Vanilla wolf renderer (textures, collar, armor layers, baby model unchanged) whose adult model is
 * HostileDogModel, which lies the dog down while the synced asleep flag is set.
 */
public class HostileDogRenderer extends WolfRenderer {
	@SuppressWarnings("this-escape")
	public HostileDogRenderer(EntityRendererProvider.Context context) {
		super(context);
		HostileDogModel model = new HostileDogModel(context.bakeLayer(ModelLayers.WOLF));
		((AgeableMobRendererAccessor) this).thecat$setAdultModel(model);
		this.model = model;
	}

	@Override
	public WolfRenderState createRenderState() {
		return new HostileDogRenderState();
	}

	@Override
	public void extractRenderState(Wolf wolf, WolfRenderState state, float partialTick) {
		super.extractRenderState(wolf, state, partialTick);
		if (wolf instanceof HostileDogEntity dog && state instanceof HostileDogRenderState s) {
			s.sleepProgress = dog.getSleepPoseProgress(partialTick);
			// Lying pose replaces the sitting pose: blend from the standing pose instead.
			if (s.sleepProgress > 0) s.isSitting = false;
		}
	}
}
