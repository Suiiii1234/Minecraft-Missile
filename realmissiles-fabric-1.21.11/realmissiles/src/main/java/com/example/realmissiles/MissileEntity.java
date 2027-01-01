package com.example.realmissiles;

import com.google.gson.Gson;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.PositionInterpolator;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

public class MissileEntity extends Entity {
	private static final Gson GSON = new Gson();
	/** The model is synced from the server, so every player sees the server's config. */
	private static final TrackedData<String> MODEL =
			DataTracker.registerData(MissileEntity.class, TrackedDataHandlerRegistry.STRING);

	private final PositionInterpolator interpolator = new PositionInterpolator(this, 1);
	private MissileDef def;
	private Entity owner;
	private Vec3d start;
	private Vec3d target;
	private double arc;
	private int flightTicks;
	private int progress;

	private String cachedJson = "";
	private MissileDef.Model cachedModel = new MissileDef.Model();

	public MissileEntity(EntityType<? extends MissileEntity> type, World world) {
		super(type, world);
		this.noClip = true;
	}

	public void launch(MissileDef def, Entity owner, Vec3d start, Vec3d target, boolean fromSky) {
		this.def = def;
		this.owner = owner;
		this.start = start;
		this.target = target;
		double distance = start.distanceTo(target);
		this.arc = fromSky ? 0 : switch (def.flight) {
			case "ballistic" -> distance * 0.5;
			case "cruise" -> Math.min(12, distance * 0.2);
			default -> 0;
		};
		this.flightTicks = Math.max(5, (int) Math.ceil((distance + arc) / (def.speed / 20.0)));
		dataTracker.set(MODEL, GSON.toJson(def.model));
		setPosition(start);
		face(pointAt(1.0 / flightTicks).subtract(start));
	}

	public MissileDef.Model getModel() {
		String json = dataTracker.get(MODEL);
		if (!json.equals(cachedJson)) {
			cachedJson = json;
			cachedModel = json.isEmpty() ? new MissileDef.Model() : GSON.fromJson(json, MissileDef.Model.class);
		}
		return cachedModel;
	}

	private Vec3d pointAt(double s) {
		return start.lerp(target, s).add(0, arc * 4 * s * (1 - s), 0);
	}

	private void face(Vec3d dir) {
		setYaw((float) Math.toDegrees(Math.atan2(dir.x, dir.z)));
		setPitch((float) -Math.toDegrees(Math.atan2(dir.y, dir.horizontalLength())));
	}

	@Override
	public void tick() {
		super.tick();
		if (!(getEntityWorld() instanceof ServerWorld world)) {
			interpolator.tick();
			return;
		}
		if (def == null) {
			discard();
			return;
		}
		progress++;
		Vec3d from = new Vec3d(getX(), getY(), getZ());
		Vec3d to = pointAt(Math.min(1.0, (double) progress / flightTicks));

		BlockHitResult hit = world.raycast(new RaycastContext(from, to,
				RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.ANY, this));
		if (hit.getType() != HitResult.Type.MISS) {
			detonate(world, hit.getPos());
			return;
		}
		if (progress >= flightTicks) {
			detonate(world, to);
			return;
		}
		if (!world.isChunkLoaded(BlockPos.ofFloored(to))) {
			discard();
			return;
		}
		face(to.subtract(from));
		if (flightTicks - progress == 30) {
			world.playSound(null, target.x, target.y, target.z, SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH,
					SoundCategory.PLAYERS, 6.0f, 0.5f);
		}
		if (progress % 4 == 1) {
			// Marks where it will land.
			world.spawnParticles(ParticleTypes.FLAME, true, true,
					target.x, target.y + 0.2, target.z, 6, 0.6, 0.1, 0.6, 0.01);
		}
		setPosition(to);
		// Several points per tick, so that fast missiles leave an unbroken trail.
		for (int i = 0; i < 6; i++) {
			Vec3d point = from.lerp(to, i / 6.0);
			world.spawnParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true,
					point.x, point.y, point.z, 1, 0.08, 0.08, 0.08, 0.002);
			world.spawnParticles(ParticleTypes.FLAME, true, true,
					point.x, point.y, point.z, 1, 0.1, 0.1, 0.1, 0.01);
		}
	}

	private void detonate(ServerWorld world, Vec3d pos) {
		Craters.explode(world, pos, def, this, owner);
		discard();
	}

	@Override
	public PositionInterpolator getInterpolator() {
		return interpolator;
	}

	@Override
	public boolean shouldRender(double squaredDistance) {
		return squaredDistance < 256 * 256;
	}

	@Override
	protected void initDataTracker(DataTracker.Builder builder) {
		builder.add(MODEL, "");
	}

	@Override
	public boolean damage(ServerWorld world, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void readCustomData(ReadView view) {
	}

	@Override
	protected void writeCustomData(WriteView view) {
	}
}
