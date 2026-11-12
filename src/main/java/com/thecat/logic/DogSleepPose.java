package com.thecat.logic;

/**
 * Minecraft-free maths for the sleeping hostile dog's lying pose (client rendering reads these numbers).
 * Units follow vanilla model parts: offsets in model pixels (1/16 block, +y is DOWN toward the ground,
 * -z is the dog's front), rotations in radians. Offsets are added to the part's default (standing) pivot;
 * rotations are absolute targets the part's current angle is lerped toward.
 *
 * The pose is a dog curled into a ball: belly on the ground, legs folded under, head turned back along
 * the right flank, tail swept forward to meet the snout. {@link #snoutTip} / {@link #tailTip} / {@link #lowestY}
 * are a small forward-kinematics helper (same maths as ModelPart: translate to pivot, rotate Z*Y*X) used by tests.
 */
public final class DogSleepPose {
	private DogSleepPose() {}

	/** Offset (dx, dy, dz) in pixels plus absolute target rotations (xRot, yRot, zRot) in radians. */
	public record Part(float dx, float dy, float dz, float xRot, float yRot, float zRot) {
		public static final Part ZERO = new Part(0, 0, 0, 0, 0, 0);
	}

	public static final float HALF_PI = (float) (Math.PI / 2);

	// --- Vanilla adult wolf geometry (copied from net.minecraft.client.model.animal.wolf.AdultWolfModel
	// .createBodyLayer() in the 26.3 merged jar, decompiled with Vineflower). Pivots (x, y, z) and box
	// origin/size in model pixels; ground plane y = 24. ---
	public static final float GROUND_Y = 24f;
	public static final float[] HEAD_PIVOT = {-1f, 13.5f, -7f};
	/** real_head main box: addBox(-2, -3, -2, 6, 6, 4). */
	public static final float[] HEAD_BOX = {-2f, -3f, -2f, 6f, 6f, 4f};
	/** Snout box addBox(-0.5, 0, -5, 3, 3, 4); its tip is the centre of the front face. */
	public static final float[] SNOUT_TIP_LOCAL = {1f, 1.5f, -5f};
	public static final float[] BODY_PIVOT = {0f, 14f, 2f};
	/** body box addBox(-3, -2, -3, 6, 9, 6), default xRot PI/2. */
	public static final float[] BODY_BOX = {-3f, -2f, -3f, 6f, 9f, 6f};
	public static final float[] MANE_PIVOT = {-1f, 14f, -3f};
	/** upper_body (mane) box addBox(-3, -3, -3, 8, 6, 7), default xRot PI/2. */
	public static final float[] MANE_BOX = {-3f, -3f, -3f, 8f, 6f, 7f};
	/** Leg box addBox(0, 0, -1, 2, 8, 2); pivots below. */
	public static final float[] LEG_BOX = {0f, 0f, -1f, 2f, 8f, 2f};
	public static final float[] RIGHT_HIND_PIVOT = {-2.5f, 16f, 7f};
	public static final float[] LEFT_HIND_PIVOT = {0.5f, 16f, 7f};
	public static final float[] RIGHT_FRONT_PIVOT = {-2.5f, 16f, -4f};
	public static final float[] LEFT_FRONT_PIVOT = {0.5f, 16f, -4f};
	public static final float[] TAIL_PIVOT = {-1f, 12f, 8f};
	/** real_tail box addBox(0, 0, -1, 2, 8, 2); tip is the centre of the far end. Default xRot PI/5. */
	public static final float[] TAIL_TIP_LOCAL = {1f, 8f, 0f};
	public static final float BODY_DEFAULT_XROT = HALF_PI;
	public static final float TAIL_DEFAULT_XROT = (float) (Math.PI / 5);

