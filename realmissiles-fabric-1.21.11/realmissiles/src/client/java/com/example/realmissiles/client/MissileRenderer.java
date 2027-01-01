package com.example.realmissiles.client;

import com.example.realmissiles.MissileDef;
import com.example.realmissiles.MissileEntity;
import com.example.realmissiles.RealMissiles;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Builds the missile shape from the numbers in the config. The nose points along +Z. */
public class MissileRenderer extends EntityRenderer<MissileEntity, MissileRenderState> {
	private static final Identifier WHITE = RealMissiles.id("textures/entity/white.png");
	private static final int SIDES = 16;
	// A new renderer is made on every resource reload (F3+T), which also clears this cache.
	private final Map<String, Optional<Mesh>> meshes = new HashMap<>();

	public MissileRenderer(EntityRendererFactory.Context context) {
		super(context);
	}

	@Override
	public MissileRenderState createRenderState() {
		return new MissileRenderState();
	}

	/** The plume reaches far past the hitbox, so never skip it for being off screen. */
	@Override
	public boolean canBeCulled(MissileEntity entity) {
		return false;
	}

	@Override
	public void updateRenderState(MissileEntity entity, MissileRenderState state, float tickDelta) {
		super.updateRenderState(entity, state, tickDelta);
		state.model = entity.getModel();
		state.yaw = entity.getYaw(tickDelta);
		state.pitch = entity.getPitch(tickDelta);
	}

