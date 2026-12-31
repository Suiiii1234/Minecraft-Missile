package com.example.realmissiles;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Custom explosion. Vanilla explosions get patchy and laggy at large sizes, so blocks
 * are removed in a sphere, spread over several ticks.
 */
public final class Craters {
	private static final Deque<Job> JOBS = new ArrayDeque<>();

	public static void explode(ServerWorld world, Vec3d pos, MissileDef def, Entity source, Entity owner) {
		double radius = def.blastRadius;
		world.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, pos.x, pos.y, pos.z,
				(int) Math.ceil(radius / 2), radius / 3, radius / 4, radius / 3, 0);
		world.spawnParticles(ParticleTypes.LARGE_SMOKE, true, true, pos.x, pos.y, pos.z,
				(int) (radius * 20), radius / 3, radius / 3, radius / 3, 0.1);
		world.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ENTITY_GENERIC_EXPLODE.value(),
				SoundCategory.BLOCKS, (float) (radius / 2), 0.7f);

		// Damage falls off linearly and reaches zero at twice the block radius.
		double reach = radius * 2;
		for (Entity e : world.getOtherEntities(source, Box.of(pos, reach * 2, reach * 2, reach * 2))) {
			double d = Math.sqrt(e.squaredDistanceTo(pos));
			if (d < reach) {
				e.damage(world, world.getDamageSources().explosion(source, owner),
						(float) (def.maxDamage * (1 - d / reach)));
			}
		}

		if (MissileConfig.get().destroyBlocks) {
			JOBS.add(new Job(world, BlockPos.ofFloored(pos), radius));
		}
	}

	public static void tick() {
		Job job = JOBS.peek();
		if (job != null && job.run(MissileConfig.get().blocksPerTick)) JOBS.poll();
	}

	public static void clear() {
		JOBS.clear();
	}

	private static final class Job {
		private final ServerWorld world;
		private final BlockPos center;
		private final double radius;
		private final int r;
		private int x, y, z;

		Job(ServerWorld world, BlockPos center, double radius) {
			this.world = world;
			this.center = center;
			this.radius = radius;
			this.r = (int) Math.ceil(radius);
			x = -r;
			y = r;
			z = -r;
		}

		/** Works top-down. Returns true when finished. */
		boolean run(int budget) {
			BlockPos.Mutable pos = new BlockPos.Mutable();
			while (budget-- > 0) {
				double edge = radius * (0.88 + 0.12 * world.getRandom().nextDouble());
				if (x * x + y * y + z * z <= edge * edge) {
					pos.set(center.getX() + x, center.getY() + y, center.getZ() + z);
					if (!world.isOutOfHeightLimit(pos) && world.isChunkLoaded(pos)) {
						BlockState state = world.getBlockState(pos);
						if (!state.isAir() && state.getHardness(world, pos) >= 0
								&& state.getBlock().getBlastResistance() <= MissileConfig.get().maxBlastResistance) {
							world.setBlockState(pos, Blocks.AIR.getDefaultState());
						}
					}
				}
				if (++x > r) {
					x = -r;
					if (++z > r) {
						z = -r;
						if (--y < -r) return true;
					}
				}
			}
			return false;
		}
	}
}
