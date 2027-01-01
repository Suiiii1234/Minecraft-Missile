package dev.zircon;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

/** Sneak + use on a launcher links it; use while looking at a target fires the linked launcher. */
public class DesignatorItem extends TipItem {
    private static final int SIGHT_RANGE = 512;

    public DesignatorItem(Properties properties) {
        super(properties, "zircon.tip.designator");
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        if (player == null || !player.isSecondaryUseActive() || !level.getBlockState(pos).is(Zircon.LAUNCHER.get())) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            CustomData.update(DataComponents.CUSTOM_DATA, context.getItemInHand(), tag -> {
                tag.putIntArray("launcher", new int[]{pos.getX(), pos.getY(), pos.getZ()});
                tag.putString("dimension", level.dimension().location().toString());
            });
            player.displayClientMessage(Component.translatable("zircon.msg.linked"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel server) {
            Component message = designate(server, player, stack);
            player.displayClientMessage(message, true);
            player.getCooldowns().addCooldown(this, 10);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private Component designate(ServerLevel level, Player player, ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        int[] at = tag.getIntArray("launcher");
        if (at.length != 3) {
            return Component.translatable("zircon.msg.no_link");
        }
        BlockPos launcher = new BlockPos(at[0], at[1], at[2]);
        if (!level.dimension().location().toString().equals(tag.getString("dimension"))) {
            return Component.translatable("zircon.msg.gone");
        }
        HitResult hit = player.pick(SIGHT_RANGE, 1f, false);
        if (hit.getType() == HitResult.Type.MISS) {
            return Component.translatable("zircon.msg.no_target", SIGHT_RANGE);
        }
        Component error = Launching.fire(level, launcher, hit.getLocation());
        if (error != null) {
            return error;
        }
        BlockPos target = BlockPos.containing(hit.getLocation());
        return Component.translatable("zircon.msg.launched", target.getX(), target.getY(), target.getZ())
                .withStyle(ChatFormatting.RED);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        int[] at = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntArray("launcher");
        if (at.length == 3) {
            lines.add(Component.translatable("zircon.tip.linked", at[0], at[1], at[2]).withStyle(ChatFormatting.GREEN));
        }
    }
}
