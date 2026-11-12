package com.thecat.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.thecat.client.compat.PoseStackCompat;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The 26.2/26.3 adapters resolve on the Minecraft version this build compiles against and behave like vanilla. */
class CompatAdaptersTest {
	@Test void poseStackRotateDegreesMatchesAxisRotation() {
		PoseStack ps = new PoseStack();
		PoseStackCompat.rotateDegrees(ps, Axis.XP, 30F);
		Matrix4f expected = new Matrix4f().rotate(Axis.XP.rotationDegrees(30F));
		assertTrue(ps.last().pose().equals(expected, 1e-6F), ps.last().pose() + " != " + expected);
	}

	@Test void treeFeatureRegistryResolves() throws Exception {
		var f = TreeFeatureCompat.class.getDeclaredField("CONFIGURED_FEATURE_REGISTRY");
		f.setAccessible(true);
		Object key = f.get(null);
		assertNotNull(key);
		assertTrue(key.toString().contains("configured_feature") || key.toString().contains("feature"), key.toString());
	}
}
