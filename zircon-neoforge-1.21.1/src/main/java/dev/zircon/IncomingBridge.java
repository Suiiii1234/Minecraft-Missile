package dev.zircon;

import com.mojang.logging.LogUtils;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/**
 * Sets off the Incoming mod's cruise missile explosion (crater, fire, visuals and sound) when it is installed.
 * Reached by name, so Zircon builds and runs without it.
 */
final class IncomingBridge {
    private static final Logger LOGGER = LogUtils.getLogger();

    static boolean detonate(ServerLevel level, Entity projectile, Vec3 at) {
        if (!ModList.get().isLoaded("incoming")) {
            return false;
        }
        try {
            Class<?> weapons = Class.forName("ua.zentix.incoming.strike.WeaponType");
            Class.forName("ua.zentix.incoming.warhead.Warheads")
                    .getMethod("detonate", ServerLevel.class, weapons, Vec3.class, Entity.class, UUID.class)
                    .invoke(null, level, weapons.getField("MISSILE").get(null), at, projectile, null);
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            LOGGER.error("Could not use Incoming's explosion, falling back to the built-in one", e);
            return false;
        }
    }

    private IncomingBridge() {
    }
}
