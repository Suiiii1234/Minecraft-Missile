package dev.zircon;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server config: serverconfig/zircon-server.toml in the world folder. */
public final class ZirconConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue CRUISE_SPEED;
    public static final ModConfigSpec.IntValue BLAST_RADIUS;
    public static final ModConfigSpec.IntValue MIN_RANGE;
    public static final ModConfigSpec.IntValue MAX_RANGE;
    public static final ModConfigSpec.BooleanValue DESTROY_BLOCKS;
    public static final ModConfigSpec.BooleanValue AUTO_DEPLOY;
    public static final ModConfigSpec.IntValue RELOAD_SECONDS;
    public static final ModConfigSpec.BooleanValue INCOMING_EXPLOSION;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        CRUISE_SPEED = b.comment("Cruise speed, blocks per tick").defineInRange("cruiseSpeed", 5.0, 1.0, 8.0);
        BLAST_RADIUS = b.comment("Power of the main explosion (TNT is 4)").defineInRange("blastRadius", 14, 4, 30);
        MIN_RANGE = b.comment("Closest target, blocks from the launcher").defineInRange("minRange", 48, 16, 256);
        MAX_RANGE = b.comment("Farthest target, blocks").defineInRange("maxRange", 2000, 128, 20000);
        DESTROY_BLOCKS = b.comment("Whether the warhead breaks blocks").define("destroyBlocks", true);
        AUTO_DEPLOY = b.comment("The designator places a launcher beside the player when none is linked")
                .define("autoDeploy", true);
        RELOAD_SECONDS = b.comment("Seconds until a fired launcher reloads itself, 0 = only by hand")
                .defineInRange("reloadSeconds", 5, 0, 600);
        INCOMING_EXPLOSION = b.comment("With the Incoming mod installed, also set off its cruise missile explosion")
                .define("incomingExplosion", true);
        SPEC = b.build();
    }

    private ZirconConfig() {
    }
}
