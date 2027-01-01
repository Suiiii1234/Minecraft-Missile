package com.example.realmissiles.client;

import com.example.realmissiles.BlastEntity;
import com.example.realmissiles.MissileConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

/** Boom and screen shake, delayed by the time the sound takes to arrive (343 m/s). */
final class BlastFeedback {
	private static final double BLOCKS_PER_TICK = 343.0 / 20;

	static void tick(MinecraftClient client) {
		if (client.world == null || client.player == null || client.isPaused()) return;
		for (Entity entity : client.world.getEntities()) {
			if (!(entity instanceof BlastEntity blast)) continue;
			double distance = Math.sqrt(client.player.squaredDistanceTo(blast));
			float radius = blast.getRadius();
			int since = blast.age - (1 + (int) (distance / BLOCKS_PER_TICK));
			if (since == 0) {
				// Volume above 1 makes a sound carry further. Far blasts sound deeper.
				float pitch = distance > radius * 4 ? 0.5f : 0.7f;
				client.world.playSoundClient(blast.getX(), blast.getY(), blast.getZ(),
						SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.BLOCKS,
						4 + radius / 2, pitch, false);
				client.world.playSoundClient(blast.getX(), blast.getY(), blast.getZ(),
						SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.BLOCKS,
						radius / 4, 0.6f, false);
			}
			if (MissileConfig.get().screenShake && since >= 0 && since < 16) {
				float strength = (float) (Math.min(1, radius / 20) * Math.max(0, 1 - distance / (radius * 7))
						* (1 - since / 16.0)) * 2.5f;
				if (strength > 0) {
					var random = client.world.getRandom();
					client.player.setYaw(client.player.getYaw() + (random.nextFloat() - 0.5f) * strength);
					client.player.setPitch(client.player.getPitch() + (random.nextFloat() - 0.5f) * strength);
				}
			}
		}
	}
}
