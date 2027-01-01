package com.example.realmissiles;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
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
		// The fireball, smoke, shockwave and sound are drawn by each player's game.
		BlastEntity blast = new BlastEntity(RealMissiles.BLAST_ENTITY, world);
		blast.setRadius((float) radius);
		blast.setPosition(pos.x, pos.y + 1, pos.z);
		world.spawnEntity(blast);
		throwDebris(world, pos, radius);

		// Damage falls off linearly and reaches zero at twice the block radius.
		double reach = radius * 2;
		for (Entity e : world.getOtherEntities(source, Box.of(pos, reach * 2, reach * 2, reach * 2))) {
			double d = Math.sqrt(e.squaredDistanceTo(pos));
			if (d < reach) {
				e.damage(world, world.getDamageSources().explosion(source, owner),
						(float) (def.maxDamage * (1 - d / reach)));
				// Throw things away from the blast.
				Vec3d push = new Vec3d(e.getX() - pos.x, e.getY() - pos.y + 1, e.getZ() - pos.z)
						.normalize().multiply(2.2 * (1 - d / reach));
				e.addVelocity(push.x, push.y, push.z);
				e.knockedBack = true;
			}
		}

		if (MissileConfig.get().destroyBlocks) {
			JOBS.add(new Job(world, BlockPos.ofFloored(pos), radius));
		}
	}

	/** Chunks of whatever the ground is made of, thrown up and out. */
	private static void throwDebris(ServerWorld world, Vec3d pos, double radius) {
		var random = world.getRandom();
		BlockPos center = BlockPos.ofFloored(pos);
		int pieces = (int) Math.min(400, radius * 20);
		for (int i = 0; i < pieces; i++) {
			BlockPos sample = center.add(random.nextInt(5) - 2, -random.nextInt(3), random.nextInt(5) - 2);
			BlockState state = world.getBlockState(sample);
			if (state.isAir()) continue;
			double angle = random.nextDouble() * Math.PI * 2;
			// A count of 0 makes the three offsets the particle's velocity.
			world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, state), true, true,
					pos.x + Math.cos(angle) * radius * 0.2, pos.y + 1, pos.z + Math.sin(angle) * radius * 0.2,
					0, Math.cos(angle), 0.6 + random.nextDouble() * 1.8, Math.sin(angle),
					0.5 + random.nextDouble() * radius * 0.08);
		}
	}

	public static void tick() {
		Job job = JOBS.peek();
		if (job != null && job.run(MissileConfig.get().blocksPerTick)) {
			JOBS.poll();
			if (MissileConfig.get().scorchGround) job.scorch();
		}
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

		/** Burns the ground in and around the finished crater. */
		void scorch() {
			var random = world.getRandom();
			double outer = radius * 1.5;
			int attempts = (int) (outer * outer * 2);
			BlockPos.Mutable pos = new BlockPos.Mutable();
			for (int i = 0; i < attempts; i++) {
				double angle = random.nextDouble() * Math.PI * 2;
				double dist = Math.sqrt(random.nextDouble()) * outer;
				int px = center.getX() + (int) Math.round(Math.cos(angle) * dist);
				int pz = center.getZ() + (int) Math.round(Math.sin(angle) * dist);
				for (int py = center.getY() + r; py >= center.getY() - r - 2; py--) {
					pos.set(px, py, pz);
					if (world.isOutOfHeightLimit(pos) || !world.isChunkLoaded(pos)) break;
					BlockState state = world.getBlockState(pos);
					if (state.isAir()) continue;
					if (state.getHardness(world, pos) >= 0
							&& state.getBlock().getBlastResistance() <= MissileConfig.get().maxBlastResistance
							&& state.getFluidState().isEmpty()) {
						int pick = random.nextInt(4);
						world.setBlockState(pos, (pick == 0 ? Blocks.BLACKSTONE : pick == 1 ? Blocks.GRAVEL
								: pick == 2 ? Blocks.COARSE_DIRT : Blocks.TUFF).getDefaultState());
						BlockPos above = pos.up();
						if (random.nextInt(14) == 0 && world.getBlockState(above).isAir()) {
							world.setBlockState(above, Blocks.FIRE.getDefaultState());
						}
					}
					break;
				}
			}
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
