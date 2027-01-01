package dev.zircon;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class Warhead {
    private Warhead() {
    }

    public static void detonate(ServerLevel level, Entity source, Vec3 at) {
        // Incoming adds its show (and whatever damage it does) on top. The crater and damage below never depend on it.
        boolean incoming = ZirconConfig.INCOMING_EXPLOSION.get() && ZirconConfig.DESTROY_BLOCKS.get()
                && IncomingBridge.detonate(level, source, at);
        int power = ZirconConfig.BLAST_RADIUS.get();
        Level.ExplosionInteraction mode = ZirconConfig.DESTROY_BLOCKS.get()
                ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE;
        level.explode(source, at.x, at.y + 0.5, at.z, power, true, mode);
        // a ring of smaller blasts widens the crater
        for (int i = 0; i < 6; i++) {
            double angle = Math.PI * 2 * i / 6;
            level.explode(source, at.x + Math.cos(angle) * power * 0.6, at.y + 0.5, at.z + Math.sin(angle) * power * 0.6,
                    power * 0.5f, false, mode);
        }
        if (incoming) {
            return;
        }
        burst(level, ParticleTypes.FLASH, at, 6, 3, 0);
        burst(level, ParticleTypes.EXPLOSION_EMITTER, at, 12, power * 0.4, 0);
        burst(level, ParticleTypes.FLAME, at, 400, 2, 0.9);
        burst(level, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, at, 160, power * 0.25, 0.04);
        for (int h = 2; h < 30; h += 3) {
            burst(level, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, at.add(0, h, 0), 30, h > 20 ? 5 : 2, 0.02);
        }
        level.playSound(null, at.x, at.y, at.z, Zircon.EXPLOSION_SOUND.get(), SoundSource.BLOCKS, 24f, 1f);
    }

    /** Sends to every player within 512 blocks, not just the usual 32. */
    private static void burst(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread, double speed) {
        for (ServerPlayer player : level.players()) {
            level.sendParticles(player, type, true, at.x, at.y + 1, at.z, count, spread, spread * 0.5, spread, speed);
        }
    }
}
