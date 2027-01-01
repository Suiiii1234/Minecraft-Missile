package com.example.realmissiles;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class MissileConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static MissileConfig current = new MissileConfig();

	public double maxRange = 160;
	public boolean destroyBlocks = true;
	/** Blocks with higher blast resistance than this survive (obsidian is 1200). */
	public double maxBlastResistance = 600;
	/** Crater positions processed per tick. Lower this if big blasts lag. */
	public int blocksPerTick = 8000;
	/** Each player's own file controls their screen shake. */
	public boolean screenShake = true;
	/** Burnt ground and small fires around craters. */
	public boolean scorchGround = true;
	/** Missiles dive onto the target from the sky. false = fire from your hand. */
	public boolean strikeFromSky = true;
	/** Missiles called in by sneak + right-click, and how far they scatter (times blast radius). */
	public int barrageCount = 5;
	public double barrageSpread = 1.5;
	/** White screen flash on nearby explosions. */
	public boolean screenFlash = true;
	public List<MissileDef> missiles = new ArrayList<>();

	public static MissileConfig get() {
		return current;
	}

	public MissileDef find(String id) {
		for (MissileDef def : missiles) {
			if (def.id.equals(id)) return def;
		}
		return null;
	}

	/** Loads the file, creating it from the bundled defaults first. On error the old config is kept. */
	public static boolean load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("realmissiles.json");
		try {
			if (!Files.exists(file)) {
				try (var in = MissileConfig.class.getResourceAsStream("/realmissiles.default.json")) {
					Files.copy(in, file);
				}
			}
			MissileConfig loaded = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), MissileConfig.class);
			loaded.validate();
			current = loaded;
			return true;
		} catch (IOException | RuntimeException e) {
			RealMissiles.LOGGER.error("Could not load {}", file, e);
			return false;
		}
	}

	private void validate() {
		maxRange = clamp(maxRange, 16, 512);
		barrageCount = (int) clamp(barrageCount, 1, 12);
		barrageSpread = clamp(barrageSpread, 0, 6);
		blocksPerTick = (int) clamp(blocksPerTick, 1000, 200000);
		missiles.removeIf(d -> d == null || d.id == null || d.id.isBlank());
		for (MissileDef d : missiles) {
			if (d.name == null) d.name = d.id;
			if (d.icon == null || d.icon.isBlank()) d.icon = d.id;
			if (d.flight == null) d.flight = "direct";
			if (d.model == null) d.model = new MissileDef.Model();
			if (d.model.mesh == null || d.model.mesh.isBlank()) d.model.mesh = d.icon;
			d.blastRadius = clamp(d.blastRadius, 1, 64);
			d.speed = clamp(d.speed, 5, 200);
			d.model.length = clamp(d.model.length, 0.5, 30);
			d.model.diameter = clamp(d.model.diameter, 0.05, 5);
			d.model.noseLength = clamp(d.model.noseLength, 0.05, d.model.length * 0.6);
			d.model.renderScale = clamp(d.model.renderScale, 0.1, 10);
		}
	}

	private static double clamp(double v, double min, double max) {
		return Math.max(min, Math.min(max, v));
	}
}
