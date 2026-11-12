package com.thecat.entity;

import com.thecat.goal.ChewBlockGoal;
import com.thecat.logic.ChewRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import com.thecat.logic.DogSleepPose;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import com.thecat.TheCatMod;
import com.thecat.logic.DogRescueRules;
import net.minecraft.world.damagesource.DamageSource;

import java.util.EnumSet;

/**
 * Hostile, block-chewing dog. Always hunts the special cat and the bloodline cats (and the player holding its leash).
 * A bone puts it to sleep (server: sitting pose; client: lying pose via the synced asleep flag; thecat:sleep_z particles) for {@link #SLEEP_TICKS}; bones never tame it.
 * Immortal: every damage source (including void and /kill) is ignored, it never despawns, and if it
 * falls below the world or gets stuck in a block it is teleported back to the special cat (or spawn).
 */
public class HostileDogEntity extends Wolf {
	public static final int SLEEP_TICKS = 1200;
	/** Ticks between sleep particle bursts. */
	public static final int SLEEP_PARTICLE_INTERVAL = com.thecat.logic.SleepZTiming.INTERVAL_TICKS;
	/** Follow range attribute and chew-goal range: one value so the dog always tracks the cat it chews toward. */
	public static final double TRACK_RANGE = 32.0D;

	public static AttributeSupplier.Builder createHostileDogAttributes() {
		return Wolf.createAttributes().add(Attributes.FOLLOW_RANGE, TRACK_RANGE);
	}

	/** Synced to clients so the renderer can show the lying pose; mirrors sleepTicks > 0 (server-authoritative). */
	private static final EntityDataAccessor<Boolean> DATA_ASLEEP =
		SynchedEntityData.defineId(HostileDogEntity.class, EntityDataSerializers.BOOLEAN);

	private int sleepTicks;
	/** Number of server-side sleep Z particle sends (observable by gametests). */
	private int sleepZSent;

	public int getSleepZSent() {
		return sleepZSent;
	}
	/** Client-only render transition counters (0..DogSleepPose.TRANSITION_TICKS); plain ints, no client classes. */
	private int sleepAnimTicks;
	private int prevSleepAnimTicks;
	/** Block currently being chewed (null if none); its progress lives in chewMemory. */
	private BlockPos chewPos;
	/** Chew progress per block position, kept while the block is unchanged (bounded, persisted). */
	private com.thecat.logic.ChewMemory chewMemory = new com.thecat.logic.ChewMemory();
	private int rescueCooldown;
	private ChewBlockGoal chewGoal;
	/** Logged once per dog when a rescue finds no cat and no sensible spawn in its level. */
	private boolean noRescueLogged;

