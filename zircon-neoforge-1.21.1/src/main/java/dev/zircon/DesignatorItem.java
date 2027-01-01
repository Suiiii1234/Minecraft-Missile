package dev.zircon;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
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

/** Use while looking at a target to fire; sneak + use on a launcher links that one instead. */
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
            Designation.link(context.getItemInHand(), level, pos);
            player.displayClientMessage(Component.translatable("zircon.msg.linked"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel server) {
            HitResult hit = player.pick(SIGHT_RANGE, 1f, false);
            Component message = hit.getType() == HitResult.Type.MISS
                    ? Component.translatable("zircon.msg.no_target", SIGHT_RANGE)
                    : Designation.strike(server, player, stack, hit.getLocation());
            player.displayClientMessage(message, true);
            player.getCooldowns().addCooldown(this, 10);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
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
