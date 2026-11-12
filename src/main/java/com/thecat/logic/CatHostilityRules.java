package com.thecat.logic;

/** Pure rules for how the special cat treats its owner depending on its mood. */
public final class CatHostilityRules {
	private CatHostilityRules() {}

	/** A hostile cat drops its tame alliance with its owner; otherwise the vanilla ally rules apply. */
	public static boolean ownerIsEnemy(boolean hostile, boolean isOwner) {
		return hostile && isOwner;
	}

	/** A hostile cat never sits (it stands up and ignores sit orders); a calm cat may sit. */
	public static boolean maySit(boolean hostile) {
		return !hostile;
	}
}
