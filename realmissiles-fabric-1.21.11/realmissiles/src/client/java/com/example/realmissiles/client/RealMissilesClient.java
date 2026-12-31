package com.example.realmissiles.client;

import com.example.realmissiles.RealMissiles;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class RealMissilesClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRendererRegistry.register(RealMissiles.MISSILE_ENTITY, MissileRenderer::new);
	}
}
