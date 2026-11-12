package com.thecat.entity;

import com.thecat.event.BloodlineHandler;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * One of the two kittens that carry the special cat's bloodline after it dies. A plain vanilla cat (model, texture
 * variants, behaviour) that is mortal, never despawns, never breeds and never leaves a morning gift. It carries its
 * island owner's UUID; its death is reported to {@link BloodlineHandler} (the last one ends the bloodline).
 */
public class BloodlineCatEntity extends Cat {
	/** Simple name of vanilla's private gift goal (Cat$CatRelaxOnOwnerGoal leaves the morning gift in stop()). */
	static final String GIFT_GOAL_SIMPLE_NAME = "CatRelaxOnOwnerGoal";

	private UUID islandOwner;
	private boolean deathHandled;

	public BloodlineCatEntity(EntityType<? extends Cat> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		goalSelector.removeAllGoals(g -> g.getClass().getSimpleName().equals(GIFT_GOAL_SIMPLE_NAME));
		// Vanilla's follow-owner goal (priority 6 for cats) is replaced by one that walks but never teleports.
		int priority = goalSelector.getAvailableGoals().stream()
			.filter(w -> w.getGoal().getClass() == FollowOwnerGoal.class)
			.mapToInt(net.minecraft.world.entity.ai.goal.WrappedGoal::getPriority).findFirst().orElse(FOLLOW_PRIORITY);
		goalSelector.removeAllGoals(g -> g.getClass() == FollowOwnerGoal.class);
		goalSelector.addGoal(priority, new WalkToOwnerGoal(this));
	}

	/** Vanilla cat's follow-owner priority, used if the vanilla goal is not found. */
	static final int FOLLOW_PRIORITY = 6;

	/**
	 * Follows the owner on foot like vanilla (same speed and start/stop distances as Cat: 1.0, 10, 5), but never
	 * teleports: the teleport decision of FollowOwnerGoal goes through {@link #shouldTryTeleportToOwner()}, which is
	 * always false for this cat. A cat ordered to sit does not follow (vanilla unableToMoveToOwner check).
	 */
	public static final class WalkToOwnerGoal extends FollowOwnerGoal {
		public WalkToOwnerGoal(BloodlineCatEntity cat) {
			super(cat, 1.0D, 10.0F, 5.0F);
		}
	}

	/** True when this cat's follow goal is the walking one and no vanilla FollowOwnerGoal is left (gametest check). */
	public boolean followsOnFootOnly() {
		var goals = goalSelector.getAvailableGoals();
		return goals.stream().anyMatch(w -> w.getGoal() instanceof WalkToOwnerGoal)
			&& goals.stream().noneMatch(w -> w.getGoal().getClass() == FollowOwnerGoal.class);
	}

	/** Never teleports to the owner (FollowOwnerGoal and the tamable panic goal both ask here). */
	@Override
	public boolean shouldTryTeleportToOwner() {
		return false;
	}

	@Override
	public void tryToTeleportToOwner() {
	}

	/** True while the vanilla morning gift goal is registered (gametest check; always false for this type). */
	public boolean hasMorningGiftGoal() {
		return goalSelector.getAvailableGoals().stream()
			.anyMatch(w -> w.getGoal().getClass().getSimpleName().equals(GIFT_GOAL_SIMPLE_NAME));
	}

	public UUID getIslandOwner() { return islandOwner; }

	/** Links the cat to its island owner and tames it to them (works for an offline owner: UUID only). */
	public void bindToOwner(UUID owner) {
		islandOwner = owner;
		if (owner != null) {
			setTame(true, true);
			setOwnerReference(EntityReference.of(owner));
		}
	}

	// ---- never breeds ----

	@Override public boolean canFallInLove() { return false; }
	@Override public void setInLove(Player player) { }
	@Override public void setInLoveTime(int ticks) { super.setInLoveTime(0); }
	@Override public boolean canMate(Animal other) { return false; }
	@Override public void spawnChildFromBreeding(ServerLevel level, Animal partner) { }
	@Override public Cat getBreedOffspring(ServerLevel level, AgeableMob partner) { return null; }

	// ---- never despawns ----

	@Override public boolean removeWhenFarAway(double distanceSqr) { return false; }
	@Override public boolean requiresCustomPersistence() { return true; }

	// ---- death ----

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (deathHandled) return;
		deathHandled = true;
		if (level() instanceof ServerLevel server && islandOwner != null) {
			BloodlineHandler.onBloodlineCatDied(server.getServer(), islandOwner, getStringUUID());
		}
	}

	/**
	 * Permanent removal without a death (DISCARDED: commands, other mods, our own cleanup) is reported like a death,
	 * once. Unloading and dimension changes are not; the island reset's own discards are ignored by the handler.
	 */
	@Override
	public void remove(RemovalReason reason) {
		boolean counts = !deathHandled && reason.shouldDestroy();
		super.remove(reason);
		if (!counts || islandOwner == null || !(level() instanceof ServerLevel server)) return;
		if (!BloodlineHandler.tracksDeaths(server.getServer(), islandOwner)) return;
		deathHandled = true;
		BloodlineHandler.onBloodlineCatDied(server.getServer(), islandOwner, getStringUUID());
	}

	// ---- persistence ----

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		if (islandOwner != null) out.store("thecatIslandOwner", UUIDUtil.CODEC, islandOwner);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		islandOwner = in.read("thecatIslandOwner", UUIDUtil.CODEC).orElse(null);
	}
}
