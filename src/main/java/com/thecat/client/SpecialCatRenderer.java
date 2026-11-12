package com.thecat.client;

import com.thecat.client.compat.PoseStackCompat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.thecat.client.mixin.AgeableMobRendererAccessor;
import com.thecat.entity.SpecialCatEntity;
import com.thecat.logic.CatEmerge;
import com.thecat.logic.CatEmergePose;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.CatRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.world.entity.animal.feline.Cat;

/**
 * Vanilla cat renderer (texture, scale, name tag unchanged) whose adult model and collar are SpecialCatModel:
 * while the special cat emerges the model rises out of the block it stands on (eased, with a settle bob), pitched
 * nose-up around the hind legs, clawing with the front legs and the head tilted up (CatEmergePose).
 */
public class SpecialCatRenderer extends CatRenderer {
	/** Pitch pivot: hind leg pivot z (5 px) in blocks, pose space before the model flip (z is not flipped). */
	private static final float PITCH_PIVOT_Z = 5F / 16F;

	@SuppressWarnings("this-escape")
	public SpecialCatRenderer(EntityRendererProvider.Context context) {
		super(context);
		SpecialCatModel model = new SpecialCatModel(context.bakeLayer(ModelLayers.CAT));
		((AgeableMobRendererAccessor) this).thecat$setAdultModel(model);
		this.model = model;
		// Replace the vanilla collar layer (its own AdultCatModel would not follow the pose).
		this.layers.clear();
		this.addLayer(new SpecialCatCollarLayer(this, context.getModelSet()));
	}

	@Override
	public CatRenderState createRenderState() {
		return new SpecialCatRenderState();
	}

	@Override
	public void extractRenderState(Cat cat, CatRenderState state, float partialTick) {
		super.extractRenderState(cat, state, partialTick);
		if (!(state instanceof SpecialCatRenderState s)) return;
		boolean emerging = cat instanceof SpecialCatEntity sc && sc.isEmerging();
		s.emerging = emerging;
		if (emerging) {
			float p = CatEmerge.progress(((SpecialCatEntity) cat).getEmergeTicks(), partialTick);
			s.emergeProgress = p;
			s.emergeOffset = CatEmergePose.verticalOffset(p, cat.getBbHeight());
			s.emergePitch = CatEmergePose.bodyPitchDegrees(p);
		} else {
			s.emergeProgress = 1F;
			s.emergeOffset = 0F;
			s.emergePitch = 0F;
		}
	}

	@Override
	protected void setupRotations(CatRenderState state, PoseStack poseStack, float bodyRot, float scale) {
		SpecialCatRenderState s = state instanceof SpecialCatRenderState x && x.emerging ? x : null;
		// Runs after the pose stack was scaled by the entity scale: divide to move in whole blocks.
		if (s != null && s.emergeOffset != 0F) {
			poseStack.translate(0F, s.emergeOffset / (state.scale == 0F ? 1F : state.scale), 0F);
		}
		super.setupRotations(state, poseStack, bodyRot, scale);
		if (s != null && s.emergePitch != 0F) {
			// The nose is at -z here; +X rotation lifts it. Pivot around the hind legs.
			poseStack.translate(0F, 0F, PITCH_PIVOT_Z);
			PoseStackCompat.rotateDegrees(poseStack, Axis.XP, s.emergePitch);
			poseStack.translate(0F, 0F, -PITCH_PIVOT_Z);
		}
	}
}
