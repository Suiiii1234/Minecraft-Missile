package com.example.realmissiles.client;

import com.example.realmissiles.RealMissiles;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

public class RealMissilesClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRendererRegistry.register(RealMissiles.MISSILE_ENTITY, MissileRenderer::new);
		EntityRendererRegistry.register(RealMissiles.BLAST_ENTITY, BlastRenderer::new);
		ClientTickEvents.END_CLIENT_TICK.register(BlastFeedback::tick);
		HudElementRegistry.addLast(RealMissiles.id("flash"), FlashOverlay::render);
	}
}
