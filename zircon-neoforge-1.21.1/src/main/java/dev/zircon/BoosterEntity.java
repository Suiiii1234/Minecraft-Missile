package dev.zircon;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;

/** The dropped first stage: falls, tumbles and disappears. Harmless. */
public class BoosterEntity extends Entity {
    public BoosterEntity(EntityType<? extends BoosterEntity> type, Level level) {
        super(type, level);
        noCulling = true;
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(getDeltaMovement().scale(0.98).add(0, -0.06, 0));
        move(MoverType.SELF, getDeltaMovement());
        if (!level().isClientSide && (onGround() || tickCount > 200)) {
            discard();
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
