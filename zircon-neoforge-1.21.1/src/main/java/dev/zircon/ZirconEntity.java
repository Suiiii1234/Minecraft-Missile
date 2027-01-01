package dev.zircon;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

public class ZirconEntity extends Entity implements IEntityWithComplexSpawn {
    private static final EntityDataAccessor<Integer> FLIGHT_TICKS =
            SynchedEntityData.defineId(ZirconEntity.class, EntityDataSerializers.INT);
    /** Distance from the middle of the stack to the nose. */
    private static final double NOSE = 4.6;

    private Vec3 launcherFloor = Vec3.ZERO;
    private Vec3 target = Vec3.ZERO;
    private double cruiseSpeed = 5;
    private Trajectory path;
    private int age;
    private int stalled;
    private boolean diving;
    private final LongSet forced = new LongOpenHashSet();

    public ZirconEntity(EntityType<? extends ZirconEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
        setNoGravity(true);
    }

    public void launch(Vec3 launcherFloor, Vec3 target) {
        this.launcherFloor = launcherFloor;
        this.target = target;
        this.cruiseSpeed = ZirconConfig.CRUISE_SPEED.get();
        setPos(path().position(0));
    }

    /** Loads the chunks at the start of the flight, so a launcher far from every player still fires. */
    public void holdLaunchChunks(ServerLevel level) {
        keepLoaded(level, path(), 0);
    }

    public Trajectory path() {
        if (path == null) {
            path = new Trajectory(launcherFloor, target, cruiseSpeed);
        }
        return path;
    }

    public int flightTicks() {
        return age;
    }

    public boolean boosting() {
        return age <= Trajectory.BOOST_TICKS;
    }

