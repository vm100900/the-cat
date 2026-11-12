package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DogSleepPoseTest {
	private static final DogSleepPose.Part[] TARGETS = {
		DogSleepPose.BODY, DogSleepPose.MANE, DogSleepPose.HEAD, DogSleepPose.RIGHT_FRONT_LEG,
		DogSleepPose.LEFT_FRONT_LEG, DogSleepPose.RIGHT_HIND_LEG, DogSleepPose.LEFT_HIND_LEG, DogSleepPose.TAIL };
	private static final float CX = 0.4f, CY = -0.3f, CZ = 0.1f;

	@Test void progressZeroIsNeutral() {
		for (DogSleepPose.Part t : TARGETS) {
			DogSleepPose.Part b = DogSleepPose.blend(t, CX, CY, CZ, 0);
			assertEquals(0, b.dx(), 1e-6); assertEquals(0, b.dy(), 1e-6); assertEquals(0, b.dz(), 1e-6);
			assertEquals(CX, b.xRot(), 1e-6); assertEquals(CY, b.yRot(), 1e-6); assertEquals(CZ, b.zRot(), 1e-6);
		}
	}

	@Test void progressOneIsFullLyingPose() {
		for (DogSleepPose.Part t : TARGETS) {
			DogSleepPose.Part b = DogSleepPose.blend(t, CX, CY, CZ, 1);
			assertEquals(t.dx(), b.dx(), 1e-6); assertEquals(t.dy(), b.dy(), 1e-6); assertEquals(t.dz(), b.dz(), 1e-6);
			assertEquals(t.xRot(), b.xRot(), 1e-6); assertEquals(t.yRot(), b.yRot(), 1e-6); assertEquals(t.zRot(), b.zRot(), 1e-6);
		}
	}

	@Test void progressIsClamped() {
		assertEquals(DogSleepPose.blend(DogSleepPose.HEAD, CX, CY, CZ, 1), DogSleepPose.blend(DogSleepPose.HEAD, CX, CY, CZ, 3));
		assertEquals(DogSleepPose.blend(DogSleepPose.HEAD, CX, CY, CZ, 0), DogSleepPose.blend(DogSleepPose.HEAD, CX, CY, CZ, -2));
	}

	@Test void blendingIsMonotone() {
		for (DogSleepPose.Part t : TARGETS) {
			float prevOff = -1, prevRot = Float.MAX_VALUE;
			for (int i = 0; i <= 20; i++) {
				DogSleepPose.Part b = DogSleepPose.blend(t, CX, CY, CZ, i / 20f);
				float off = Math.abs(b.dx()) + Math.abs(b.dy()) + Math.abs(b.dz());
				float rot = Math.abs(t.xRot() - b.xRot()) + Math.abs(t.yRot() - b.yRot()) + Math.abs(t.zRot() - b.zRot());
				assertTrue(off >= prevOff - 1e-6, "offset shrank");
				assertTrue(rot <= prevRot + 1e-6, "rotation moved away from target");
				prevOff = off; prevRot = rot;
			}
		}
	}

	@Test void neutralKinematicsMatchVanillaGeometry() {
		DogSleepPose.Pose n = DogSleepPose.NEUTRAL;
		assertArrayEquals(new float[] {0, 15, -12}, DogSleepPose.snoutTip(n), 1e-4f);
		assertEquals(17f, DogSleepPose.bellyY(n), 1e-4);
		for (float y : DogSleepPose.legLowestY(n)) assertEquals(DogSleepPose.GROUND_Y, y, 1e-4, "standing legs reach the ground");
	}

	@Test void curledSnoutMeetsTail() {
		float neutral = DogSleepPose.distance(DogSleepPose.snoutTip(DogSleepPose.NEUTRAL), DogSleepPose.tailTip(DogSleepPose.NEUTRAL));
		float curled = DogSleepPose.distance(DogSleepPose.snoutTip(DogSleepPose.CURLED), DogSleepPose.tailTip(DogSleepPose.CURLED));
		assertTrue(curled < 0.4f * neutral, "snout-tail " + curled + " vs neutral " + neutral);
	}

	@Test void headTurnedBackAndDown() {
		assertTrue(Math.abs(DogSleepPose.HEAD.yRot()) >= Math.toRadians(100) && Math.abs(DogSleepPose.HEAD.yRot()) <= Math.toRadians(150));
		assertTrue(DogSleepPose.HEAD.xRot() > 0, "chin down");
		assertTrue(DogSleepPose.snoutTip(DogSleepPose.CURLED)[2] > DogSleepPose.HEAD_PIVOT[2] + DogSleepPose.HEAD.dz(), "snout points to the rear");
	}

	@Test void bellyIsOnTheGround() {
		float belly = DogSleepPose.bellyY(DogSleepPose.CURLED);
		assertTrue(belly <= DogSleepPose.GROUND_Y + 0.05f, "torso must not sink into the ground: " + belly);
		assertTrue(DogSleepPose.GROUND_Y - belly <= 3f, "belly clearance " + (DogSleepPose.GROUND_Y - belly));
		assertTrue(DogSleepPose.BODY.zRot() != 0 && DogSleepPose.BODY.xRot() != DogSleepPose.BODY_DEFAULT_XROT, "tilted, not upright");
	}

	@Test void legsAreTucked() {
		float belly = DogSleepPose.bellyY(DogSleepPose.CURLED);
		for (float y : DogSleepPose.legLowestY(DogSleepPose.CURLED)) {
			assertTrue(y <= belly + 0.5f, "leg tip " + y + " below belly " + belly);
			assertTrue(y <= DogSleepPose.GROUND_Y + 1e-4f);
		}
	}

	@Test void blendedPoseEndpoints() {
		assertEquals(DogSleepPose.NEUTRAL, DogSleepPose.blendedPose(0));
		assertEquals(DogSleepPose.CURLED, DogSleepPose.blendedPose(1));
		float mid = DogSleepPose.distance(DogSleepPose.snoutTip(DogSleepPose.blendedPose(0.5f)), DogSleepPose.tailTip(DogSleepPose.blendedPose(0.5f)));
		assertTrue(Float.isFinite(mid));
	}

	@Test void breathingIsPeriodicAndBounded() {
		int p = DogSleepPose.BREATH_PERIOD_TICKS;
		assertEquals(80, p);
		float max = 0;
		for (float t = 0; t < 3 * p; t += 0.25f) {
			float v = DogSleepPose.breathOffset(t);
			assertEquals(v, DogSleepPose.breathOffset(t + p), 1e-4);
			assertTrue(Math.abs(v) <= DogSleepPose.BREATH_AMPLITUDE + 1e-6);
			max = Math.max(max, Math.abs(v));
		}
		assertEquals(DogSleepPose.BREATH_AMPLITUDE, max, 1e-3);
	}

	@Test void transitionStepsAndEases() {
		int t = 0;
		for (int i = 0; i < 15; i++) t = DogSleepPose.stepTransition(t, true);
		assertEquals(DogSleepPose.TRANSITION_TICKS, t);
		assertEquals(DogSleepPose.TRANSITION_TICKS - 1, DogSleepPose.stepTransition(t, false));
		assertEquals(0, DogSleepPose.stepTransition(0, false));
		assertEquals(0f, DogSleepPose.progress(0, 0, 0.5f), 1e-6);
		assertEquals(1f, DogSleepPose.progress(10, 10, 0.5f), 1e-6);
		float prev = -1;
		for (int i = 0; i < 10; i++) {
			for (float pt = 0; pt <= 1; pt += 0.25f) {
				float v = DogSleepPose.progress(i, i + 1, pt);
				assertTrue(v >= prev - 1e-6);
				prev = v;
			}
		}
	}
}