	// --- Curled-up sleeping pose (absolute target rotations; offsets added to the vanilla pivots). ---
	/** Body dropped 6 px (box bottom 17 -> ~23), rolled a little onto its right side and pitched slightly. */
	public static final Part BODY = new Part(0, 6, 0, HALF_PI - 0.08f, 0, 0.15f);
	/** Mane follows the body down with the same tilt. */
	public static final Part MANE = new Part(0, 6, 0, HALF_PI - 0.08f, 0, 0.15f);
	/** Head moved to the right flank and turned back (about 130 degrees) with the chin down: snout at the hind legs. */
	public static final Part HEAD = new Part(-3.5f, 5.5f, 5f, 0.3f, 2.27f, 0.2f);
	/** Front legs folded back under the chest (pointing to the rear, flat). */
	public static final Part RIGHT_FRONT_LEG = new Part(0, 6.5f, 0, HALF_PI, 0.15f, 0);
	public static final Part LEFT_FRONT_LEG = new Part(0, 6.5f, 0, HALF_PI, -0.15f, 0);
	/** Hind legs tucked forward under the hips. */
	public static final Part RIGHT_HIND_LEG = new Part(0, 6.5f, 0, -HALF_PI, 0.3f, 0);
	public static final Part LEFT_HIND_LEG = new Part(0, 6.5f, 0, -HALF_PI, -0.3f, 0);
	/** Tail lowered to the ground at the right hip and swept forward along the right flank toward the head. */
	public static final Part TAIL = new Part(-1.5f, 9, -1, HALF_PI, -2.4f, 0);

	/** Breathing: period in ticks (4 s at 20 TPS) and amplitude in pixels. */
	public static final int BREATH_PERIOD_TICKS = 80;
	public static final float BREATH_AMPLITUDE = 0.35f;
	/** Head moves with this fraction of the body's breathing. */
	public static final float HEAD_BREATH_FACTOR = 0.5f;
	/** Ticks to blend fully into or out of the pose. */
	public static final int TRANSITION_TICKS = 10;

	/** Blended pose of a part for progress 0..1 (clamped): offsets scaled by progress, rotation lerped. */
	public static Part blend(Part target, float currentXRot, float currentYRot, float currentZRot, float progress) {
		float p = clamp01(progress);
		return new Part(target.dx() * p + 0f, target.dy() * p + 0f, target.dz() * p + 0f, // +0f normalises -0.0
			lerp(currentXRot, target.xRot(), p), lerp(currentYRot, target.yRot(), p), lerp(currentZRot, target.zRot(), p));
	}

	/** Breathing offset (pixels, +down) for an age in ticks: sine with BREATH_PERIOD_TICKS, bounded by amplitude. */
	public static float breathOffset(float ageInTicks) {
		return BREATH_AMPLITUDE * (float) Math.sin(2.0 * Math.PI * ageInTicks / BREATH_PERIOD_TICKS);
	}

	/** Advances the client transition counter one tick toward TRANSITION_TICKS (asleep) or 0 (awake). */
	public static int stepTransition(int ticks, boolean asleep) {
		return asleep ? Math.min(TRANSITION_TICKS, ticks + 1) : Math.max(0, ticks - 1);
	}

	/** Eased progress 0..1 from the previous/current transition counters and the frame's partial tick. */
	public static float progress(int prevTicks, int ticks, float partialTick) {
		float t = clamp01((prevTicks + (ticks - prevTicks) * clamp01(partialTick)) / TRANSITION_TICKS);
		return t * t * (3 - 2 * t);
	}

	/** Full pose of all parts (absolute rotations + pivot offsets). */
	public record Pose(Part body, Part mane, Part head, Part rightFrontLeg, Part leftFrontLeg,
		Part rightHindLeg, Part leftHindLeg, Part tail) {}

	/** Vanilla standing pose (no offsets, default rotations). */
	public static final Pose NEUTRAL = new Pose(
		new Part(0, 0, 0, BODY_DEFAULT_XROT, 0, 0), new Part(0, 0, 0, BODY_DEFAULT_XROT, 0, 0), Part.ZERO,
		Part.ZERO, Part.ZERO, Part.ZERO, Part.ZERO, new Part(0, 0, 0, TAIL_DEFAULT_XROT, 0, 0));
	public static final Pose CURLED = new Pose(BODY, MANE, HEAD, RIGHT_FRONT_LEG, LEFT_FRONT_LEG,
		RIGHT_HIND_LEG, LEFT_HIND_LEG, TAIL);

