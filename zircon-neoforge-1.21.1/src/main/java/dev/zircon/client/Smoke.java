package dev.zircon.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.zircon.Zircon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** CI check (-Dzircon.screenshot=true): draw every model, save zircon.png, quit. Does nothing otherwise. */
@EventBusSubscriber(modid = Zircon.ID, value = Dist.CLIENT)
public final class Smoke {
    private static int ticks;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("zircon.screenshot")) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null || mc.getOverlay() != null) {
            return;
        }
        ticks++;
        if (ticks == 20) {
            for (ModelResourceLocation id : new ModelResourceLocation[]{ZirconClient.BODY, ZirconClient.BOOSTER,
                    ZirconClient.FLAME}) {
                if (mc.getModelManager().getModel(id) == mc.getModelManager().getMissingModel()) {
                    throw new IllegalStateException("Missing model " + id);
                }
            }
            mc.setScreen(new Gallery());
        } else if (ticks == 60) {
            Screenshot.grab(mc.gameDirectory, "zircon.png", mc.getMainRenderTarget(), message -> {
            });
        } else if (ticks == 100) {
            mc.stop();
        }
    }

    private static final class Gallery extends Screen {
        Gallery() {
            super(Component.literal("Zircon"));
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            g.fill(0, 0, width, height, 0xFF283346);
            float unit = width / 13f;
            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(width / 2f, height * 0.4f, 200);
            pose.scale(unit, -unit, unit);
            pose.mulPose(Axis.YP.rotationDegrees(90));     // nose to the right
            pose.mulPose(Axis.ZP.rotationDegrees(-15));
            Lighting.setupLevel();
            Models.solid(ZirconClient.BODY, pose, g.bufferSource(), 0xF000F0);
            Models.solid(ZirconClient.BOOSTER, pose, g.bufferSource(), 0xF000F0);
            pose.translate(0, 0, -4.65f);
            pose.scale(1.4f, 1.4f, 2f);
            Models.glowing(ZirconClient.FLAME, pose, g.bufferSource());
            g.flush();
            pose.popPose();
            int x = width / 2 - 40;
            for (ItemStack stack : new ItemStack[]{new ItemStack(Zircon.LAUNCHER_ITEM.get()),
                    new ItemStack(Zircon.MISSILE_ITEM.get()), new ItemStack(Zircon.DESIGNATOR.get())}) {
                g.renderItem(stack, x, height - 40);
                x += 32;
            }
        }
    }

    private Smoke() {
    }
}
