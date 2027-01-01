package dev.zircon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.zircon.BoosterEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

public class BoosterRenderer extends EntityRenderer<BoosterEntity> {
    public BoosterRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(BoosterEntity booster, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light) {
        pose.pushPose();
        pose.mulPose(Axis.XP.rotationDegrees(-90 + (booster.tickCount + partialTick) * 6));
        pose.translate(0, 0, 3);   // the model sits at the tail of the stack; tumble about its own middle
        Models.solid(ZirconClient.BOOSTER, pose, buffers, light);
        pose.popPose();
        super.render(booster, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(BoosterEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
