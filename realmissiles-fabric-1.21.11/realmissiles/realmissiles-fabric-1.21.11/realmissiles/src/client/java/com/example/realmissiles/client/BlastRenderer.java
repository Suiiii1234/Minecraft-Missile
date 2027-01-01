package com.example.realmissiles.client;

import com.example.realmissiles.BlastEntity;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Quaternionf;

import java.util.Random;

/**
 * The explosion animation: flash, fireball, sparks, ground shockwave and a rising smoke column.
 * Everything is worked out from the age and a fixed random seed. Times are in ticks.
 */
public class BlastRenderer extends EntityRenderer<BlastEntity, BlastRenderState> {
	public BlastRenderer(EntityRendererFactory.Context context) {
		super(context);
	}

	@Override
	public BlastRenderState createRenderState() {
		return new BlastRenderState();
	}

	@Override
	public void updateRenderState(BlastEntity entity, BlastRenderState state, float tickDelta) {
		super.updateRenderState(entity, state, tickDelta);
		state.radius = entity.getRadius();
		state.seed = entity.getId();
	}

	/** Much bigger than its hitbox, so never skip it for being off screen. */
	@Override
	public boolean canBeCulled(BlastEntity entity) {
		return false;
	}

	@Override
	public void render(BlastRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue,
			CameraRenderState camera) {
		float t = state.age;
		float r = state.radius;
		int seed = state.seed;
		int light = state.light;
		float life = BlastEntity.lifetime(r);
		Quaternionf facing = new Quaternionf(camera.orientation);

		// Smoke column, with a mushroom cap on the big ones.
		queue.submitCustom(matrices, RenderLayers.entityTranslucent(Billboards.SMOKE), (entry, buffer) -> {
			Random random = new Random(seed);
			int puffs = 50 + (int) (r * 3);
			for (int i = 0; i < puffs; i++) {
				float angle = random.nextFloat() * 6.2832f;
				float spread = (float) Math.sqrt(random.nextFloat());
				float height = random.nextFloat();
				float born = 3 + random.nextFloat() * 25;
				float shade = random.nextFloat();
				float age = t - born;
				if (age <= 0) continue;
				float rise = ease(age / (40 + r * 2));
				boolean cap = r >= 14 && i % 3 == 0;
				float out = cap ? r * (0.3f + 0.8f * spread) * rise : r * 0.55f * spread * (0.4f + 0.6f * rise);
				float y = cap ? r * (2.1f + 0.45f * height) * rise : r * 1.9f * height * rise;
				y += age * 0.02f;
				float size = r * (cap ? 0.45f : 0.3f) * (0.45f + 0.55f * rise) + age * 0.008f;
				float alpha = Math.min(1, age / 6) * (1 - clamp((t - life * 0.55f) / (life * 0.45f)));
				int grey = (int) (35 + shade * 35 + 70 * clamp(age / life));
				int glow = (int) (150 * (1 - clamp(age / 22))); // lit from inside at first
				Billboards.draw(entry, buffer, facing, (float) Math.cos(angle) * out, y,
						(float) Math.sin(angle) * out, size,
						argb(alpha * 0.85f, grey + glow, grey + glow / 3, grey), light);
			}

			// Dust wall racing along the ground.
			float ring = Math.min(r * 3.2f, t * 2.2f);
			float fade = 1 - clamp(ring / (r * 3.2f)) * 0.6f - clamp((t - r * 1.5f) / 40);
			if (fade > 0) {
				int count = 30 + (int) (r * 3);
				for (int i = 0; i < count; i++) {
					float angle = 6.2832f * (i + random.nextFloat()) / count;
					float dist = ring * (0.9f + random.nextFloat() * 0.2f);
					float size = 0.8f + r * 0.14f + t * 0.025f;
					Billboards.draw(entry, buffer, facing, (float) Math.cos(angle) * dist, size * 0.3f - 0.8f,
							(float) Math.sin(angle) * dist, size, argb(fade * 0.6f, 160, 145, 120), light);
				}
			}
		});

		// Fireball.
		if (t < 45) {
			queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(Billboards.FIRE), (entry, buffer) -> {
				Random random = new Random(seed * 31L);
				int puffs = 36 + (int) r;
				float grow = ease(t / 14);
				float alpha = 1 - clamp((t - 12) / 30);
				for (int i = 0; i < puffs; i++) {
					float angle = random.nextFloat() * 6.2832f;
					float up = random.nextFloat();
					float flat = (float) Math.sqrt(1 - up * up);
					float dist = r * (0.2f + 0.65f * random.nextFloat()) * grow;
					float size = r * (0.2f + 0.2f * random.nextFloat()) * (0.4f + 0.6f * grow);
					float cool = clamp(t / 35 + random.nextFloat() * 0.3f);
					Billboards.draw(entry, buffer, facing, (float) Math.cos(angle) * flat * dist,
							up * dist + t * r * 0.012f, (float) Math.sin(angle) * flat * dist, size,
							argb(alpha, 255, (int) (255 - 150 * cool), (int) (235 - 200 * cool)),
							Billboards.FULL_BRIGHT);
				}
			});
		}

		// Initial flash and flying sparks.
		if (t < 50) {
			queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(Billboards.GLOW), (entry, buffer) -> {
				if (t < 6) {
					Billboards.draw(entry, buffer, facing, 0, r * 0.3f, 0, r * (2 + t * 0.4f),
							argb(1 - t / 6, 255, 245, 215), Billboards.FULL_BRIGHT);
				}
				Random random = new Random(seed * 131L);
				for (int i = 0; i < 40; i++) {
					float angle = random.nextFloat() * 6.2832f;
					float speed = r * (0.04f + 0.07f * random.nextFloat());
					float lift = r * (0.05f + 0.1f * random.nextFloat());
					float y = lift * t - 0.004f * r * t * t;
					float alpha = 1 - clamp(t / (25 + 25 * random.nextFloat()));
					if (y < -1 || alpha <= 0) continue;
					Billboards.draw(entry, buffer, facing, (float) Math.cos(angle) * speed * t, y,
							(float) Math.sin(angle) * speed * t, 0.15f + r * 0.015f,
							argb(alpha, 255, 190, 80), Billboards.FULL_BRIGHT);
				}
			});
		}
		super.render(state, matrices, queue, camera);
	}

	private static float clamp(float v) {
		return Math.max(0, Math.min(1, v));
	}

	/** Fast at first, then slowing. */
	private static float ease(float v) {
		float left = 1 - clamp(v);
		return 1 - left * left * left;
	}

	private static int argb(float alpha, int red, int green, int blue) {
		return ((int) (clamp(alpha) * 255) << 24) | (Math.min(255, red) << 16)
				| (Math.min(255, green) << 8) | Math.min(255, blue);
	}
}
