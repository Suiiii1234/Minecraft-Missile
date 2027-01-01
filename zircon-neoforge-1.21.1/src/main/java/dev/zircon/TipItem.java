package dev.zircon;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public class TipItem extends Item {
    private final String tip;

    public TipItem(Properties properties, String tip) {
        super(properties);
        this.tip = tip;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(tip).withStyle(ChatFormatting.GRAY));
    }
}
