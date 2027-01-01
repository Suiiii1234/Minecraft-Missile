package com.example.realmissiles.client;

import com.example.realmissiles.RealMissiles;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A Wavefront OBJ model exported from Blender. The nose points along +Z. */
final class Mesh {
	final Identifier texture;
	final float length;
	final float diameter;
	/** Eight numbers per corner (position, uv, normal), four corners per face. */
	private final float[] data;

	private Mesh(Identifier texture, float length, float diameter, float[] data) {
		this.texture = texture;
		this.length = length;
		this.diameter = diameter;
		this.data = data;
	}

	static Optional<Mesh> load(String name) {
		if (!name.matches("[a-z0-9_.-]+") || name.equals("none")) return Optional.empty();
		Optional<Resource> resource = MinecraftClient.getInstance().getResourceManager()
				.getResource(RealMissiles.id("meshes/" + name + ".obj"));
		if (resource.isEmpty()) return Optional.empty();

		List<float[]> positions = new ArrayList<>();
		List<float[]> uvs = new ArrayList<>();
		List<float[]> normals = new ArrayList<>();
		List<float[]> corners = new ArrayList<>();
		float length = 1, diameter = 1;
		try (BufferedReader reader = resource.get().getReader()) {
			String line;
			while ((line = reader.readLine()) != null) {
				String[] p = line.trim().split("\\s+");
				switch (p[0]) {
					case "#" -> {
						if (p.length == 4 && p[1].equals("size")) {
							length = Float.parseFloat(p[2]);
							diameter = Float.parseFloat(p[3]);
						}
					}
					case "v" -> positions.add(numbers(p, 3));
					case "vt" -> uvs.add(numbers(p, 2));
					case "vn" -> normals.add(numbers(p, 3));
					case "f" -> {
						// Split any polygon into triangles, each drawn as a quad with a repeated corner.
						for (int i = 2; i + 1 < p.length; i++) {
							for (String ref : new String[] {p[1], p[i], p[i + 1], p[i + 1]}) {
								String[] r = ref.split("/");
								float[] v = positions.get(Integer.parseInt(r[0]) - 1);
								float[] t = uvs.get(Integer.parseInt(r[1]) - 1);
								float[] n = normals.get(Integer.parseInt(r[2]) - 1);
								corners.add(new float[] {v[0], v[1], v[2], t[0], 1 - t[1], n[0], n[1], n[2]});
							}
						}
					}
					default -> {
					}
				}
			}
		} catch (Exception e) {
			RealMissiles.LOGGER.error("Could not read missile model {}", name, e);
			return Optional.empty();
		}

		float[] data = new float[corners.size() * 8];
		for (int i = 0; i < corners.size(); i++) System.arraycopy(corners.get(i), 0, data, i * 8, 8);
		return Optional.of(new Mesh(RealMissiles.id("textures/entity/missile/" + name + ".png"),
				length, diameter, data));
	}

	private static float[] numbers(String[] parts, int count) {
		float[] out = new float[count];
		for (int i = 0; i < count; i++) out[i] = Float.parseFloat(parts[i + 1]);
		return out;
	}

	void draw(MatrixStack.Entry entry, VertexConsumer buffer, int light) {
		for (int i = 0; i < data.length; i += 8) {
			buffer.vertex(entry, data[i], data[i + 1], data[i + 2])
					.color(0xFFFFFFFF)
					.texture(data[i + 3], data[i + 4])
					.overlay(OverlayTexture.DEFAULT_UV)
					.light(light)
					.normal(entry, data[i + 5], data[i + 6], data[i + 7]);
		}
	}
}
