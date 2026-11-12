package com.thecat.client;

import com.thecat.logic.CatEmergePose;
import net.minecraft.client.model.animal.feline.AdultCatModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.CatRenderState;

/**
 * Vanilla adult cat model that adds the CatEmergePose claw-up deltas (front legs, head) on top of the vanilla
 * walking/sitting animation while the special cat emerges. Used for both the body and the collar layer so the
 * gold collar follows the pose. Outside the emerge it is exactly AdultCatModel.
 */
public class SpecialCatModel extends AdultCatModel {
	public SpecialCatModel(ModelPart root) {
		super(root);
	}

	@Override
	public void setupAnim(CatRenderState state) {
		super.setupAnim(state);
		if (!(state instanceof SpecialCatRenderState s) || !s.emerging) return;
		float p = s.emergeProgress;
		rightFrontLeg.xRot += CatEmergePose.frontLegXRot(p, true);
		leftFrontLeg.xRot += CatEmergePose.frontLegXRot(p, false);
		head.xRot += CatEmergePose.headXRot(p);
	}
}
