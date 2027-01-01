package com.example.realmissiles.client;

import com.example.realmissiles.BlastEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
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
						argb(alpha * 0.85f, grey + glow, grey + glow * 2 / 3, grey + glow / 8), light);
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

		drawShockwave(queue, matrices, t, r);

		// Fires burning on the ground afterwards.
		if (t > 8 && t < life * 0.8f) {
			queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(Billboards.FIRE), (entry, buffer) -> {
				Random random = new Random(seed * 977L);
				int flames = 10 + (int) r;
				float alpha = 1 - clamp((t - life * 0.5f) / (life * 0.3f));
				for (int i = 0; i < flames; i++) {
					float angle = random.nextFloat() * 6.2832f;
					float dist = (float) Math.sqrt(random.nextFloat()) * r * 0.8f;
					float flicker = 0.75f + 0.25f * (float) Math.sin(t * 0.9f + i * 2.1f);
					float size = (0.5f + r * 0.05f) * flicker;
					// Lower towards the middle, where the crater is deepest.
					float y = -0.6f * (r - dist) + size * 0.5f;
					Billboards.draw(entry, buffer, facing, (float) Math.cos(angle) * dist, y,
							(float) Math.sin(angle) * dist, size, argb(alpha, 255, 220, 120), Billboards.FULL_BRIGHT);
				}
			});
		}

		// Fireball: rolling yellow-orange lobes around a white-hot middle, inside a wide orange glow.
		if (t < 75) {
			float grow = ease(t / 12);
			float fadeOut = 1 - clamp((t - 35) / 40);
			queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(Billboards.GLOW), (entry, buffer) ->
					Billboards.draw(entry, buffer, facing, 0, r * 0.9f, 0, r * (2.2f + 1.6f * grow),
							argb(0.75f * fadeOut, 255, 150, 30), Billboards.FULL_BRIGHT));
			queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(Billboards.FIRE), (entry, buffer) -> {
				Random random = new Random(seed * 31L);
				int puffs = 60 + (int) (r * 2);
				for (int i = 0; i < puffs; i++) {
					float angle = random.nextFloat() * 6.2832f;
					float up = random.nextFloat();
					float flat = (float) Math.sqrt(1 - up * up);
					float dist = r * (0.15f + 0.85f * random.nextFloat()) * grow;
					float size = r * (0.22f + 0.28f * random.nextFloat()) * (0.4f + 0.6f * grow);
					float cool = clamp(t / 60 + random.nextFloat() * 0.35f - 0.1f);
					float churn = (float) Math.sin(t * 0.25f + i) * r * 0.04f;
					// Cools from white-yellow to orange. Green stays high so it never turns red.
					Billboards.draw(entry, buffer, facing, (float) Math.cos(angle) * flat * dist + churn,
							up * dist * 1.1f + t * r * 0.012f + r * 0.15f, (float) Math.sin(angle) * flat * dist, size,
							argb(fadeOut, 255, (int) (255 - 75 * cool), (int) (220 - 180 * cool)),
							Billboards.FULL_BRIGHT);
				}
			});
			queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(Billboards.GLOW), (entry, buffer) ->
					Billboards.draw(entry, buffer, facing, 0, r * 0.55f + t * r * 0.01f, 0, r * 0.9f * grow,
							argb(1 - clamp((t - 10) / 30), 255, 250, 210), Billboards.FULL_BRIGHT));
		}

		// Initial flash and flying sparks.
		if (t < 50) {
			queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(Billboards.GLOW), (entry, buffer) -> {
				if (t < 14) {
					float fade = 1 - t / 14;
					// Drawn high enough that the ground does not hide it. A hot core inside a wide halo.
					Billboards.draw(entry, buffer, facing, 0, r * 0.9f, 0, r * (3 + t * 0.25f),
							argb(fade, 255, 215, 150), Billboards.FULL_BRIGHT);
					Billboards.draw(entry, buffer, facing, 0, r * 0.9f, 0, r * 1.4f,
							argb(fade, 255, 255, 245), Billboards.FULL_BRIGHT);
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

	/** Solid 3D shapes: a dust wall and bright ring on the ground, and a pressure dome in the air. */
	private static void drawShockwave(OrderedRenderCommandQueue queue, MatrixStack matrices, float t, float r) {
		float p = t / (14 + r * 1.2f);
		if (p >= 1) return;
		float ring = r * 5 * (1 - (1 - p) * (1 - p)) + 1;
		float fade = 1 - p * p;
		float height = 2 + r * 0.35f;
		queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(Billboards.WAVE), (entry, buffer) -> {
			// Dust wall.
			band(entry, buffer, ring, -3, ring * 1.04f, height, argb(fade * 0.8f, 205, 185, 155));
			// Bright ring hugging the ground.
			band(entry, buffer, ring, 0.6f, ring * 0.72f, 0.3f, argb(fade * 0.9f, 255, 240, 210));
			// Dome of compressed air.
			if (p < 0.75f) {
				float dome = ring * 0.85f;
				int color = argb((0.75f - p) * 0.7f, 235, 242, 255);
				for (int i = 0; i < 8; i++) {
					double a0 = Math.PI / 2 * i / 8;
					double a1 = Math.PI / 2 * (i + 1) / 8;
					band(entry, buffer, (float) Math.cos(a0) * dome, (float) Math.sin(a0) * dome,
							(float) Math.cos(a1) * dome, (float) Math.sin(a1) * dome, color);
				}
			}
		});
	}

	/** A ring-shaped strip between (radius0, y0) and (radius1, y1), visible from both sides. */
	private static void band(MatrixStack.Entry entry, VertexConsumer buffer, float radius0, float y0,
			float radius1, float y1, int color) {
		int sides = 48;
		for (int i = 0; i < sides; i++) {
			float a = 6.2832f * i / sides;
			float b = 6.2832f * (i + 1) / sides;
			float ax = (float) Math.cos(a), az = (float) Math.sin(a);
			float bx = (float) Math.cos(b), bz = (float) Math.sin(b);
			float u0 = i / 6f, u1 = (i + 1) / 6f;
			float[][] corners = {
					{ax * radius0, y0, az * radius0, u0, 1}, {bx * radius0, y0, bz * radius0, u1, 1},
					{bx * radius1, y1, bz * radius1, u1, 0}, {ax * radius1, y1, az * radius1, u0, 0}};
			for (int k = 0; k < 8; k++) {
				float[] c = corners[k < 4 ? k : 7 - k];
				buffer.vertex(entry, c[0], c[1], c[2])
						.color(color)
						.texture(c[3], c[4])
						.overlay(OverlayTexture.DEFAULT_UV)
						.light(Billboards.FULL_BRIGHT)
						.normal(entry, 0, 1, 0);
			}
		}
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
