package com.thecat.client;

import com.thecat.logic.DogSleepPose;
import net.minecraft.client.model.animal.wolf.AdultWolfModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.WolfRenderState;

/** Adult wolf model that blends into the DogSleepPose lying pose (with breathing) while asleep. */
public class HostileDogModel extends AdultWolfModel {
	private final ModelPart mane;

	public HostileDogModel(ModelPart root) {
		super(root);
		this.mane = root.getChild("upper_body");
	}

	@Override
	public void setupAnim(WolfRenderState state) {
		super.setupAnim(state);
		if (!(state instanceof HostileDogRenderState s) || s.sleepProgress <= 0) return;
		float p = s.sleepProgress;
		float breath = DogSleepPose.breathOffset(s.ageInTicks) * p;
		apply(body, DogSleepPose.BODY, p, breath);
		apply(mane, DogSleepPose.MANE, p, breath);
		apply(head, DogSleepPose.HEAD, p, breath * DogSleepPose.HEAD_BREATH_FACTOR);
		apply(rightFrontLeg, DogSleepPose.RIGHT_FRONT_LEG, p, 0);
		apply(leftFrontLeg, DogSleepPose.LEFT_FRONT_LEG, p, 0);
		apply(rightHindLeg, DogSleepPose.RIGHT_HIND_LEG, p, 0);
		apply(leftHindLeg, DogSleepPose.LEFT_HIND_LEG, p, 0);
		apply(tail, DogSleepPose.TAIL, p, 0);
	}

	private static void apply(ModelPart part, DogSleepPose.Part target, float p, float extraY) {
		DogSleepPose.Part b = DogSleepPose.blend(target, part.xRot, part.yRot, part.zRot, p);
		part.x += b.dx();
		part.y += b.dy() + extraY;
		part.z += b.dz();
		part.xRot = b.xRot();
		part.yRot = b.yRot();
		part.zRot = b.zRot();
	}
}
