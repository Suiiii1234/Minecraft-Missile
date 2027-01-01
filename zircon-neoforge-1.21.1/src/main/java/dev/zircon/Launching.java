package dev.zircon;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class Launching {
    static final int CLEARANCE = 40;

    private Launching() {
    }

    /** Fires the launcher at the target. Returns why not, or null once the missile is away. */
    @Nullable
    public static Component fire(ServerLevel level, BlockPos launcher, Vec3 target) {
        level.getChunkAt(launcher);   // the linked launcher may be far from the player
        BlockState state = level.getBlockState(launcher);
        if (!state.is(Zircon.LAUNCHER.get())) {
            return Component.translatable("zircon.msg.gone");
        }
        if (!state.getValue(LauncherBlock.LOADED)) {
            return Component.translatable("zircon.msg.empty");
        }
        double range = Math.hypot(target.x - launcher.getX() - 0.5, target.z - launcher.getZ() - 0.5);
        if (range < ZirconConfig.MIN_RANGE.get()) {
            return Component.translatable("zircon.msg.too_close", ZirconConfig.MIN_RANGE.get());
        }
        if (range > ZirconConfig.MAX_RANGE.get()) {
            return Component.translatable("zircon.msg.no_target", ZirconConfig.MAX_RANGE.get());
        }
        for (int dy = 1; dy <= CLEARANCE; dy++) {
            BlockPos above = launcher.above(dy);
            if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty()) {
                return Component.translatable("zircon.msg.blocked");
            }
        }
        ZirconEntity missile = Zircon.MISSILE.get().create(level);
        if (missile == null) {
            return Component.translatable("zircon.msg.gone");
        }
        missile.launch(Vec3.atBottomCenterOf(launcher), target);
        if (!level.addFreshEntity(missile)) {
            return Component.translatable("zircon.msg.gone");
        }
        missile.holdLaunchChunks(level);
        level.setBlockAndUpdate(launcher, state.setValue(LauncherBlock.LOADED, false));
        Zircon.LAUNCHER.get().scheduleReload(level, launcher);
        level.playSound(null, launcher, Zircon.LAUNCH_SOUND.get(), SoundSource.BLOCKS, 12f, 1f);
        return null;
    }
}
