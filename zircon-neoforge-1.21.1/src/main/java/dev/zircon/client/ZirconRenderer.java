package dev.zircon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.zircon.Trajectory;
import dev.zircon.ZirconEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;

public class ZirconRenderer extends EntityRenderer<ZirconEntity> {
    public ZirconRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(ZirconEntity missile, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light) {
        Trajectory path = missile.path();
        int age = missile.flightTicks();
        double distance = Mth.lerp(partialTick, path.distanceAt(Math.max(0, age - 1)), path.distanceAt(age));
        Vec3 dir = path.direction(distance);
        double flat = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        double heading = flat > 0.05 ? Math.atan2(dir.x, dir.z) : path.bearing();

        pose.pushPose();
        pose.mulPose(Axis.YP.rotation((float) heading));
        pose.mulPose(Axis.XP.rotation((float) -Math.atan2(dir.y, flat)));
        Models.solid(ZirconClient.BODY, pose, buffers, light);
        boolean boosting = missile.boosting();
        if (boosting) {
            Models.solid(ZirconClient.BOOSTER, pose, buffers, light);
        }
        float flicker = 0.85f + 0.3f * Mth.frac((age + partialTick) * 0.73f);
        pose.translate(0, 0, boosting ? -4.65f : -1.45f);
        float width = boosting ? 1.4f : 0.8f;
        pose.scale(width, width, (boosting ? 4.5f : 2.6f) * flicker);
        Models.glowing(ZirconClient.FLAME, pose, buffers);
        pose.popPose();
        super.render(missile, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(ZirconEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
