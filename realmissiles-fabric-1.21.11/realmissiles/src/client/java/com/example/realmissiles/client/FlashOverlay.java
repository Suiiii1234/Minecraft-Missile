package com.example.realmissiles.client;

import com.example.realmissiles.BlastEntity;
import com.example.realmissiles.MissileConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;

/** Washes the screen out for a moment. Light arrives at once, unlike the sound. */
final class FlashOverlay {
	static void render(DrawContext context, RenderTickCounter counter) {
		MinecraftClient client = MinecraftClient.getInstance();
		if (client.world == null || client.player == null || !MissileConfig.get().screenFlash) return;
		float strongest = 0;
		for (Entity entity : client.world.getEntities()) {
			if (!(entity instanceof BlastEntity blast)) continue;
			float radius = blast.getRadius();
			float age = blast.age + counter.getTickProgress(false);
			float duration = 10 + radius * 0.6f;
			if (age >= duration) continue;
			double distance = Math.sqrt(client.player.squaredDistanceTo(blast));
			float closeness = (float) Math.max(0, 1 - distance / (radius * 14));
			float left = 1 - age / duration;
			strongest = Math.max(strongest, Math.min(1, closeness * 1.6f) * left * left);
		}
		int alpha = (int) (strongest * 235);
		if (alpha > 3) {
			context.fill(0, 0, context.getScaledWindowWidth(), context.getScaledWindowHeight(),
					(alpha << 24) | 0xFFF4DC);
		}
	}
}
