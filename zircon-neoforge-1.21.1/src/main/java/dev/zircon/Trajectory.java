package dev.zircon;

import net.minecraft.world.phys.Vec3;

/**
 * The whole flight as a curve fixed at launch, so server and client agree without position packets:
 * a straight vertical boost, then a cubic Bezier that pitches over, cruises high and dives on the target.
 * Points are the middle of the missile.
 */
public final class Trajectory {
    /** Middle of the stack above the launcher block's floor. */
    public static final double START_HEIGHT = 5.05;
    public static final int BOOST_TICKS = 30;
    private static final double BOOST_ACCEL = 0.06;
    private static final int SAMPLES = 400;

    private final Vec3 start, boostEnd, c1, c2, target;
    private final double[] lengths = new double[SAMPLES + 1];
    private final double boostLength;
    private final double cruiseSpeed;

    public Trajectory(Vec3 launcherFloor, Vec3 target, double cruiseSpeed) {
        this.start = launcherFloor.add(0, START_HEIGHT, 0);
        this.target = target;
        this.cruiseSpeed = cruiseSpeed;
        this.boostLength = BOOST_ACCEL * BOOST_TICKS * (BOOST_TICKS + 1) / 2;
        this.boostEnd = start.add(0, boostLength, 0);
        Vec3 flat = new Vec3(target.x - start.x, 0, target.z - start.z);
        double range = flat.length();
        Vec3 ahead = range < 1e-3 ? new Vec3(1, 0, 0) : flat.scale(1 / range);
        double ceiling = Math.max(boostEnd.y, target.y) + Math.min(170, Math.max(30, range * 0.3));
        this.c1 = new Vec3(start.x, ceiling, start.z);
        this.c2 = new Vec3(target.x, ceiling, target.z).subtract(ahead.scale(range * 0.3));
        Vec3 last = boostEnd;
        for (int i = 1; i <= SAMPLES; i++) {
            Vec3 p = bezier((double) i / SAMPLES);
            lengths[i] = lengths[i - 1] + p.distanceTo(last);
            last = p;
        }
    }

    private Vec3 bezier(double t) {
        double u = 1 - t;
        return boostEnd.scale(u * u * u).add(c1.scale(3 * u * u * t)).add(c2.scale(3 * u * t * t)).add(target.scale(t * t * t));
    }

    public double length() {
        return boostLength + lengths[SAMPLES];
    }

    public double boostLength() {
        return boostLength;
    }

    /** Distance flown after this many ticks. */
    public double distanceAt(int tick) {
        if (tick <= BOOST_TICKS) {
            return BOOST_ACCEL * tick * (tick + 1) / 2;
        }
        double speed = BOOST_ACCEL * BOOST_TICKS;
        double distance = boostLength;
        for (int t = BOOST_TICKS; t < tick && distance < length(); t++) {
            speed = Math.min(cruiseSpeed, speed + 0.12);
            distance += speed;
        }
        return Math.min(distance, length());
    }

    public Vec3 position(double distance) {
        if (distance <= boostLength) {
            return start.add(0, Math.max(0, distance), 0);
        }
        double s = Math.min(distance - boostLength, lengths[SAMPLES]);
        int low = 0, high = SAMPLES;
        while (high - low > 1) {
            int mid = (low + high) >>> 1;
            if (lengths[mid] <= s) {
                low = mid;
            } else {
                high = mid;
            }
        }
        double span = lengths[high] - lengths[low];
        double f = span < 1e-9 ? 0 : (s - lengths[low]) / span;
        return bezier((low + f) / SAMPLES);
    }

    public Vec3 direction(double distance) {
        double a = Math.max(0, Math.min(distance, length()) - 1);
        Vec3 d = position(Math.min(a + 2, length())).subtract(position(a));
        return d.lengthSqr() < 1e-9 ? new Vec3(0, 1, 0) : d.normalize();
    }

    /** Horizontal bearing to the target, radians from +z towards +x. Keeps the roll steady while vertical. */
    public double bearing() {
        return Math.atan2(target.x - start.x, target.z - start.z);
    }
}
