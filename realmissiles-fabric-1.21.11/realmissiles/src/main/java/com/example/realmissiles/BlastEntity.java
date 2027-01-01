package com.example.realmissiles;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.world.World;

/** An invisible marker that lives as long as the explosion animation. */
public class BlastEntity extends Entity {
	private static final TrackedData<Float> RADIUS =
			DataTracker.registerData(BlastEntity.class, TrackedDataHandlerRegistry.FLOAT);

	public BlastEntity(EntityType<? extends BlastEntity> type, World world) {
		super(type, world);
		this.noClip = true;
	}

	public void setRadius(float radius) {
		dataTracker.set(RADIUS, radius);
	}

	public float getRadius() {
		return dataTracker.get(RADIUS);
	}

	public static int lifetime(float radius) {
		return 260 + (int) (radius * 8);
	}

	@Override
	public void tick() {
		super.tick();
		if (getEntityWorld() instanceof ServerWorld && age > lifetime(getRadius())) discard();
	}

	@Override
	public boolean shouldRender(double squaredDistance) {
		return squaredDistance < 320 * 320;
	}

	@Override
	protected void initDataTracker(DataTracker.Builder builder) {
		builder.add(RADIUS, 1f);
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
