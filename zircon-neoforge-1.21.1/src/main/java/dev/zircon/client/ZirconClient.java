package dev.zircon.client;

import dev.zircon.Zircon;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

@EventBusSubscriber(modid = Zircon.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ZirconClient {
    static final ModelResourceLocation BODY = model("weapon/body");
    static final ModelResourceLocation BOOSTER = model("weapon/booster");
    static final ModelResourceLocation FLAME = model("weapon/flame");

    private static ModelResourceLocation model(String path) {
        return ModelResourceLocation.standalone(Zircon.id(path));
    }

    @SubscribeEvent
    static void models(ModelEvent.RegisterAdditional event) {
        event.register(BODY);
        event.register(BOOSTER);
        event.register(FLAME);
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Zircon.MISSILE.get(), ZirconRenderer::new);
        event.registerEntityRenderer(Zircon.BOOSTER.get(), BoosterRenderer::new);
    }
}
