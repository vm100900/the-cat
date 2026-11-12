package com.thecat.client;

import net.minecraft.client.renderer.entity.state.WolfRenderState;

/** Wolf render state plus the eased 0..1 lying-pose progress of the sleeping hostile dog. */
public class HostileDogRenderState extends WolfRenderState {
	public float sleepProgress;
}
