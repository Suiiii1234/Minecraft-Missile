package dev.zircon;

import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What the designator does once it has a target: pick or place a launcher and fire it. */
public final class Designation {
    /** A summoned launcher farther than this from the player is picked up and placed again. */
    private static final double KEEP_DISTANCE = 48;

    private Designation() {
    }

    public static void link(ItemStack designator, Level level, BlockPos launcher) {
        CustomData.update(DataComponents.CUSTOM_DATA, designator, tag -> {
            tag.putIntArray("launcher", new int[]{launcher.getX(), launcher.getY(), launcher.getZ()});
            tag.putString("dimension", level.dimension().location().toString());
        });
    }

    @Nullable
    public static BlockPos linked(ItemStack designator) {
        int[] at = designator.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntArray("launcher");
        return at.length == 3 ? new BlockPos(at[0], at[1], at[2]) : null;
    }

    /** Returns the message for the player. */
    public static Component strike(ServerLevel level, Player player, ItemStack designator, Vec3 target) {
        CompoundTag tag = designator.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        BlockPos launcher = linked(designator);
        if (launcher != null && level.dimension().location().toString().equals(tag.getString("dimension"))) {
            level.getChunkAt(launcher);
            BlockState state = level.getBlockState(launcher);
            if (state.is(Zircon.LAUNCHER.get())) {
                boolean summoned = state.getValue(LauncherBlock.SUMMONED);
                if (!summoned || launcher.getCenter().distanceTo(player.position()) <= KEEP_DISTANCE) {
                    if (!state.getValue(LauncherBlock.LOADED) && ZirconConfig.RELOAD_SECONDS.get() > 0) {
                        Zircon.LAUNCHER.get().scheduleReload(level, launcher);
                        return Component.translatable("zircon.msg.reloading");
                    }
                    return fire(level, launcher, target);
                }
                level.setBlockAndUpdate(launcher, Blocks.AIR.defaultBlockState());
            }
        }
        return deploy(level, player, designator, target);
    }

    private static Component fire(ServerLevel level, BlockPos launcher, Vec3 target) {
        Component error = Launching.fire(level, launcher, target);
        if (error != null) {
            return error;
        }
        BlockPos at = BlockPos.containing(target);
        return Component.translatable("zircon.msg.launched", at.getX(), at.getY(), at.getZ()).withStyle(ChatFormatting.RED);
    }

    private static Component deploy(ServerLevel level, Player player, ItemStack designator, Vec3 target) {
        if (!ZirconConfig.AUTO_DEPLOY.get() || !player.mayBuild()) {
            return Component.translatable("zircon.msg.no_link");
        }
        double range = Math.hypot(target.x - player.getX(), target.z - player.getZ());
        int closest = ZirconConfig.MIN_RANGE.get() + 12;   // the launcher may stand up to 10 blocks nearer
        if (range < closest) {
            return Component.translatable("zircon.msg.too_close", closest);
        }
        if (range > ZirconConfig.MAX_RANGE.get()) {
            return Component.translatable("zircon.msg.no_target", ZirconConfig.MAX_RANGE.get());
        }
        BlockPos spot = findSpot(level, player);
        if (spot == null) {
            return Component.translatable("zircon.msg.no_room");
        }
        level.setBlockAndUpdate(spot, Zircon.LAUNCHER.get().defaultBlockState()
                .setValue(LauncherBlock.LOADED, true).setValue(LauncherBlock.SUMMONED, true));
        level.playSound(null, spot, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 2f, 0.5f);
        link(designator, level, spot);
        return fire(level, spot, target);
    }

    /** Open, solid ground a few blocks from the player, starting behind them so the canister is not in the way. */
    @Nullable
    private static BlockPos findSpot(ServerLevel level, Player player) {
        double behind = Math.toRadians(player.getYRot() + 270);
        for (int radius = 5; radius <= 10; radius++) {
            for (int step = 0; step < 16; step++) {
                // 0, +1, -1, +2, -2 ... sixteenths of a turn away from straight behind
                double angle = behind + (step % 2 == 0 ? -step / 2 : (step + 1) / 2) * Math.PI / 8;
                int x = (int) Math.floor(player.getX() + Math.cos(angle) * radius);
                int z = (int) Math.floor(player.getZ() + Math.sin(angle) * radius);
                for (int dy = 4; dy >= -6; dy--) {
                    BlockPos pos = new BlockPos(x, player.getBlockY() + dy, z);
                    if (fits(level, player, pos)) {
                        return pos;
                    }
                }
            }
        }
        return null;
    }

    private static boolean fits(ServerLevel level, Player player, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (level.isOutsideBuildHeight(pos) || !state.canBeReplaced() || !state.getFluidState().isEmpty()
                || !level.mayInteract(player, pos)
                || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
            return false;
        }
        for (int dy = 1; dy <= Launching.CLEARANCE; dy++) {
            BlockPos above = pos.above(dy);
            if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty()) {
                return false;
            }
        }
        return true;
    }
}
