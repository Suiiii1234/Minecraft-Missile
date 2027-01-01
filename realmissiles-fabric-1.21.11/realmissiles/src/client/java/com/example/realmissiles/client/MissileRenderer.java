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

		// Motor flame behind the tail.
		double yaw = Math.toRadians(state.yaw);
		double pitch = Math.toRadians(state.pitch);
		double back = m.length / 2 * m.renderScale + 0.2;
		float fx = (float) (-Math.sin(yaw) * Math.cos(pitch) * back);
		float fy = (float) (Math.sin(pitch) * back) + 0.4f;
		float fz = (float) (-Math.cos(yaw) * Math.cos(pitch) * back);
		float flicker = 0.85f + 0.15f * (float) Math.sin(state.age * 2.7f);
		float size = (float) Math.max(0.35, m.diameter * m.renderScale * 1.3) * flicker;
		Quaternionf facing = new Quaternionf(camera.orientation);
		queue.submitCustom(matrices, RenderLayers.entityTranslucentEmissive(Billboards.GLOW), (entry, buffer) -> {
			Billboards.draw(entry, buffer, facing, fx, fy, fz, size * 2.2f, 0xB0FF8A30, Billboards.FULL_BRIGHT);
			Billboards.draw(entry, buffer, facing, fx, fy, fz, size, 0xFFFFF4C8, Billboards.FULL_BRIGHT);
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
