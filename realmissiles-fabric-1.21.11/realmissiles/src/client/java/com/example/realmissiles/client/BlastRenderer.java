package com.example.realmissiles.client;

import com.example.realmissiles.BlastEntity;
import com.example.realmissiles.RealMissiles;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Quaternionf;

import java.util.Random;

/**
 * The explosion: orange flash, fireball, ground shockwave, dirt thrown up by the hit and a rising
 * smoke column. Worked out from the age and a fixed random seed. Times are in ticks.
 *
 * <p>The animation frames in textures/fx come from the GPL-3.0 mod "Incoming" by ZentixUA.
 */
public class BlastRenderer extends EntityRenderer<BlastEntity, BlastRenderState> {
	private static final Identifier FIREBALL = fx("fireball");
	private static final Identifier BALL = fx("ball");
	private static final Identifier DIRT = fx("dirt");
	private static final Identifier DEBRIS = fx("debris");
	private static final Identifier SMOKE = fx("smoke");
	private static final Identifier COLUMN = fx("column");
	private static final Identifier FIRE = fx("fire");
	private static final Identifier RING = fx("ring");
	private static final Identifier FLASH = fx("flash");
	private static final Identifier SPARK = fx("spark");

	private static Identifier fx(String name) {
		return RealMissiles.id("textures/fx/" + name + ".png");
	}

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
		long seed = state.seed;
		int light = state.light;
		float life = BlastEntity.lifetime(r);
		Quaternionf facing = new Quaternionf(camera.orientation);

		// Smoke column that keeps rising, with a cap on the big blasts.
		lit(queue, matrices, SMOKE, buffer -> {
			Random random = new Random(seed);
			int puffs = 22 + (int) r;
			for (int i = 0; i < puffs; i++) {
				float angle = random.nextFloat() * 6.2832f;
				float spread = (float) Math.sqrt(random.nextFloat());
				float height = random.nextFloat();
				float born = 6 + random.nextFloat() * 24;
				float shade = random.nextFloat();
				float age = t - born;
				if (age <= 0) continue;
				float rise = ease(age / (50 + r * 2));
				boolean cap = r >= 14 && i % 3 == 0;
				float out = cap ? r * (0.2f + 0.8f * spread) * rise : r * 0.45f * spread * (0.4f + 0.6f * rise);
				float y = (cap ? r * (2.2f + 0.4f * height) : r * 2f * height) * rise + age * 0.025f;
				float size = r * (cap ? 0.6f : 0.42f) * (0.45f + 0.55f * rise) + age * 0.01f;
				float alpha = Math.min(1, age / 8) * (1 - clamp((t - life * 0.5f) / (life * 0.5f)));
				int grey = (int) (45 + shade * 30 + 80 * clamp(age / life));
				int glow = (int) (190 * (1 - clamp(age / 28))); // lit orange by the fire at first
				buffer.put((float) Math.cos(angle) * out, y, (float) Math.sin(angle) * out, size,
						(int) (clamp(age / 90) * 15), 4, argb(alpha * 0.92f, grey + glow, grey + glow / 2, grey), light);
			}
		}, facing);

		// The hit on the ground: a column of earth straight up.
		if (t < 60) {
			lit(queue, matrices, COLUMN, buffer -> {
				float alpha = 1 - clamp((t - 30) / 30);
				float size = r * (0.5f + 0.9f * ease(t / 16));
				buffer.put(0, size * 0.8f, 0, size, (int) (clamp(t / 55) * 15), 4,
						argb(alpha, 125, 100, 75), light);
			}, facing);
		}