    public Vec3 target() {
        return target;
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel server) {
            serverTick(server);
        } else {
            clientTick();
        }
    }

    private void serverTick(ServerLevel level) {
        Trajectory p = path();
        double from = p.distanceAt(age);
        double to = p.distanceAt(age + 1);
        keepLoaded(level, p, from);
        Vec3 next = p.position(to);
        if (!level.isPositionEntityTicking(BlockPos.containing(next))) {
            if (++stalled > 600) {
                discard();
            }
            return;
        }
        stalled = 0;

        // what the nose sweeps through this tick; the first blocks are the launcher's own cleared column
        if (to > 12) {
            Vec3 a = p.position(from).add(p.direction(from).scale(NOSE));
            Vec3 b = next.add(p.direction(to).scale(NOSE));
            BlockHitResult hit = level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
            if (hit.getType() != HitResult.Type.MISS) {
                detonate(level, hit.getLocation());
                return;
            }
        }
        if (to >= p.length()) {
            detonate(level, target);
            return;
        }

        age++;
        entityData.set(FLIGHT_TICKS, age);
        setPos(next);

        if (age == Trajectory.BOOST_TICKS + 1) {
            BoosterEntity booster = Zircon.BOOSTER.get().create(level);
            if (booster != null) {
                booster.setPos(next.subtract(p.direction(to).scale(3)));
                booster.setDeltaMovement(p.direction(to).scale(1.2));
                level.addFreshEntity(booster);
            }
            play(level, Zircon.BOOM_SOUND.get(), 10f);
        } else if (!boosting() && age % 12 == 0) {
            play(level, Zircon.CRUISE_SOUND.get(), 10f);
        }
        if (!diving && !boosting() && p.direction(to).y < -0.5) {
            diving = true;
            play(level, Zircon.DIVE_SOUND.get(), 12f);
        }
    }

    private void play(ServerLevel level, SoundEvent sound, float volume) {
        level.playSound(null, getX(), getY(), getZ(), sound, SoundSource.NEUTRAL, volume, 1f);
    }

    /** Forces the chunks under the missile and just ahead of it, and lets go of the ones behind. */
    private void keepLoaded(ServerLevel level, Trajectory p, double distance) {
        LongSet wanted = new LongOpenHashSet();
        for (double ahead = 0; ahead <= 96; ahead += 8) {
            Vec3 at = p.position(distance + ahead);
            wanted.add(ChunkPos.asLong(BlockPos.containing(at)));
        }
        for (long chunk : wanted) {
            if (!forced.contains(chunk)) {
                Zircon.TICKETS.forceChunk(level, this, ChunkPos.getX(chunk), ChunkPos.getZ(chunk), true, true);
                forced.add(chunk);
            }
        }
        for (long chunk : forced.toLongArray()) {
            if (!wanted.contains(chunk)) {
                release(level, chunk);
            }
        }
    }

    private void release(ServerLevel level, long chunk) {
        Zircon.TICKETS.forceChunk(level, this, ChunkPos.getX(chunk), ChunkPos.getZ(chunk), false, true);
        forced.remove(chunk);
    }

    private void detonate(ServerLevel level, Vec3 at) {
        setDeltaMovement(path().direction(path().distanceAt(age)).scale(cruiseSpeed));   // the warhead's axis
        discard();
        Warhead.detonate(level, this, at);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel server && reason.shouldDestroy()) {
            for (long chunk : forced.toLongArray()) {
                release(server, chunk);
            }
        }
        super.remove(reason);
    }

    private void clientTick() {
        int server = entityData.get(FLIGHT_TICKS);
        age++;
        if (Math.abs(age - server) > 2) {
            age = server;
        }
        Trajectory p = path();
        double from = p.distanceAt(Math.max(0, age - 1));
        double to = p.distanceAt(age);
        setPos(p.position(to));
        trail(p, from, to);
    }

    private void trail(Trajectory p, double from, double to) {
        int steps = (int) Math.ceil((to - from) / 0.7) + 1;
        double tail = boosting() ? 4.9 : 1.7;   // the booster is gone after separation
        for (int i = 0; i < steps; i++) {
            double d = from + (to - from) * i / steps;
            Vec3 dir = p.direction(d);
            Vec3 at = p.position(d).subtract(dir.scale(tail));
            if (boosting()) {
                particle(ParticleTypes.CAMPFIRE_COSY_SMOKE, at, 0.35, -0.02);
                particle(ParticleTypes.LARGE_SMOKE, at, 0.25, 0);
                particle(ParticleTypes.FLAME, at, 0.15, -0.1);
            } else if (i % 2 == 0) {
                particle(ParticleTypes.CLOUD, at, 0.08, 0);
            }
        }
        if (age < 16) {   // exhaust bouncing off the ground around the launcher
            for (int i = 0; i < 24; i++) {
                double angle = random.nextDouble() * Math.PI * 2;
                double speed = 0.15 + random.nextDouble() * 0.35;
                level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, launcherFloor.x, launcherFloor.y + 0.3,
                        launcherFloor.z, Math.cos(angle) * speed, 0.02, Math.sin(angle) * speed);
            }
        }
    }

    private void particle(ParticleOptions type, Vec3 at, double spread, double rise) {
        level().addParticle(type, true, at.x + random.nextGaussian() * spread, at.y + random.nextGaussian() * spread,
                at.z + random.nextGaussian() * spread, random.nextGaussian() * 0.01, rise, random.nextGaussian() * 0.01);
    }

    // The client flies the same curve itself; ignore the coarse position packets.
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 1024 * 1024;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(FLIGHT_TICKS, 0);
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        buf.writeVec3(launcherFloor);
        buf.writeVec3(target);
        buf.writeDouble(cruiseSpeed);
        buf.writeVarInt(age);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        launcherFloor = buf.readVec3();
        target = buf.readVec3();
        cruiseSpeed = buf.readDouble();
        age = buf.readVarInt();
        path = null;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        put(tag, "launcher", launcherFloor);
        put(tag, "target", target);
        tag.putDouble("speed", cruiseSpeed);
        tag.putInt("age", age);
        tag.putLongArray("forced", forced.toLongArray());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        launcherFloor = get(tag, "launcher");
        target = get(tag, "target");
        cruiseSpeed = tag.getDouble("speed");
        age = tag.getInt("age");
        entityData.set(FLIGHT_TICKS, age);
        forced.clear();
        for (long chunk : tag.getLongArray("forced")) {
            forced.add(chunk);
        }
        path = null;
    }

    private static void put(CompoundTag tag, String key, Vec3 v) {
        tag.putDouble(key + "X", v.x);
        tag.putDouble(key + "Y", v.y);
        tag.putDouble(key + "Z", v.z);
    }

    private static Vec3 get(CompoundTag tag, String key) {
        return new Vec3(tag.getDouble(key + "X"), tag.getDouble(key + "Y"), tag.getDouble(key + "Z"));
    }
}
