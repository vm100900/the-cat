package com.thecat.goal;

import com.thecat.entity.HostileDogEntity;
import com.thecat.logic.ChewRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * When the dog's target cannot be reached by pathfinding, walks a straight line from the dog to the
 * target and chews the first solid, non-immune block on it (immune blocks are routed around by trying
 * neighbouring cells). Between blocks the goal steps the dog toward the target itself. Progress per
 * block position is kept on the dog for as long as that block is unchanged (stopping, switching blocks, sleeping and
 * reloading keep it); the block breaks (no drops) at {@link ChewRules#ticksToBreak(String)}.
 */
public class ChewBlockGoal extends Goal {
	private static final int SEARCH_INTERVAL = 10;
	/** Ticks spent with nothing to chew (just walking) before the goal yields to pathfinding/melee. */
	public static final int MAX_IDLE_TICKS = 40;
	/** Max squared distance from the dog's centre to a block's centre to chew it. */
	private static final double REACH_SQR = 2.0D * 2.0D;
	private static final double RAY_STEP = 0.25D;

	private final HostileDogEntity dog;
	private BlockPos current;
	private int cooldown;
	private int idleTicks;
	private int searchCooldown;
	/** Next stair cell to stand on in stair mode, set by findBlocking when its cells are already open. */
	private BlockPos stairStep;
	private static final int IDLE_SEARCH_INTERVAL = 5;
	public static final int STUCK_COOLDOWN = 100;
	/** Times the straight-line search met a solid block it may not chew (immune id or unbreakable); gametests. */
	private int immuneHits;

	public int getImmuneHits() { return immuneHits; }
	public int getIdleTicks() { return idleTicks; }
	public int getCooldown() { return cooldown; }

	public ChewBlockGoal(HostileDogEntity dog) {
		this.dog = dog;
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		if (dog.isAsleep()) return false;
		if (--cooldown > 0) return false;
		cooldown = SEARCH_INTERVAL;
		LivingEntity target = validTarget();
		if (target == null || !dog.onGround()) return false; // never plan mid-jump/fall
		Path path = dog.getNavigation().createPath(target, 0);
		if (path != null && path.canReach()) return false;
		stairStep = null;
		current = findBlocking(target);
		return current != null || stairStep != null;
	}

	@Override
	public boolean canContinueToUse() {
		return !dog.isAsleep() && validTarget() != null && idleTicks < MAX_IDLE_TICKS;
	}

	@Override
	public void start() {
		idleTicks = 0;
		dog.getNavigation().stop();
	}

	@Override
	public void stop() {
		current = null;
		// Stuck (idle timeout with no progress): back off longer instead of a ~41-tick restart loop.
		cooldown = idleTicks >= MAX_IDLE_TICKS ? STUCK_COOLDOWN : 0;
		idleTicks = 0;
		searchCooldown = 0;
		stairStep = null;
		dog.resetChew(); // crack overlay only: the progress on the block is kept (ChewMemory)
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void tick() {
		LivingEntity target = validTarget();
		if (target == null || !(dog.level() instanceof ServerLevel level)) return;

		if (current != null && !isChewable(current)) current = null;
		if (stairStep != null) {
			int dy = target.blockPosition().getY() - dog.blockPosition().getY();
			boolean reached = dog.onGround() && dog.blockPosition().getX() == stairStep.getX()
				&& dog.blockPosition().getZ() == stairStep.getZ() && dog.blockPosition().getY() >= stairStep.getY();
			if (reached) idleTicks = 0; // stepping onto a stair is real progress
			if (reached || (dy >= -1 && dy <= 1 && dog.onGround())) { stairStep = null; searchCooldown = 0; }
		}
		// While a stair step is planned, never re-plan (a jump lasts longer than the search interval).
		if (stairStep == null && current == null && dog.onGround() && --searchCooldown <= 0) {
			// Cached between searches: re-walk at most every IDLE_SEARCH_INTERVAL ticks while idle.
			searchCooldown = IDLE_SEARCH_INTERVAL;
			current = findBlocking(target);
		}
		if (current == null) {
			idleTicks++;
			if (stairStep != null) {
				// Stair cells are open: step onto the next stair (up or down).
				Vec3 c = Vec3.atBottomCenterOf(stairStep);
				dog.getMoveControl().setWantedPosition(c.x, c.y, c.z, 1.0D);
				if (dog.onGround() && stairStep.getY() > dog.getBlockY()) dog.getJumpControl().jump();
			} else {
				// Nothing in the way on the straight line: walk toward the target.
				dog.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), 1.0D);
			}
			dog.getLookControl().setLookAt(target);
			return;
		}
		idleTicks = 0;
		Vec3 centre = Vec3.atCenterOf(current);
		dog.getLookControl().setLookAt(centre.x, centre.y, centre.z);

		if (dog.getBoundingBox().getCenter().distanceToSqr(centre) > REACH_SQR) {
			// Obstruction is further along the line: approach it first (no chewing at range).
			dog.getMoveControl().setWantedPosition(centre.x, current.getY(), centre.z, 1.0D);
			return;
		}

		if (dog.chewStep(current)) { // progress is remembered per block; breaks at ChewRules.ticksToBreak
			current = null;
			searchCooldown = 0;
		}
	}

	private LivingEntity validTarget() {
		LivingEntity target = dog.getTarget();
		if (target == null || !target.isAlive()) return null;
		double range = HostileDogEntity.TRACK_RANGE;
		return dog.distanceToSqr(target) <= range * range ? target : null;
	}

	/**
	 * Steps along the straight line from the dog's feet-cell centre to the target's feet-cell centre
	 * (and the same line one block higher, the dog's head row). Returns the first solid chewable block.
	 * An immune block on the line is routed around: its neighbours (above, below, and the two
	 * horizontal cells perpendicular to the line) are tried; if none is chewable, null.
	 */
	private BlockPos findBlocking(LivingEntity target) {
		BlockPos own = dog.blockPosition();
		int dy = target.blockPosition().getY() - own.getY();
		if (dy > 1 || dy < -1) return stair(target, own, dy > 0);
		Vec3 from = new Vec3(dog.getX(), own.getY() + 0.5D, dog.getZ());
		Vec3 to = new Vec3(target.getX(), target.blockPosition().getY() + 0.5D, target.getZ());
		BlockPos hit = walk(from, to, own, target.blockPosition());
		if (hit != null) return hit;
		// Same ray from head height (useful when the feet row is immune or the target sits higher).
		return walk(from.add(0, 1, 0), to.add(0, 1, 0), own, target.blockPosition());
	}

	/**
	 * Staircase digging for targets more than one block above or below. Pattern: pick the dominant
	 * horizontal direction toward the target (if the target is within one block horizontally, i.e.
	 * overhead/underfoot, use a spiral: direction = (feet Y mod 4) so each step turns 90 degrees).
	 * Up: clear the cell above the dog (jump room) and the cell above the block ahead (the next stair),
	 * keeping the block ahead as the stair's support. Down: clear the cell ahead and the one below it.
	 * One block of height per one block of horizontal travel; never digs under the dog's own feet.
	 * If a needed cell is immune, the next of the four directions is tried.
	 */
	private BlockPos stair(LivingEntity target, BlockPos own, boolean up) {
		double dx = target.getX() - dog.getX();
		double dz = target.getZ() - dog.getZ();
		Direction first;
		if (dx * dx + dz * dz < 1.0D) {
			first = Direction.from2DDataValue(Math.floorMod(own.getY(), 4));
		} else {
			first = Math.abs(dx) >= Math.abs(dz)
				? (dx >= 0 ? Direction.EAST : Direction.WEST)
				: (dz >= 0 ? Direction.SOUTH : Direction.NORTH);
		}
		Direction dir = first;
		for (int i = 0; i < 4; i++, dir = dir.getClockWise()) {
			BlockPos front = own.relative(dir);
			BlockPos[] cells = up
				? new BlockPos[] {own.above(), front.above()}
				: new BlockPos[] {front, front.below()};
			BlockPos step = up ? front.above() : front.below();
			boolean blocked = false;
			for (BlockPos c : cells) {
				if (isSolid(c) && !isChewable(c)) { blocked = true; immuneHits++; break; }
			}
			if (blocked) continue;
			if (!isSolid(step.below())) continue; // step must stand on solid ground (max 1-block rise/drop)
			for (BlockPos c : cells) {
				if (isSolid(c)) return c.immutable();
			}
			stairStep = step.immutable();
			return null;
		}
		return null;
	}

	private BlockPos walk(Vec3 from, Vec3 to, BlockPos own, BlockPos targetPos) {
		Vec3 delta = to.subtract(from);
		double len = delta.length();
		if (len < 1.0E-3) return null;
		Vec3 step = delta.scale(RAY_STEP / len);
		BlockPos last = null;
		Vec3 p = from;
		for (double t = 0; t <= len; t += RAY_STEP, p = p.add(step)) {
			BlockPos cell = BlockPos.containing(p);
			if (cell.equals(last) || cell.equals(own)) { last = cell; continue; }
			last = cell;
			if (cell.equals(targetPos)) return null;
			if (!isSolid(cell)) continue;
			if (cell.getY() < own.getY()) continue; // level mode: never dig the floor (no pits)
			if (isChewable(cell)) return cell.immutable();
			immuneHits++;
			return routeAround(cell, delta, own);
		}
		return null;
	}

	private BlockPos routeAround(BlockPos immune, Vec3 dir, BlockPos own) {
		List<BlockPos> options = new ArrayList<>();
		boolean alongX = Math.abs(dir.x) >= Math.abs(dir.z);
		options.add(immune.above());
		options.add(immune.below());
		if (alongX) { options.add(immune.relative(Direction.NORTH)); options.add(immune.relative(Direction.SOUTH)); }
		else { options.add(immune.relative(Direction.EAST)); options.add(immune.relative(Direction.WEST)); }
		for (BlockPos o : options) {
			if (o.getY() >= own.getY() && isChewable(o)) return o.immutable();
		}
		return null;
	}

	private boolean isSolid(BlockPos pos) {
		BlockState state = dog.level().getBlockState(pos);
		return !state.isAir() && !state.getCollisionShape(dog.level(), pos).isEmpty();
	}

	/** Solid, breakable (destroy speed not negative) and not an immune id: see HostileDogEntity.isChewable. */
	private boolean isChewable(BlockPos pos) {
		return HostileDogEntity.isChewable(dog.level(), pos);
	}
}