		// Clods and dirt bursting outwards.
		if (t < 80) {
			lit(queue, matrices, DIRT, buffer -> {
				Random random = new Random(seed * 17);
				int bursts = 7 + (int) (r / 3);
				for (int i = 0; i < bursts; i++) {
					float angle = 6.2832f * (i + random.nextFloat()) / bursts;
					float dist = r * (0.5f + 0.7f * random.nextFloat()) * ease(t / 22);
					float up = r * (0.3f + 0.7f * random.nextFloat());
					float y = up * ease(t / 18) - r * 0.6f * clamp((t - 20) / 60);
					float size = r * 0.5f * (0.4f + 0.6f * ease(t / 14));
					buffer.put((float) Math.cos(angle) * dist, y, (float) Math.sin(angle) * dist, size,
							(int) (clamp(t / 70) * 15), 4, argb(1 - clamp((t - 45) / 35), 140, 112, 82), light);
				}
			}, facing);
		}

		// Shockwave: a ring flat on the ground with a wall of dust riding on it.
		float p = t / (16 + r * 1.3f);
		float front = r * 5 * ease(p * 0.8f) + 1;
		if (p < 1) {
			queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(RING), (entry, buffer) -> {
				flat(entry, buffer, front, 0.4f, argb((1 - p) * 1.0f, 255, 235, 200));
				flat(entry, buffer, front * 0.93f, 1.4f, argb((1 - p) * 0.6f, 255, 255, 255));
			});
		}
		if (t < 30 + r * 2) {
			lit(queue, matrices, DEBRIS, buffer -> {
				Random random = new Random(seed * 53);
				int count = 26 + (int) (r * 1.6f);
				float fade = 1 - clamp((t - r) / (30 + r));
				for (int i = 0; i < count; i++) {
					float angle = 6.2832f * (i + random.nextFloat()) / count;
					float dist = front * (0.86f + random.nextFloat() * 0.14f);
					float size = 1 + r * 0.16f + t * 0.03f;
					buffer.put((float) Math.cos(angle) * dist, size * 0.4f - 0.8f, (float) Math.sin(angle) * dist,
							size, (int) (clamp(t / 60) * 15), 4, argb(fade * 0.85f, 185, 165, 135), light);
				}
			}, facing);
		}

		// White-to-orange core.
		if (t < 45) {
			glow(queue, matrices, BALL, buffer -> {
				float size = r * (0.5f + 0.9f * ease(t / 12));
				buffer.put(0, r * 0.5f + t * r * 0.012f, 0, size, (int) (clamp(t / 45) * 15), 4,
						argb(1 - clamp((t - 30) / 15), 255, 255, 255), Billboards.FULL_BRIGHT);
			}, facing);
		}

		// Rolling flames.
		float burn = 40 + r;
		if (t < burn) {
			glow(queue, matrices, FIREBALL, buffer -> {
				Random random = new Random(seed * 31);
				int count = 6 + (int) (r / 3);
				for (int i = 0; i < count; i++) {
					float angle = random.nextFloat() * 6.2832f;
					float dist = r * 0.65f * random.nextFloat() * ease(t / 14);
					float size = r * (0.55f + 0.4f * random.nextFloat()) * (0.5f + 0.5f * ease(t / 10));
					float y = r * (0.35f + 0.8f * random.nextFloat()) * ease(t / 20) + t * r * 0.01f;
					int frame = (int) (clamp(t / burn + random.nextFloat() * 0.08f) * 47);
					buffer.put((float) Math.cos(angle) * dist, y, (float) Math.sin(angle) * dist, size,
							frame, 8, argb(1, 255, 255, 255), Billboards.FULL_BRIGHT);
				}
			}, facing);
		}

		// Fires left burning in the crater.
		if (t > 10 && t < life * 0.8f) {
			glow(queue, matrices, FIRE, buffer -> {
				Random random = new Random(seed * 977);
				int flames = 10 + (int) r;
				float alpha = 1 - clamp((t - life * 0.5f) / (life * 0.3f));
				for (int i = 0; i < flames; i++) {
					float angle = random.nextFloat() * 6.2832f;
					float dist = (float) Math.sqrt(random.nextFloat()) * r * 0.8f;
					float size = 0.8f + r * 0.06f;
					// Lower towards the middle, where the crater is deepest.
					float y = -0.6f * (r - dist) + size * 0.6f;
					buffer.put((float) Math.cos(angle) * dist, y, (float) Math.sin(angle) * dist, size,
							((int) (t / 2) + i) % 8, 4, argb(alpha, 255, 255, 255), Billboards.FULL_BRIGHT);
				}
			}, facing);
		}

		// The orange flash lighting up the sky around the hit.
		if (t < 24) {
			float fade = (1 - t / 24) * (1 - t / 24);
			queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(FLASH), (entry, buffer) -> {
				Billboards.draw(entry, buffer, facing, 0, r, 0, r * 9, argb(fade, 255, 135, 20),
						Billboards.FULL_BRIGHT);
				Billboards.draw(entry, buffer, facing, 0, r, 0, r * 4.5f, argb(fade, 255, 185, 60),
						Billboards.FULL_BRIGHT);
				if (t < 4) {
					Billboards.draw(entry, buffer, facing, 0, r, 0, r * 3, argb(1, 255, 250, 220),
							Billboards.FULL_BRIGHT);
				}
			});
		}

		// Sparks.
		if (t < 50) {
			queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(SPARK), (entry, buffer) -> {
				Random random = new Random(seed * 131);
				for (int i = 0; i < 70; i++) {
					float angle = random.nextFloat() * 6.2832f;
					float speed = r * (0.04f + 0.09f * random.nextFloat());
					float lift = r * (0.05f + 0.11f * random.nextFloat());
					float y = lift * t - 0.004f * r * t * t;
					float alpha = 1 - clamp(t / (25 + 25 * random.nextFloat()));
					if (y < -1 || alpha <= 0) continue;
					Billboards.draw(entry, buffer, facing, (float) Math.cos(angle) * speed * t, y,
							(float) Math.sin(angle) * speed * t, 0.35f + r * 0.03f,
							argb(alpha, 255, 190, 80), Billboards.FULL_BRIGHT);
				}
			});
		}
		super.render(state, matrices, queue, camera);
	}

	/** Places one animation frame of an atlas in the world. */
	private interface Sprites {
		void put(float x, float y, float z, float size, int frame, int columns, int color, int light);
	}

	private interface Painter {
		void paint(Sprites sprites);
	}

	/** Shaded by the world's light, like smoke and earth. */
	private static void lit(OrderedRenderCommandQueue queue, MatrixStack matrices, Identifier texture,
			Painter painter, Quaternionf facing) {
		queue.submitCustom(matrices, RenderLayers.entityTranslucent(texture),
				(entry, buffer) -> painter.paint(sprites(entry, buffer, texture, facing)));
	}

	/** Gives off its own light, like fire. */
	private static void glow(OrderedRenderCommandQueue queue, MatrixStack matrices, Identifier texture,
			Painter painter, Quaternionf facing) {
		queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(texture),
				(entry, buffer) -> painter.paint(sprites(entry, buffer, texture, facing)));
	}

	private static Sprites sprites(MatrixStack.Entry entry, VertexConsumer buffer, Identifier texture,
			Quaternionf facing) {
		// Rows in each atlas: the fireball has 48 frames in 8 columns, the others are 4 wide.
		int rows = texture.equals(FIREBALL) ? 6 : texture.equals(FIRE) ? 2 : 4;
		return (x, y, z, size, frame, columns, color, light) -> Billboards.frame(entry, buffer, facing,
				x, y, z, size, color, light, frame % columns, frame / columns, columns, rows);
	}

	/** A square lying flat on the ground. */
	private static void flat(MatrixStack.Entry entry, VertexConsumer buffer, float half, float y, int color) {
		float[][] corners = {{-half, -half, 0, 0}, {-half, half, 0, 1}, {half, half, 1, 1}, {half, -half, 1, 0}};
		for (int k = 0; k < 8; k++) { // both sides
			float[] c = corners[k < 4 ? k : 7 - k];
			Billboards.vertex(entry, buffer, c[0], y, c[1], c[2], c[3], color, Billboards.FULL_BRIGHT);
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
