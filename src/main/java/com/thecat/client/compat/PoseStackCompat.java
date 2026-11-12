package com.thecat.client.compat;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Quaternionfc;

/**
 * Bridges the PoseStack rotation API change between Minecraft 26.2 and 26.3.
 * 26.2: {@code PoseStack.mulPose(Quaternionfc)}; 26.3: {@code mulPose(Quaternionfc)} was removed in favour of
 * {@code rotate(Quaternionfc)} / {@code rotateDegrees(Axis, float)}. The handle is resolved once at class load.
 */
public final class PoseStackCompat {
	private PoseStackCompat() {}

	private static final MethodHandle ROTATE = resolve();

	private static MethodHandle resolve() {
		MethodHandles.Lookup lookup = MethodHandles.publicLookup();
		MethodType type = MethodType.methodType(void.class, Quaternionfc.class);
		try {
			return lookup.findVirtual(PoseStack.class, "rotate", type); // 26.3
		} catch (ReflectiveOperationException e) {
			try {
				return lookup.findVirtual(PoseStack.class, "mulPose", type); // 26.2
			} catch (ReflectiveOperationException e2) {
				throw new IllegalStateException("thecat: PoseStack has neither rotate(Quaternionfc) nor mulPose(Quaternionfc)", e2);
			}
		}
	}

	/** Same as 26.3's {@code poseStack.rotateDegrees(axis, degrees)}. */
	public static void rotateDegrees(PoseStack poseStack, Axis axis, float degrees) {
		try {
			ROTATE.invoke(poseStack, (Quaternionfc) axis.rotationDegrees(degrees));
		} catch (RuntimeException | Error e) {
			throw e;
		} catch (Throwable t) {
			throw new IllegalStateException(t);
		}
	}
}