	public HostileDogEntity(EntityType<? extends Wolf> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	/** Replaces the vanilla wolf goals (no begging, no taming behavior, no sheep hunting). */
	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		chewGoal = new ChewBlockGoal(this);
		goalSelector.addGoal(1, chewGoal);
		goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2D, true) {
			@Override public boolean canUse() { return !isAsleep() && super.canUse(); }
			@Override public boolean canContinueToUse() { return !isAsleep() && super.canContinueToUse(); }
		});
		goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0D));
		goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 8.0F));
		goalSelector.addGoal(10, new RandomLookAroundGoal(this));

		targetSelector.addGoal(1, new LeashHolderTargetGoal(this));
		targetSelector.addGoal(2, new HurtByTargetGoal(this) {
			@Override public boolean canUse() { return !isAsleep() && super.canUse(); }
		});
		// Vanilla wolves never pick cats; this goal ignores that and always hunts the special cat and the bloodline
		// cats that carry on after it (see isHuntedCat). Line of sight is ignored so a walled-in dog still tracks
		// its target (ChewBlockGoal digs toward whatever getTarget() is).
		targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Cat.class, false,
			(cat, level) -> !isAsleep() && huntsCat(cat)) {
			@Override
			protected void findTarget() {
				double range = getFollowDistance();
				TargetingConditions conditions = TargetingConditions.forCombat().ignoreLineOfSight().range(range)
					.selector((cat, level) -> !isAsleep());
				target = getServerLevel(mob).getNearestEntity(
					mob.level().getEntitiesOfClass(targetType, getTargetSearchArea(range), HostileDogEntity.this::huntsCat),
					conditions, mob, mob.getX(), mob.getEyeY(), mob.getZ());
			}
		});
	}

	/** The dog hunts the special cat and the bloodline cats; never plain vanilla cats. */
	public static boolean isHuntedCat(net.minecraft.world.entity.Entity e) {
		return e instanceof SpecialCatEntity || e instanceof BloodlineCatEntity;
	}

	/**
	 * This dog's prey: a special or bloodline cat of his own island owner. A dog without an island link (gametests,
	 * old saves) hunts any special or bloodline cat, as before.
	 */
	public boolean huntsCat(net.minecraft.world.entity.Entity e) {
		if (!isHuntedCat(e)) return false;
		return islandOwner == null || islandOwner.equals(com.thecat.event.BloodlineHandler.islandOwnerOf(e));
	}

	// --- island link (bloodline reset) ---

	/** Owner of the island this dog was built for, and the island's reset count at build time (null: old save). */
	private java.util.UUID islandOwner;
	private int islandGeneration;
	private boolean generationChecked;

	public java.util.UUID getIslandOwner() { return islandOwner; }
	public int getIslandGeneration() { return islandGeneration; }

	public void setIsland(java.util.UUID owner, int generation) {
		islandOwner = owner;
		islandGeneration = generation;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_ASLEEP, false);
	}

	public boolean isAsleep() {
		return sleepTicks > 0;
	}

	/** Synced asleep flag (valid on both sides; on the client it is the only sleep information). */
	public boolean isAsleepSynced() {
		return entityData.get(DATA_ASLEEP);
	}

	/** Keeps the synced flag equal to sleepTicks > 0; call after every sleepTicks change on the server. */
	private void syncAsleep() {
		boolean asleep = sleepTicks > 0;
		if (entityData.get(DATA_ASLEEP) != asleep) entityData.set(DATA_ASLEEP, asleep);
	}

	/** Eased 0..1 lying-pose progress for rendering (client), interpolated with the frame's partial tick. */
	public float getSleepPoseProgress(float partialTick) {
		return DogSleepPose.progress(prevSleepAnimTicks, sleepAnimTicks, partialTick);
	}

	public int getSleepTicks() {
		return sleepTicks;
	}

	/** Puts the dog to sleep for ticks (0 wakes him): clears target, navigation and chewing, and sits him down. */
	public void sleep(int ticks) {
		sleepTicks = Math.max(0, ticks);
		syncAsleep();
		if (sleepTicks > 0) {
			setTarget(null);
			getNavigation().stop();
			resetChew();
			setInSittingPose(true);
		} else {
			wakeUp();
		}
	}

	/** Clears the sitting pose unless something else ordered him to sit. */
	private void wakeUp() {
		if (!isOrderedToSit()) setInSittingPose(false);
	}

	/** A sleeping dog cannot move or jump (no movement input), whatever goals ask for. */
	@Override
	protected boolean isImmobile() {
		return isAsleep() || super.isImmobile();
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide()) {
			prevSleepAnimTicks = sleepAnimTicks;
			sleepAnimTicks = DogSleepPose.stepTransition(sleepAnimTicks, isAsleepSynced());
			return;
		}
		if (!(level() instanceof ServerLevel server) || isRemoved()) return;
		if (!generationChecked) {
			// A dog from an island that has since been deleted and remade (it was in an unloaded chunk during
			// the reset) leaves quietly; the remade island has its own dog. Checked once per load.
			generationChecked = true;
			if (islandOwner != null && com.thecat.event.BloodlineHandler.isStaleIslandDog(server.getServer(), islandOwner, islandGeneration)) {
				TheCatMod.LOGGER.info("thecat: discarding stale dog of a reset island (owner {}, generation {})", islandOwner, islandGeneration);
				discard();
				return;
			}
		}
		if (tickCount % 20 == 0) pruneChewMemory(server);
		if (rescueCooldown > 0) rescueCooldown--;
		if (DogRescueRules.shouldRescue(rescueCooldown, getY(), level().getMinY(), isInWall())) rescue(server);
		if (sleepTicks > 0) {
			sleepTicks--;
			if (getTarget() != null) setTarget(null);
			getNavigation().stop();
			if (!isInSittingPose()) setInSittingPose(true);
			if (com.thecat.logic.SleepZTiming.shouldEmit(tickCount, true)) {
				// 'Zz' above the curled-up head (he lies with the head turned back along his right flank).
				double scale = com.thecat.logic.SleepZTiming.scaleFor(tickCount);
				// count 0: the (dx, dy, dz) * speed vector is delivered to the client provider as-is; x carries the size factor.
				server.sendParticles(TheCatMod.SLEEP_Z, getX() + (random.nextDouble() - 0.5) * 0.2, getY() + 0.7,
					getZ() + (random.nextDouble() - 0.5) * 0.2, 0, scale, 0.0D, 0.0D, 1.0D);
				sleepZSent++;
			}
			if (sleepTicks == 0) {
				syncAsleep();
				wakeUp();
			}
		}
	}

	// --- immortality ---

	/** Same 26.3 hook the special cat filters damage in; the dog accepts none (DogRescueRules.allowsDamage). */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (!DogRescueRules.allowsDamage()) return false;
		return super.hurtServer(level, source, amount);
	}

	@Override
	public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
		return !DogRescueRules.allowsDamage();
	}

	/** /kill and other direct kills do nothing. */
	@Override
	public void kill(ServerLevel level) {
	}

	/** Health can never be lowered (setHealth(0) does not kill him); the constructor's full-health set still works. */
	@Override
	public void setHealth(float health) {
		super.setHealth(Math.max(health, getMaxHealth()));
	}

	/** Never removed as killed; unload, dimension change and plain discard (gametest cleanup, /tp etc.) still work. */
	@Override
	public void remove(RemovalReason reason) {
		if (reason == RemovalReason.KILLED) return;
		super.remove(reason);
	}

	/** Vanilla discards entities that fall far below the world; the rescue in tick() brings him back instead. */
	@Override
	protected void onBelowWorld() {
	}

	@Override
	public boolean removeWhenFarAway(double distanceSqr) {
		return false;
	}

	@Override
	public boolean requiresCustomPersistence() {
		return true;
	}

	@Override
	public void checkDespawn() {
	}

	public int getRescueCooldown() { return rescueCooldown; }

	/**
	 * Teleports (always within this level) to the nearest live special cat in this level; with no cat there, to the
	 * top of this level's own spawn column ({@link #spawnFallback}); with neither, the dog is left alone (logged once).
	 */
	public void rescue(ServerLevel server) {
		Vec3 dest = server.getEntities(TheCatMod.SPECIAL_CAT,
				cat -> cat.isAlive() && huntsCat(cat) && DogRescueRules.isRescueDestination(cat.getY(), server.getMinY())).stream()
			.min(java.util.Comparator.comparingDouble(cat -> cat.distanceToSqr(this)))
			.map(cat -> cat.position())
			.orElseGet(() -> ownIslandFallback(server));
		rescueCooldown = DogRescueRules.RESCUE_COOLDOWN;
		if (dest == null) {
			if (!noRescueLogged) {
				noRescueLogged = true;
				TheCatMod.LOGGER.warn("thecat: dog {} needs a rescue in {} but there is no special cat and no spawn in that level; left alone",
					getStringUUID(), server.dimension());
			}
			return;
		}
		resetFallDistance();
		setDeltaMovement(Vec3.ZERO);
		resetChew();
		teleportTo(dest.x, dest.y, dest.z);
	}

	/**
	 * Rescue spot when the level has no special cat: the level's own spawn (only when the respawn data belongs to this
	 * dimension; the Nether and End have none, so null there), standing on the top motion-blocking block of that
	 * column. Null when the column is empty (void) as well. Never coordinates of another dimension.
	 */
	/**
	 * No own special cat to go to: a linked dog goes to his owner's island standing cell (overworld only, when known);
	 * an unlinked dog uses {@link #spawnFallback}.
	 */
	private Vec3 ownIslandFallback(ServerLevel level) {
		if (islandOwner != null) {
			if (level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return null;
			BlockPos cell = com.thecat.event.IslandRegistry.standingCell(level.getServer(), islandOwner);
			if (cell != null) return new Vec3(cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5);
		}
		return spawnFallback(level);
	}

	public static Vec3 spawnFallback(ServerLevel level) {
		var data = level.getRespawnData();
		if (data == null || data.dimension() != level.dimension()) return null;
		BlockPos spawn = data.pos();
		int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
		if (top <= level.getMinY()) return null;
		return new Vec3(spawn.getX() + 0.5, top, spawn.getZ() + 0.5);
	}

	@Override
	public void setTarget(LivingEntity target) {
		super.setTarget(isAsleep() ? null : target);
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (stack.is(Items.BONE)) {
			// Intercept before Wolf#mobInteract so a bone never tames this dog.
			if (!level().isClientSide()) {
				stack.consume(1, player);
				sleep(SLEEP_TICKS);
			}
			return InteractionResult.SUCCESS;
		}
		return super.mobInteract(player, hand);
	}

	/**
	 * Wolf#canBeLeashed returns false while the wolf isAngry(); this dog is always hostile, so the player
	 * can always leash it (tame state is irrelevant: Mob/Leashable add no tame check).
	 */
	@Override
	public boolean canBeLeashed() {
		return true;
	}

	/** When the leash comes off, drop the old holder as a target so the dog goes back to hunting the cat. */
	@Override
	public void onLeashRemoved() {
		super.onLeashRemoved();
		if (!level().isClientSide() && getTarget() instanceof Player) setTarget(null);
	}

	/** No breeding/love-mode food. */
	@Override
	public boolean isFood(ItemStack stack) {
		return false;
	}

	// --- chew state, used by ChewBlockGoal ---

	public BlockPos getChewPos() { return chewPos; }

	/** Progress on the block currently being chewed (0 when none). */
	public int getChewProgress() { return chewPos == null ? 0 : chewMemory.progress(chewPos.asLong()); }

	/** Remembered progress on {@code pos} (0 when none or when the block there changed). */
	public int getChewProgressAt(BlockPos pos) {
		return chewMemory.progress(pos.asLong(), blockId(level().getBlockState(pos)));
	}

	public int getRememberedChewBlocks() { return chewMemory.size(); }

	public ChewBlockGoal getChewGoal() { return chewGoal; }

	private static String blockId(BlockState state) {
		return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
	}

	/**
	 * Whether the dog may chew the block at {@code pos}: solid (has a collision shape), breakable (destroy speed not
	 * negative, so bedrock-likes and other unbreakable blocks of any mod are immune) and not one of the immune ids in
	 * {@link ChewRules#IMMUNE}.
	 */
	public static boolean isChewable(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || state.getCollisionShape(level, pos).isEmpty()) return false;
		if (state.getDestroySpeed(level, pos) < 0) return false;
		return !ChewRules.isImmune(blockId(state));
	}

	/**
	 * One tick of chewing on {@code pos} (the goal calls this once per tick while in reach). Progress is remembered
	 * per position and kept while the block stays the same; the block breaks, without drops, the tick the total
	 * reaches {@link ChewRules#ticksToBreak}. Returns true when it broke. Unchewable blocks are left alone.
	 */
	public boolean chewStep(BlockPos pos) {
		if (!(level() instanceof ServerLevel server) || !isChewable(server, pos)) return false;
		String id = blockId(server.getBlockState(pos));
		int needed = ChewRules.ticksToBreak(id);
		if (chewPos != null && !chewPos.equals(pos)) server.destroyBlockProgress(getId(), chewPos, -1);
		chewPos = pos.immutable();
		int progress = chewMemory.advance(pos.asLong(), id);
		if (progress >= needed) {
			server.destroyBlockProgress(getId(), pos, -1);
			server.destroyBlock(pos, false);
			chewMemory.forget(pos.asLong());
			chewPos = null;
			return true;
		}
		server.destroyBlockProgress(getId(), pos, Math.min(9, progress * 10 / needed));
		return false;
	}

	/** Stops chewing for now (goal stopped, sleep, rescue): clears the crack overlay but keeps the progress. */
	public void resetChew() {
		if (chewPos != null && level() instanceof ServerLevel server) {
			server.destroyBlockProgress(getId(), chewPos, -1);
		}
		chewPos = null;
	}

	/** Forgets progress on loaded positions whose block was broken or replaced by a different block. */
	private void pruneChewMemory(ServerLevel server) {
		for (long packed : chewMemory.positions()) {
			BlockPos p = BlockPos.of(packed);
			if (!server.isLoaded(p)) continue;
			String stored = chewMemory.blockId(packed);
			BlockState st = server.getBlockState(p);
			if (st.isAir() || (stored != null && !stored.isEmpty() && !stored.equals(blockId(st)))) chewMemory.forget(packed);
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putInt("sleepTicks", sleepTicks);
		if (islandOwner != null) {
			out.store("thecatIslandOwner", net.minecraft.core.UUIDUtil.CODEC, islandOwner);
			out.putInt("thecatIslandGeneration", islandGeneration);
		}
		if (chewMemory.size() > 0) out.putString("thecatChewMemory", chewMemory.serialize());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		// Saves written before the calm -> sleep rename used "calmTicks"; only "sleepTicks" is written now.
		sleepTicks = Math.max(0, in.getIntOr("sleepTicks", in.getIntOr("calmTicks", 0)));
		syncAsleep();
		islandOwner = in.read("thecatIslandOwner", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
		islandGeneration = in.getIntOr("thecatIslandGeneration", 0);
		chewMemory = com.thecat.logic.ChewMemory.parse(in.getStringOr("thecatChewMemory", ""));
		// Older saves kept one position and its progress; the block id is adopted on the next chew there.
		long packed = in.getLongOr("chewPos", Long.MIN_VALUE);
		if (packed != Long.MIN_VALUE && chewMemory.progress(packed) == 0)
			chewMemory.put(packed, "", Math.max(0, in.getIntOr("chewProgress", 0)));
		chewPos = null;
	}

	/** While leashed, the dog targets whoever holds the leash (vanilla leash physics keep it close). */
	private static final class LeashHolderTargetGoal extends TargetGoal {
		private final HostileDogEntity dog;

		LeashHolderTargetGoal(HostileDogEntity dog) {
			super(dog, false);
			this.dog = dog;
			setFlags(EnumSet.of(Flag.TARGET));
		}

		private LivingEntity holder() {
			Entity h = dog.getLeashHolder();
			if (h instanceof Player p && (p.isCreative() || p.isSpectator())) return null;
			return h instanceof LivingEntity living && living.isAlive() ? living : null;
		}

		@Override
		public boolean canUse() {
			return !dog.isAsleep() && dog.isLeashed() && holder() != null;
		}

		@Override
		public boolean canContinueToUse() {
			return canUse() && dog.getTarget() == holder();
		}

		@Override
		public void start() {
			targetMob = holder();
			dog.setTarget(targetMob);
			super.start();
		}
	}
}