	@Override
	public void render(MissileRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue,
			CameraRenderState camera) {
		MissileDef.Model m = state.model;
		int light = state.light;
		matrices.push();
		matrices.translate(0.0, 0.4, 0.0);
		matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(state.yaw));
		matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(state.pitch));
		float scale = (float) m.renderScale;
		matrices.scale(scale, scale, scale);
		Mesh mesh = meshes.computeIfAbsent(m.mesh == null ? "" : m.mesh, Mesh::load).orElse(null);
		if (mesh != null) {
			// Stretch the model so that length and diameter in the config still work.
			matrices.push();
			float wide = (float) m.diameter / mesh.diameter;
			matrices.scale(wide, wide, (float) m.length / mesh.length);
			queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(mesh.texture),
					(entry, buffer) -> mesh.draw(entry, buffer, light));
			matrices.pop();
		} else {
			queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(WHITE),
					(entry, buffer) -> build(entry, buffer, m, light));
		}
		matrices.pop();

		// Long white-hot exhaust plume behind the tail.
		double yaw = Math.toRadians(state.yaw);
		double pitch = Math.toRadians(state.pitch);
		float dx = (float) (-Math.sin(yaw) * Math.cos(pitch)); // unit vector pointing backwards
		float dy = (float) Math.sin(pitch);
		float dz = (float) (-Math.cos(yaw) * Math.cos(pitch));
		float tail = (float) (m.length / 2 * m.renderScale);
		float width = (float) Math.max(0.35, m.diameter * m.renderScale);
		float plume = (float) Math.max(9, m.length * m.renderScale * 2.5);
		float age = state.age;
		Quaternionf facing = new Quaternionf(camera.orientation);
		queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(Billboards.GLOW), (entry, buffer) -> {
			int steps = 48;
			// Soft pinkish-white halo, widening and fading with distance.
			for (int i = steps - 1; i >= 0; i--) {
				float p = (float) i / steps;
				float d = tail + p * plume;
				float flicker = 0.9f + 0.1f * (float) Math.sin(age * 2.3f + i * 1.7f);
				float size = width * (1.4f + p * 3.2f) * flicker;
				int alpha = (int) (170 * (1 - p));
				Billboards.draw(entry, buffer, facing, dx * d, dy * d + 0.4f, dz * d, size,
						(alpha << 24) | 0xFFE3DC, Billboards.FULL_BRIGHT);
			}
			// Solid white core.
			for (int i = 0; i < steps; i++) {
				float p = (float) i / steps;
				float d = tail + p * plume * 0.75f;
				float size = width * (1.3f + (float) Math.sin(p * 3.1416f) * 0.8f) * (1 - p * 0.6f);
				int alpha = (int) (255 * (1 - p * p));
				Billboards.draw(entry, buffer, facing, dx * d, dy * d + 0.4f, dz * d, size,
						(alpha << 24) | 0xFFFFFF, Billboards.FULL_BRIGHT);
			}
		});
		super.render(state, matrices, queue, camera);
	}

	private static void build(MatrixStack.Entry e, VertexConsumer b, MissileDef.Model m, int light) {
		float half = (float) m.length / 2;
		float radius = (float) m.diameter / 2;
		float noseStart = half - (float) m.noseLength;
		float bandStart = noseStart - (float) m.length * 0.05f;
		int body = color(m.bodyColor);

		tube(e, b, -half, radius * 0.6f, -half, 0, color("#222222"), light); // exhaust cap
		tube(e, b, -half, radius, bandStart, radius, body, light);
		tube(e, b, bandStart, radius, noseStart, radius, color(m.bandColor), light);
		// Rounded (ogive-like) nose in a few steps.
		int steps = 5;
		for (int i = 0; i < steps; i++) {
			float a = (float) i / steps;
			float c = (float) (i + 1) / steps;
			tube(e, b, noseStart + a * (half - noseStart), radius * (1 - a * a),
					noseStart + c * (half - noseStart), radius * (1 - c * c), color(m.noseColor), light);
		}

		fins(e, b, -half, (float) m.tailFinLength, radius, (float) m.tailFinSpan / 2, 4, color(m.finColor), light);
		if (m.wingSpan > 0) {
			float len = (float) m.wingLength;
			fins(e, b, -len / 2, len, radius, (float) m.wingSpan / 2, 2, color(m.finColor), light);
		}
	}

	private static void tube(MatrixStack.Entry e, VertexConsumer b, float z0, float r0, float z1, float r1,
			int color, int light) {
		for (int i = 0; i < SIDES; i++) {
			double a0 = Math.PI * 2 * i / SIDES;
			double a1 = Math.PI * 2 * (i + 1) / SIDES;
			float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
			float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
			vertex(e, b, c0 * r0, s0 * r0, z0, c0, s0, 0, color, light);
			vertex(e, b, c1 * r0, s1 * r0, z0, c1, s1, 0, color, light);
			vertex(e, b, c1 * r1, s1 * r1, z1, c1, s1, 0, color, light);
			vertex(e, b, c0 * r1, s0 * r1, z1, c0, s0, 0, color, light);
		}
	}

	/** Swept fins: count 4 gives a cross, count 2 gives a left and right wing. */
	private static void fins(MatrixStack.Entry e, VertexConsumer b, float z, float length, float inner,
			float outer, int count, int color, int light) {
		if (outer <= inner || length <= 0) return;
		for (int i = 0; i < count; i++) {
			double a = Math.PI * 2 * i / count;
			float c = (float) Math.cos(a), s = (float) Math.sin(a);
			vertex(e, b, c * inner, s * inner, z, -s, c, 0, color, light);
			vertex(e, b, c * outer, s * outer, z, -s, c, 0, color, light);
			vertex(e, b, c * outer, s * outer, z + length * 0.5f, -s, c, 0, color, light);
			vertex(e, b, c * inner, s * inner, z + length, -s, c, 0, color, light);
		}
	}

	private static void vertex(MatrixStack.Entry e, VertexConsumer b, float x, float y, float z,
			float nx, float ny, float nz, int color, int light) {
		b.vertex(e, x, y, z)
				.color(color)
				.texture(0.5f, 0.5f)
				.overlay(OverlayTexture.DEFAULT_UV)
				.light(light)
				.normal(e, nx, ny, nz);
	}

	private static int color(String hex) {
		try {
			return 0xFF000000 | Integer.parseInt(hex.replace("#", ""), 16);
		} catch (RuntimeException ex) {
			return 0xFFFF00FF; // magenta marks a bad colour in the config
		}
	}
}
