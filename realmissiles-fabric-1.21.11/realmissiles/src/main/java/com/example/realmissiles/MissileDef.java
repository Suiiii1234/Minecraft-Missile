package com.example.realmissiles;

/** One missile as written in config/realmissiles.json. */
public class MissileDef {
	public String id = "custom";
	public String name = "Custom Missile";
	/** Inventory icon to use: one of the built-in ids. Blank = same as id. */
	public String icon = "";
	/** "direct", "cruise" or "ballistic". */
	public String flight = "direct";
	/** Radius in blocks (1 block = 1 m) inside which blocks are destroyed. */
	public double blastRadius = 8;
	public double maxDamage = 40;
	/** Blocks per second. */
	public double speed = 40;
	public double cooldownSeconds = 2;
	public Model model = new Model();

	/** Sizes are in metres. */
	public static class Model {
		/** 3D model name (assets/realmissiles/meshes). Blank = same as icon, "none" = simple shape. */
		public String mesh = "";
		public double length = 3;
		public double diameter = 0.3;
		public double noseLength = 0.5;
		public String bodyColor = "#BBBBBB";
		public String noseColor = "#333333";
		public String finColor = "#777777";
		public String bandColor = "#C9A227";
		public double tailFinSpan = 0.8;
		public double tailFinLength = 0.4;
		public double wingSpan = 0;
		public double wingLength = 0;
		/** Visual size multiplier, to make small missiles easier to see. */
		public double renderScale = 1;
	}
}
