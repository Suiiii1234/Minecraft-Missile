package com.example.realmissiles.client;

import com.example.realmissiles.RealMissiles;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Flat textured squares that always face the camera. */
final class Billboards {
	static final Identifier GLOW = RealMissiles.id("textures/entity/glow.png");
	static final int FULL_BRIGHT = 0xF000F0;

	static void draw(MatrixStack.Entry entry, VertexConsumer buffer, Quaternionf facing,
			float x, float y, float z, float half, int argb, int light) {
		frame(entry, buffer, facing, x, y, z, half, argb, light, 0, 0, 1, 1);
	}

	/** Like draw, but shows one cell of a texture that holds a grid of animation frames. */
	static void frame(MatrixStack.Entry entry, VertexConsumer buffer, Quaternionf facing, float x, float y, float z,
			float half, int argb, int light, int column, int row, int columns, int rows) {
		Vector3f right = new Vector3f(half, 0, 0).rotate(facing);
		Vector3f up = new Vector3f(0, half, 0).rotate(facing);
		float u0 = (float) column / columns, u1 = (float) (column + 1) / columns;
		float v0 = (float) row / rows, v1 = (float) (row + 1) / rows;
		vertex(entry, buffer, x - right.x - up.x, y - right.y - up.y, z - right.z - up.z, u0, v1, argb, light);
		vertex(entry, buffer, x + right.x - up.x, y + right.y - up.y, z + right.z - up.z, u1, v1, argb, light);
		vertex(entry, buffer, x + right.x + up.x, y + right.y + up.y, z + right.z + up.z, u1, v0, argb, light);
		vertex(entry, buffer, x - right.x + up.x, y - right.y + up.y, z - right.z + up.z, u0, v0, argb, light);
	}

	static void vertex(MatrixStack.Entry entry, VertexConsumer buffer, float x, float y, float z,
			float u, float v, int argb, int light) {
		buffer.vertex(entry, x, y, z)
				.color(argb)
				.texture(u, v)
				.overlay(OverlayTexture.DEFAULT_UV)
				.light(light)
				.normal(entry, 0, 1, 0);
	}
}