	/** Pose blended from NEUTRAL (progress 0) to CURLED (progress 1), as the client model does. */
	public static Pose blendedPose(float progress) {
		return new Pose(b(CURLED.body(), NEUTRAL.body(), progress), b(CURLED.mane(), NEUTRAL.mane(), progress),
			b(CURLED.head(), NEUTRAL.head(), progress), b(CURLED.rightFrontLeg(), NEUTRAL.rightFrontLeg(), progress),
			b(CURLED.leftFrontLeg(), NEUTRAL.leftFrontLeg(), progress), b(CURLED.rightHindLeg(), NEUTRAL.rightHindLeg(), progress),
			b(CURLED.leftHindLeg(), NEUTRAL.leftHindLeg(), progress), b(CURLED.tail(), NEUTRAL.tail(), progress));
	}

	private static Part b(Part target, Part from, float p) {
		return blend(target, from.xRot(), from.yRot(), from.zRot(), p);
	}

	/** Model-space position of a local point of a part: pivot + offset + Rz*Ry*Rx * local. */
	public static float[] transform(float[] pivot, Part pose, float[] local) {
		float x = local[0], y = local[1], z = local[2];
		float c = (float) Math.cos(pose.xRot()), s = (float) Math.sin(pose.xRot());
		float y1 = y * c - z * s, z1 = y * s + z * c;
		y = y1; z = z1;
		c = (float) Math.cos(pose.yRot()); s = (float) Math.sin(pose.yRot());
		float x2 = x * c + z * s, z2 = -x * s + z * c;
		x = x2; z = z2;
		c = (float) Math.cos(pose.zRot()); s = (float) Math.sin(pose.zRot());
		float x3 = x * c - y * s, y3 = x * s + y * c;
		return new float[] {pivot[0] + pose.dx() + x3, pivot[1] + pose.dy() + y3, pivot[2] + pose.dz() + z};
	}

	/** Largest y (lowest point, +y is down) of a box {x, y, z, w, h, d} under a part pose. */
	public static float lowestY(float[] pivot, Part pose, float[] box) {
		float max = -Float.MAX_VALUE;
		for (int i = 0; i < 8; i++) {
			float[] corner = {box[0] + ((i & 1) == 0 ? 0 : box[3]), box[1] + ((i & 2) == 0 ? 0 : box[4]),
				box[2] + ((i & 4) == 0 ? 0 : box[5])};
			max = Math.max(max, transform(pivot, pose, corner)[1]);
		}
		return max;
	}

	public static float[] snoutTip(Pose pose) {
		return transform(HEAD_PIVOT, pose.head(), SNOUT_TIP_LOCAL);
	}

	public static float[] tailTip(Pose pose) {
		return transform(TAIL_PIVOT, pose.tail(), TAIL_TIP_LOCAL);
	}

	/** Lowest point of the torso (body or mane box): the belly line. */
	public static float bellyY(Pose pose) {
		return Math.max(lowestY(BODY_PIVOT, pose.body(), BODY_BOX), lowestY(MANE_PIVOT, pose.mane(), MANE_BOX));
	}

	/** Lowest point of each leg box, order right front, left front, right hind, left hind. */
	public static float[] legLowestY(Pose pose) {
		return new float[] {lowestY(RIGHT_FRONT_PIVOT, pose.rightFrontLeg(), LEG_BOX), lowestY(LEFT_FRONT_PIVOT, pose.leftFrontLeg(), LEG_BOX),
			lowestY(RIGHT_HIND_PIVOT, pose.rightHindLeg(), LEG_BOX), lowestY(LEFT_HIND_PIVOT, pose.leftHindLeg(), LEG_BOX)};
	}

	public static float distance(float[] a, float[] b) {
		float dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2];
		return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	static float lerp(float a, float b, float p) {
		return a + (b - a) * p;
	}

	static float clamp01(float v) {
		return v < 0 ? 0 : (v > 1 ? 1 : v);
	}
}
