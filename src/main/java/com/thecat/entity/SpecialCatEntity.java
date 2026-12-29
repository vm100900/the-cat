package com.thecat.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thecat.TheCatMod;
import com.thecat.logic.BondLogic;
import com.thecat.logic.CatAura;
import com.thecat.logic.CatEmerge;
import com.thecat.logic.CatRescueRules;
import com.thecat.logic.CatHostilityRules;
import com.thecat.logic.BondLogic.FoodTier;
import com.thecat.logic.DamageRules;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import com.thecat.logic.HungerBar;
import com.thecat.logic.HungerLogic;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public class SpecialCatEntity extends Cat {
	public static final double MAX_HEALTH = 500.0;
	/** Remaining emerge ticks (0 = not emerging), synced so the client renderer can raise the model. */
	private static final EntityDataAccessor<Integer> DATA_EMERGE_TICKS =
		SynchedEntityData.defineId(SpecialCatEntity.class, EntityDataSerializers.INT);
	public static final double DOG_RANGE = 16.0;
	private static final long DAY_TICKS = 24000L;
	/** The special cat is 25% larger than a normal cat (base value of the vanilla SCALE attribute). */
	public static final double SCALE_FACTOR = 1.25;
	/** Gold-looking collar. */
	public static final DyeColor COLLAR_COLOR = DyeColor.YELLOW;
	public static final String DISPLAY_NAME = "The Cat";
	/** Bloodline cats spawned where the special cat dies. */
	public static final int BLOODLINE_KITTENS = 2;

	private static final Map<String, FoodTier> FOOD_TIERS = loadFoodTiers();

	private int bond;
	private static final long UNSET = Long.MIN_VALUE;
	private long bondDay = UNSET;
	private int bondGainedToday;
	private long lastFedDay = UNSET;
	private boolean deathHandled;
	private long hostileUntilDay;
	private HungerBar.State hungerState = HungerBar.State.full();

	private long lastSeenDay = Long.MIN_VALUE;
	private int rescueCooldown;
	/** Gametest hook: standing cell to use instead of the level's spawn (avoids racing on the shared world spawn). */
	private BlockPos rescueAnchorOverride;
	private int regenTimer;
	private boolean hostileGoalsActive;
	private OwnerTargetGoal ownerTargetGoal;
	private MeleeAttackGoal meleeGoal;
	/** Gametest hooks: fixed day number instead of the overworld clock, and a fixed value for the daily roll. */
	private Long dayOverride;
	private Double dayRollOverride;
	/** Number of daily hostility rolls made by this entity instance (gametests). */
	private int dayRolls;

	public SpecialCatEntity(EntityType<? extends Cat> type, Level level) {
		super(type, level);
	}

	/** The cat never follows its owner: vanilla's follow-owner goal is removed (and teleporting is disabled below). */
	@Override
	protected void registerGoals() {
		super.registerGoals();
		goalSelector.removeAllGoals(g -> g instanceof net.minecraft.world.entity.ai.goal.FollowOwnerGoal);
	}

	/** Vanilla FollowOwnerGoal and the tamable panic goal teleport through these; the special cat never teleports to its owner. */
	@Override
	public boolean shouldTryTeleportToOwner() {
		return false;
	}

	@Override
	public void tryToTeleportToOwner() {
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_EMERGE_TICKS, 0);
	}

	public static AttributeSupplier.Builder createSpecialCatAttributes() {
		return Cat.createAttributes().add(Attributes.MAX_HEALTH, MAX_HEALTH).add(Attributes.SCALE, SCALE_FACTOR);
	}

	/**
	 * Server-side look: SCALE base 1.25, yellow collar, custom name "The Cat" shown above the head. Idempotent and
	 * cheap; runs from the starter build and every server tick, so cats loaded from older saves (scale 1.0 stored,
	 * default red collar, no name) are corrected. Renaming with a name tag is allowed (vanilla); a removed name is
	 * restored, and the name is always kept visible. Collar dyeing is undone (the collar stays gold).
	 */
	public void applyLook() {
		var scale = getAttribute(Attributes.SCALE);
		if (scale != null && scale.getBaseValue() != SCALE_FACTOR) scale.setBaseValue(SCALE_FACTOR);
		if (getCollarColor() != COLLAR_COLOR) setComponent(DataComponents.CAT_COLLAR, COLLAR_COLOR);
		if (getCustomName() == null) setCustomName(Component.literal(DISPLAY_NAME));
		if (!isCustomNameVisible()) setCustomNameVisible(true);
	}

	/** Current aura kind from the cat's own state. */
	public CatAura.Kind auraKind() {
		return CatAura.choose(isHostileToday(), hungerState.starving());
	}

	static ParticleOptions particleFor(CatAura.Kind kind) {
		return switch (kind) {
			case HOSTILE -> ParticleTypes.ANGRY_VILLAGER;
			case STARVING -> ParticleTypes.SMOKE;
			case CALM -> ParticleTypes.END_ROD;
		};
	}

	private void spawnAura(ServerLevel server) {
		if (tickCount % CatAura.INTERVAL_TICKS != 0) return;
		double w = getBbWidth() * 0.6;
		server.sendParticles(particleFor(auraKind()), getX(), getY() + getBbHeight() * 0.6, getZ(),
			CatAura.COUNT, w, getBbHeight() * 0.4, w, 0.01);
	}

	// ---- public API ----

	public int getBond() {
		return bond;
	}

	/**
	 * Hostile today. On the server the day state is first brought up to date ({@link #syncDay()}), so a caller that
	 * runs before this cat's tick on the morning of a new day (the sleep prize on waking) sees the new day's roll.
	 */
	public boolean isHostileToday() {
		syncDay();
		return HungerLogic.isHostile(currentDay(), lastFedDay == UNSET ? currentDay() : lastFedDay, hostileUntilDay);
	}

	/**
	 * Brings the once-per-day state up to date; the single code path for the daily roll (the tick and every hostility
	 * check use it). Idempotent within a day. A new cat counts as fed on its first day and never rolls on its first
	 * check; a day number moving forward rolls once (55% hostile if a whole day was missed); a day number moving
	 * backwards (/time set) rolls nothing and clamps hostileUntilDay to at most today + 1 and lastFedDay to at most
	 * today. lastSeenDay is saved, so a reload in the middle of a day never rolls again. Client side: no-op.
	 */
	public void syncDay() {
		if (level().isClientSide()) return;
		long day = currentDay();
		if (lastFedDay == UNSET) lastFedDay = day;
		if (day == lastSeenDay) return;
		if (lastSeenDay != Long.MIN_VALUE) {
			if (day < lastSeenDay) {
				hostileUntilDay = Math.min(hostileUntilDay, day + 1);
				lastFedDay = Math.min(lastFedDay, day);
			} else {
				double roll = dayRollOverride != null ? dayRollOverride : getRandom().nextDouble();
				dayRolls++;
				hostileUntilDay = HungerLogic.onDayStart(day, lastFedDay, hostileUntilDay, roll);
			}
		}
		lastSeenDay = day;
	}

	public long getLastFedDay() { return lastFedDay; }
	public long getHostileUntilDay() { return hostileUntilDay; }
	public int getDayRolls() { return dayRolls; }

	/** Gametest hook: a fixed day number instead of the overworld clock (null restores the clock). */
	public void setDayForTest(Long day) { dayOverride = day; }

	/** Gametest hook: a fixed value in [0, 1) for every daily roll (null restores the random roll). */
	public void setDayRollForTest(Double roll) { dayRollOverride = roll; }

	public HungerBar.State getHungerState() {
		return hungerState;
	}

	/** Returns the food tier for a stack, or null if the item is not cat food. */
	public static FoodTier tierOf(ItemStack stack) {
		if (stack.isEmpty()) return null;
		return FOOD_TIERS.get(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
	}

	public void feed(ItemStack stack) {
		FoodTier tier = tierOf(stack);
		if (tier == null) return;
		BondLogic.DailyBondResult res = BondLogic.gainForDay(tier, currentDay(), bondDay, bondGainedToday);
		bond += res.delta();
		bondDay = res.bondDay();
		bondGainedToday = res.gainedToday();
		hungerState = hungerState.feed(HungerBar.feedAmount(tier));
		lastFedDay = currentDay();
		stack.shrink(1);
	}

	/** Current day number (overworld clock / 24000, or the gametest override). */
	public long currentDay() {
		if (dayOverride != null) return dayOverride;
		// 26.3 replaced Level#getDayTime with world clocks; overworld clock time is the day time.
		return level().getOverworldClockTime() / DAY_TICKS;
	}

	// ---- damage filter ----

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isEmerging()) return false;
		if (!DamageRules.allows(classify(source), isHostileToday())) return false;
		return super.hurtServer(level, source, amount);
	}

	static DamageRules.Kind classify(DamageSource source) {
		if (source.getEntity() instanceof HostileDogEntity || source.getDirectEntity() instanceof HostileDogEntity) {
			return DamageRules.Kind.DOG;
		}
		if (source.is(DamageTypes.FELL_OUT_OF_WORLD)) return DamageRules.Kind.VOID;
		if (source.is(DamageTypes.STARVE)) return DamageRules.Kind.STARVATION;
		return DamageRules.Kind.OTHER;
	}

	// ---- tick ----

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel server) || isRemoved() || isDeadOrDying()) return;

		// Day state first (a new cat counts as fed on its spawn day; the daily roll runs once per new day).
		syncDay();
		applyLook();
		if (isEmerging()) tickEmerge(server);

		// Hunger bar
		HungerBar.Result r = hungerState.tick();
		hungerState = r.next();
		if (r.damage() > 0) {
			hurtServer(server, damageSources().starve(), r.damage());
			if (isRemoved() || isDeadOrDying()) return;
		}

		boolean hostile = isHostileToday();
		updateHostileGoals(hostile);
		if (!CatHostilityRules.maySit(hostile) && (isOrderedToSit() || isInSittingPose() || isLying())) {
			setOrderedToSit(false);
			setInSittingPose(false);
			setLying(false);
		}

		// Regeneration
		if (++regenTimer >= 20) {
			regenTimer = 0;
			if (getHealth() < getMaxHealth() && canRegenerate()) {
				heal(1.0F);
			}
		}

		// Void / stuck rescue (never towards the owner)
		if (rescueCooldown > 0) rescueCooldown--;
		if (!isEmerging() && CatRescueRules.shouldRescue(rescueCooldown, getY(), level().getMinY(), isInWall())) rescue(server);
		if (!isRemoved() && !isDeadOrDying()) spawnAura(server);
	}

	/**
	 * True when regeneration is allowed now: not starving and no awake dog that hunts this cat within 16 blocks
	 * ({@link HostileDogEntity#huntsCat}: a dog of the same island owner, or any dog without an island link). Another
	 * player's dog on a neighbouring island never hunts this cat and does not stop its regeneration.
	 */
	public boolean canRegenerate() {
		return level() instanceof ServerLevel server && !hungerState.starving() && !dogThreatNearby(server);
	}

	private boolean dogThreatNearby(ServerLevel server) {
		return !server.getEntitiesOfClass(HostileDogEntity.class, getBoundingBox().inflate(DOG_RANGE),
			dog -> dog.isAlive() && !dog.isAsleep() && dog.huntsCat(this)).isEmpty();
	}

	// ---- void / stuck rescue at the island spawn ----

	/**
	 * Standing cell the cat is brought back to: in the overworld the owner's island standing cell (island slot book,
	 * else the owner's bloodline ledger origin); a cat without an owner or island uses the level's respawn data. In another dimension there is no island: the column of the
	 * world spawn x/z in that dimension, on its top motion-blocking block. Outside a Skyblock world
	 * ({@link com.thecat.event.SkyblockWorld#isSkyblock}) there is no anchor at all (null): the void/stuck rescue and
	 * the emerge do nothing there (a cat summoned by command just keeps its vanilla-like behaviour).
	 */
	public BlockPos rescueAnchor(ServerLevel level) {
		if (rescueAnchorOverride != null) return rescueAnchorOverride;
		if (!com.thecat.event.SkyblockWorld.isSkyblock(level.getServer())) return null;
		BlockPos spawn = level.getRespawnData().pos();
		if (level.dimension() == Level.OVERWORLD) {
			// the owner's own island (by UUID, works while the owner is offline); no owner or island: the world spawn
			BlockPos own = getOwnerReference() == null ? null
				: com.thecat.event.IslandRegistry.standingCell(level.getServer(), getOwnerReference().getUUID());
			return own != null ? own : spawn;
		}
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
		return new BlockPos(spawn.getX(), Math.max(y, level.getMinY() + 1), spawn.getZ());
	}

	/** Gametest hook: use this standing cell instead of the world spawn (null restores the real lookup). */
	public void setRescueAnchorForTest(BlockPos anchor) {
		rescueAnchorOverride = anchor;
	}

	/** Free for the cat (feet and head cells without collision) and standing on a sturdy top face. */
	private static boolean safeCell(ServerLevel level, BlockPos p) {
		BlockPos below = p.below();
		return level.getBlockState(p).getCollisionShape(level, p).isEmpty()
			&& level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
			&& level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
	}

	/** Landing cell next to the standing cell (layout cat cell first, see CatRescueRules.LANDING_OFFSETS); null without an anchor. */
	public BlockPos rescueLanding(ServerLevel level) {
		BlockPos anchor = rescueAnchor(level);
		if (anchor == null) return null;
		int i = CatRescueRules.pickLanding(k -> {
			int[] o = CatRescueRules.LANDING_OFFSETS.get(k);
			return safeCell(level, anchor.offset(o[0], 0, o[1]));
		});
		int[] o = CatRescueRules.LANDING_OFFSETS.get(i);
		return anchor.offset(o[0], 0, o[1]);
	}

	/** Puts the cat back on the island spot (same level; all state kept) and starts the emerge. */
	private void rescue(ServerLevel level) {
		BlockPos dest = rescueLanding(level);
		rescueCooldown = CatRescueRules.RESCUE_COOLDOWN;
		if (dest == null) return; // not a Skyblock world: no rescue (checked again after the cooldown)
		resetFallDistance();
		setDeltaMovement(Vec3.ZERO);
		stopRiding();
		teleportTo(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5);
		setDeltaMovement(Vec3.ZERO);
		startEmerge(level);
	}

	// ---- emerge ----

	public int getEmergeTicks() {
		return entityData.get(DATA_EMERGE_TICKS);
	}

	public boolean isEmerging() {
		return getEmergeTicks() > 0;
	}

	/** Sets the remaining emerge ticks (public hook so gametests can shorten the emerge). */
	public void setEmergeTicks(int ticks) {
		int t = Math.max(0, ticks);
		if (entityData.get(DATA_EMERGE_TICKS) != t) entityData.set(DATA_EMERGE_TICKS, t);
	}

	/** Eased 0..1 emerge progress for rendering (1 when not emerging). */
	public float getEmergeProgress(float partialTick) {
		return CatEmerge.easeOut(CatEmerge.progress(getEmergeTicks(), partialTick));
	}

	private void startEmerge(ServerLevel level) {
		setEmergeTicks(CatEmerge.EMERGE_TICKS);
		freeze();
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.WARDEN_EMERGE, SoundSource.NEUTRAL, 0.6F, 1.6F);
	}

	private void freeze() {
		setTarget(null);
		getNavigation().stop();
		setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
	}

	private BlockState groundState() {
		BlockState st = level().getBlockState(blockPosition().below());
		return st.isAir() ? Blocks.DIRT.defaultBlockState() : st;
	}

	private void tickEmerge(ServerLevel server) {
		int remaining = getEmergeTicks();
		freeze();
		resetFallDistance();
		int ring = CatEmerge.ringCount(remaining);
		int burst = CatEmerge.surfaceBurst(remaining);
		if (ring + burst > 0) {
			float progress = CatEmerge.progress(remaining, 0F);
			BlockParticleOption crumble = new BlockParticleOption(ParticleTypes.BLOCK, groundState());
			// Ring at ground level, outward and slightly upward, faster as the cat rises (count 0 = velocity).
			emitRing(server, crumble, ring, CatEmerge.RING_RADIUS, CatEmerge.outwardSpeed(progress), CatEmerge.upwardSpeed(progress));
			// Breaking the surface: one bigger, faster burst.
			emitRing(server, crumble, burst, CatEmerge.RING_RADIUS * 0.8, CatEmerge.outwardSpeed(1F) * 1.2, CatEmerge.upwardSpeed(1F) * 1.5);
		}
		int next = CatEmerge.step(remaining);
		setEmergeTicks(next);
		if (next == 0) {
			server.sendParticles(ParticleTypes.POOF, getX(), getY() + getBbHeight() * 0.5, getZ(), 12,
				getBbWidth() * 0.5, getBbHeight() * 0.3, getBbWidth() * 0.5, 0.02);
		}
	}

	private void emitRing(ServerLevel server, BlockParticleOption particle, int count, double radius, double out, double up) {
		double phase = getRandom().nextDouble() * Math.PI * 2;
		for (int i = 0; i < count; i++) {
			double a = phase + Math.PI * 2 * i / count;
			double dx = Math.cos(a), dz = Math.sin(a);
			server.sendParticles(particle, getX() + dx * radius, getY() + 0.05, getZ() + dz * radius, 0, dx * out, up, dz * out, 1.0);
		}
	}

	/** Emerging: cannot move (no movement input), whatever goals ask for. */
	@Override
	protected boolean isImmobile() {
		return isEmerging() || super.isImmobile();
	}

	@Override
	public boolean isPushable() {
		return !isEmerging() && super.isPushable();
	}

	@Override
	public void push(double x, double y, double z) {
		if (!isEmerging()) super.push(x, y, z);
	}

	@Override
	public boolean isPushedByFluid() {
		return !isEmerging() && super.isPushedByFluid();
	}

	@Override
	public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
		return isEmerging() || super.isInvulnerableTo(level, source);
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		if (isEmerging()) return false;
		return super.doHurtTarget(level, target);
	}

	@Override
	public void setTarget(LivingEntity target) {
		super.setTarget(isEmerging() ? null : target);
	}

	private void updateHostileGoals(boolean hostile) {
		if (hostile == hostileGoalsActive) return;
		if (hostile) {
			ownerTargetGoal = new OwnerTargetGoal(this);
			meleeGoal = new MeleeAttackGoal(this, 1.2, true);
			targetSelector.addGoal(1, ownerTargetGoal);
			goalSelector.addGoal(1, meleeGoal);
		} else {
			targetSelector.removeGoal(ownerTargetGoal);
			goalSelector.removeGoal(meleeGoal);
			ownerTargetGoal = null;
			meleeGoal = null;
			setTarget(null);
		}
		hostileGoalsActive = hostile;
	}

	/**
	 * Gametest view of the hostile target goal: true when the goal is registered (cat hostile) and its own targeting
	 * conditions accept {@code player}. The helper's in-level mock player is always creative (never targetable) and
	 * the plain mock player is not in the level's player list, so the goal's search cannot be driven end to end.
	 */
	public boolean ownerTargetGoalAccepts(Player player) {
		return ownerTargetGoal != null && level() instanceof ServerLevel server && ownerTargetGoal.accepts(server, player);
	}

	/** The hostile cat's target goal: the nearest player that owns it (vanilla NearestAttackableTargetGoal). */
	private static final class OwnerTargetGoal extends NearestAttackableTargetGoal<Player> {
		OwnerTargetGoal(SpecialCatEntity cat) {
			super(cat, Player.class, false, (target, lvl) -> cat.isOwnedBy(target));
		}

		boolean accepts(ServerLevel level, Player player) {
			return targetConditions.range(getFollowDistance()).test(level, mob, player);
		}
	}

	// ---- owner alliance (vanilla tame rules) ----

	private boolean ownerIsEnemy(Entity entity) {
		return CatHostilityRules.ownerIsEnemy(isHostileToday(), entity instanceof LivingEntity living && isOwnedBy(living));
	}

	/**
	 * TamableAnimal#considersEntityAsAlly treats the owner as an ally, which makes Entity#isAlliedTo true and
	 * TargetingConditions reject the owner. A hostile cat falls back to the plain team check (Entity's default).
	 */
	@Override
	protected boolean considersEntityAsAlly(Entity entity) {
		if (ownerIsEnemy(entity)) return isAlliedTo(entity.getTeam());
		return super.considersEntityAsAlly(entity);
	}

	/** TamableAnimal#canAttack refuses the owner; a hostile cat uses LivingEntity's default rule instead. */
	@Override
	public boolean canAttack(LivingEntity target) {
		if (ownerIsEnemy(target)) {
			if (target instanceof Player && level().getDifficulty() == Difficulty.PEACEFUL) return false;
			return target.canBeSeenAsEnemy();
		}
		return super.canAttack(target);
	}

	// ---- feeding ----

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (isEmerging()) return InteractionResult.PASS;
		ItemStack stack = player.getItemInHand(hand);
		if (tierOf(stack) != null) {
			if (!level().isClientSide()) {
				if (!isTame()) tame(player);
				feed(stack);
			}
			return InteractionResult.SUCCESS;
		}
		// Vanilla Cat#mobInteract toggles sitting for the owner; a hostile cat ignores sit orders.
		if (!CatHostilityRules.maySit(isHostileToday())) return InteractionResult.PASS;
		return super.mobInteract(player, hand);
	}

	// ---- death ----

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (deathHandled) return;
		if (level() instanceof ServerLevel server) {
			deathHandled = true;
			spawnBloodline(server);
		}
	}

	/**
	 * Permanent removal without a death (discard by a command or another mod, our own cleanup) counts as a death for
	 * the bloodline: the bloodline cats spawn and the ledger is updated, once. Unloading (chunk, player logout) and
	 * dimension changes do not count, and nothing happens while this owner's island reset is running (its discards)
	 * or when the owner has no ledger (gametest cats, saves from before the bloodline rule).
	 */
	@Override
	public void remove(RemovalReason reason) {
		boolean counts = !deathHandled && reason.shouldDestroy() && level() instanceof ServerLevel
			&& getOwnerReference() != null;
		super.remove(reason);
		if (!counts || !(level() instanceof ServerLevel server)) return;
		java.util.UUID owner = getOwnerReference().getUUID();
		if (!com.thecat.event.BloodlineHandler.tracksDeaths(server.getServer(), owner)) return;
		deathHandled = true;
		TheCatMod.LOGGER.info("thecat: special cat of {} removed ({}) without dying; treated as a death", owner, reason);
		spawnBloodline(server);
	}

	/** The two bloodline cats and the ledger update; Skyblock worlds only (elsewhere the special cat simply dies). */
	private void spawnBloodline(ServerLevel server) {
		if (!com.thecat.event.SkyblockWorld.isSkyblock(server.getServer())) return;
		{
			java.util.UUID owner = getOwnerReference() == null ? null : getOwnerReference().getUUID();
			java.util.List<String> ids = new java.util.ArrayList<>();
			for (int i = 0; i < BLOODLINE_KITTENS; i++) {
				BloodlineCatEntity kitten = TheCatMod.BLOODLINE_CAT.create(server, EntitySpawnReason.EVENT);
				if (kitten == null) continue;
				kitten.snapTo(getX(), getY(), getZ(), getYRot(), 0.0F);
				kitten.bindToOwner(owner);
				if (server.addFreshEntity(kitten)) ids.add(kitten.getStringUUID());
			}
			if (ids.size() < BLOODLINE_KITTENS)
				TheCatMod.LOGGER.warn("thecat: only {} of {} bloodline cats spawned at {}", ids.size(), BLOODLINE_KITTENS, blockPosition());
			if (owner != null) com.thecat.event.BloodlineHandler.onSpecialCatDied(server.getServer(), owner, ids);
		}
	}

	// ---- persistence ----

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putInt("bond", bond);
		if (bondDay != UNSET) out.putLong("bondDay", bondDay);
		out.putInt("bondGainedToday", bondGainedToday);
		if (lastFedDay != UNSET) out.putLong("lastFedDay", lastFedDay);
		out.putLong("hostileUntilDay", hostileUntilDay);
		out.putLong("lastSeenDay", lastSeenDay);
		out.putInt("hunger", hungerState.hunger());
		out.putInt("drainTimer", hungerState.drainTimer());
		out.putInt("starveTimer", hungerState.starveTimer());
		if (isEmerging()) out.putInt("emergeTicks", getEmergeTicks());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		bond = in.getIntOr("bond", 0);
		bondDay = in.getLongOr("bondDay", UNSET);
		bondGainedToday = in.getIntOr("bondGainedToday", 0);
		lastFedDay = in.getLongOr("lastFedDay", UNSET);
		hostileUntilDay = in.getLongOr("hostileUntilDay", 0L);
		lastSeenDay = in.getLongOr("lastSeenDay", Long.MIN_VALUE);
		hungerState = new HungerBar.State(
			in.getIntOr("hunger", HungerBar.MAX),
			in.getIntOr("drainTimer", 0),
			in.getIntOr("starveTimer", 0));
		setEmergeTicks(in.getIntOr("emergeTicks", 0));
	}

	// ---- data ----

	private static Map<String, FoodTier> loadFoodTiers() {
		Map<String, FoodTier> map = new HashMap<>();
		try (InputStream is = SpecialCatEntity.class.getResourceAsStream("/data/thecat/food_tiers.json")) {
			if (is == null) throw new IllegalStateException("missing data/thecat/food_tiers.json");
			JsonObject root = JsonParser.parseReader(new InputStreamReader(is, StandardCharsets.UTF_8)).getAsJsonObject();
			for (FoodTier tier : FoodTier.values()) {
				put(map, root.getAsJsonArray(tier.name().toLowerCase(java.util.Locale.ROOT)), tier);
			}
		} catch (java.io.IOException e) {
			throw new IllegalStateException("failed to read food_tiers.json", e);
		}
		return Map.copyOf(map);
	}

	private static void put(Map<String, FoodTier> map, JsonArray arr, FoodTier tier) {
		if (arr != null) arr.forEach(e -> map.put(e.getAsString(), tier));
	}
}
