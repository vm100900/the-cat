package com.thecat.client;

import net.minecraft.client.renderer.entity.state.CatRenderState;

/** Cat render state plus the emerge data of the rescued special cat. */
public class SpecialCatRenderState extends CatRenderState {
	public boolean emerging;
	/** Linear emerge progress 0..1 (CatEmerge.progress), 1 when not emerging. */
	public float emergeProgress = 1F;
	/** Model vertical offset in blocks (<= 0): eased rise plus the settle bob. */
	public float emergeOffset;
	/** Body nose-up pitch in degrees. */
	public float emergePitch;
}
