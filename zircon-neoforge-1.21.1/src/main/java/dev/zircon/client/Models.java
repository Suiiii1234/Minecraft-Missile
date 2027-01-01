package dev.zircon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.model.data.ModelData;

final class Models {
    static void solid(ModelResourceLocation id, PoseStack pose, MultiBufferSource buffers, int light) {
        draw(id, pose, buffers, RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS), light);
    }

    static void glowing(ModelResourceLocation id, PoseStack pose, MultiBufferSource buffers) {
        draw(id, pose, buffers, RenderType.entityTranslucentEmissive(InventoryMenu.BLOCK_ATLAS), 0xF000F0);
    }

    private static void draw(ModelResourceLocation id, PoseStack pose, MultiBufferSource buffers, RenderType type,
                             int light) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(id);
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(type), null, model,
                1f, 1f, 1f, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    private Models() {
    }
}
