package com.thecat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.animal.feline.AbstractFelineModel;
import net.minecraft.client.model.animal.feline.BabyCatModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;

/** Copy of vanilla CatCollarLayer whose adult collar model is SpecialCatModel, so the collar follows the emerge pose. */
public class SpecialCatCollarLayer extends RenderLayer<CatRenderState, AbstractFelineModel<CatRenderState>> {
	private static final Identifier COLLAR = Identifier.withDefaultNamespace("textures/entity/cat/cat_collar.png");
	private static final Identifier BABY_COLLAR = Identifier.withDefaultNamespace("textures/entity/cat/cat_collar_baby.png");
	private final SpecialCatModel adultModel;
	private final BabyCatModel babyModel;

	public SpecialCatCollarLayer(RenderLayerParent<CatRenderState, AbstractFelineModel<CatRenderState>> parent, EntityModelSet models) {
		super(parent);
		this.adultModel = new SpecialCatModel(models.bakeLayer(ModelLayers.CAT_COLLAR));
		this.babyModel = new BabyCatModel(models.bakeLayer(ModelLayers.CAT_BABY_COLLAR));
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, CatRenderState state, float yRot, float xRot) {
		DyeColor color = state.collarColor;
		if (color == null) return;
		if (state.isBaby) {
			coloredCutoutModelCopyLayerRender(babyModel, BABY_COLLAR, poseStack, collector, light, state, color.getTextureDiffuseColor(), 1);
		} else {
			coloredCutoutModelCopyLayerRender(adultModel, COLLAR, poseStack, collector, light, state, color.getTextureDiffuseColor(), 1);
		}
	}
}
