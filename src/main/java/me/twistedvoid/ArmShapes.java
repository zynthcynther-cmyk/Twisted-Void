package me.twistedvoid;

import java.util.Random;

/**
 * Pure-Java terrain maths. The world is split into square cells and each cell grows
 * its own island from (seed, cellX, cellZ), so the terrain never runs out.
 */
public final class ArmShapes {
    public static final int CELL = 112;
    /** No block may be further than this (horizontally) from its island's centre. */
    private static final int REACH = 120;
    public static final int SPAWN_Y = 96;

    public enum Kind { FLESH, BONE_DARK, ROT, CLAW }

    @FunctionalInterface
    public interface Sink { void set(int x, int y, int z, Kind kind); }

    private final long seed;
    private final double density;

    public ArmShapes(long seed, double density) {
        this.seed = seed;
        this.density = density;
    }

    /** Writes every island block that falls inside this chunk. Safe to call from any thread. */
    public void generate(int chunkX, int chunkZ, int minY, int maxY, Sink sink) {
        Clip clip = new Clip(chunkX << 4, chunkZ << 4, minY, maxY, sink);
        int fromX = Math.floorDiv(clip.x0 - REACH, CELL), toX = Math.floorDiv(clip.x0 + 15 + REACH, CELL);
        int fromZ = Math.floorDiv(clip.z0 - REACH, CELL), toZ = Math.floorDiv(clip.z0 + 15 + REACH, CELL);
        for (int cx = fromX; cx <= toX; cx++) {
            for (int cz = fromZ; cz <= toZ; cz++) {
                island(cx, cz, clip);
            }
        }
    }

    private void island(int cellX, int cellZ, Clip clip) {
        Random r = new Random(mix(seed, cellX, cellZ));
        boolean spawn = cellX == 0 && cellZ == 0;
        if (!spawn && r.nextDouble() > density) return;

        double x = spawn ? 0 : cellX * CELL + 24 + r.nextInt(CELL - 48);
        double z = spawn ? 0 : cellZ * CELL + 24 + r.nextInt(CELL - 48);
        double y = spawn ? SPAWN_Y - 4 : 62 + r.nextInt(90);
        Island is = new Island(x, z, clip);

        // Lumpy central mass with a flattened top.
        double radius = spawn ? 13 : 8 + r.nextDouble() * 9;
        blob(is, x, y, z, radius, 4.5, Kind.FLESH);
        for (int i = 0; i < 5; i++) {
            blob(is, x + (r.nextDouble() - .5) * radius, y - 3 - i * 2.2,
                     z + (r.nextDouble() - .5) * radius, radius * (.65 - i * .09), 4, Kind.BONE_DARK);
        }

        // Long arms reaching out of the mass.
        int arms = 4 + r.nextInt(4);
        for (int i = 0; i < arms; i++) {
            double yaw = Math.PI * 2 * i / arms + (r.nextDouble() - .5) * .9;
            double pitch = spawn ? -.1 - r.nextDouble() * .6 : -.7 + r.nextDouble() * 1.4;
            arm(is, r, x + Math.cos(yaw) * radius * .6, y - 2, z + Math.sin(yaw) * radius * .6,
                    yaw, pitch, 38 + r.nextInt(45), 3.2 + r.nextDouble() * 2.3);
        }

        // Thin dangling roots underneath.
        int roots = 3 + r.nextInt(4);
        for (int i = 0; i < roots; i++) {
            tendril(is, r, x + (r.nextDouble() - .5) * radius, y - 7, z + (r.nextDouble() - .5) * radius,
                    r.nextDouble() * Math.PI * 2, -1.35, 14 + r.nextInt(26), 2.1, Kind.BONE_DARK);
        }
    }

    /** A thick limb that twists as it goes, with a wrist and curled fingers at the end. */
    private void arm(Island is, Random r, double x, double y, double z,
                     double yaw, double pitch, int length, double thick) {
        double phase = r.nextDouble() * Math.PI * 2;
        double twist = (r.nextBoolean() ? 1 : -1) * (.12 + r.nextDouble() * .12);
        double yawDrift = (r.nextDouble() - .5) * .07;
        double pitchDrift = (r.nextDouble() - .5) * .05;
        int elbow = length / 3 + r.nextInt(length / 3);

        for (int s = 0; s < length; s++) {
            double t = (double) s / length;
            if (s == elbow) {              // sharp, broken-looking bend
                yaw += (r.nextDouble() - .5) * 1.6;
                pitch += (r.nextBoolean() ? 1 : -1) * (.5 + r.nextDouble() * .6);
            }
            yaw += yawDrift + Math.sin(s * .17 + phase) * .06;
            pitch = clamp(pitch + pitchDrift + Math.cos(s * .13 + phase) * .05, -1.3, 1.3);
            x += Math.cos(yaw) * Math.cos(pitch);
            y += Math.sin(pitch);
            z += Math.sin(yaw) * Math.cos(pitch);

            double taper = thick * (1 - t * .55);
            if (Math.abs(s - elbow) < 3) taper *= 1.3;   // knobbly joint

            // Three strands wound around each other give the wrung, sinewy look.
            double a = s * twist + phase;
            for (int k = 0; k < 3; k++) {
                double b = a + k * Math.PI * 2 / 3;
                double off = taper * .55;
                sphere(is, x + Math.cos(b) * off * -Math.sin(yaw),
                           y + Math.sin(b) * off,
                           z + Math.cos(b) * off * Math.cos(yaw),
                        taper * .68, k == 0 ? Kind.BONE_DARK : k == 1 ? Kind.FLESH : Kind.ROT);
            }
        }

        // Hand: a palm, then splayed fingers that curl inwards.
        sphere(is, x, y, z, thick * .8, Kind.FLESH);
        int fingers = 3 + r.nextInt(3);
        double curl = (r.nextBoolean() ? 1 : -1) * (.07 + r.nextDouble() * .05);
        for (int f = 0; f < fingers; f++) {
            double spread = (f - (fingers - 1) / 2.0) * .55;
            double fy = yaw + spread, fp = pitch - curl * 5 + (r.nextDouble() - .5) * .3;
            double px = x, py = y, pz = z;
            int len = 10 + r.nextInt(11);
            for (int s = 0; s < len; s++) {
                fp += curl;
                fy -= spread * .035;
                px += Math.cos(fy) * Math.cos(fp);
                py += Math.sin(fp);
                pz += Math.sin(fy) * Math.cos(fp);
                double rad = 1.9 * (1 - (double) s / len) + .55;
                sphere(is, px, py, pz, rad, s > len - 4 ? Kind.CLAW : Kind.BONE_DARK);
            }
        }
    }

    private void tendril(Island is, Random r, double x, double y, double z,
                         double yaw, double pitch, int length, double thick, Kind kind) {
        double phase = r.nextDouble() * 6;
        for (int s = 0; s < length; s++) {
            yaw += .22;
            double p = pitch + Math.sin(s * .3 + phase) * .45;
            x += Math.cos(yaw) * Math.cos(p);
            y += Math.sin(p);
            z += Math.sin(yaw) * Math.cos(p);
            sphere(is, x, y, z, thick * (1 - (double) s / length) + .5, kind);
        }
    }

    private void sphere(Island is, double x, double y, double z, double rad, Kind kind) {
        blob(is, x, y, z, rad, rad, kind);
    }

    /** Ellipsoid, clipped to the chunk and to the island's maximum reach. */
    private void blob(Island is, double x, double y, double z, double rh, double rv, Kind kind) {
        if (Math.abs(x - is.x) + rh > REACH || Math.abs(z - is.z) + rh > REACH) return;
        Clip c = is.clip;
        int ax = Math.max(c.x0, (int) Math.floor(x - rh)), bx = Math.min(c.x0 + 15, (int) Math.ceil(x + rh));
        int az = Math.max(c.z0, (int) Math.floor(z - rh)), bz = Math.min(c.z0 + 15, (int) Math.ceil(z + rh));
        if (ax > bx || az > bz) return;
        int ay = Math.max(c.minY, (int) Math.floor(y - rv)), by = Math.min(c.maxY - 1, (int) Math.ceil(y + rv));
        for (int bxp = ax; bxp <= bx; bxp++) {
            double dx = (bxp - x) / rh;
            for (int bzp = az; bzp <= bz; bzp++) {
                double dz = (bzp - z) / rh;
                for (int byp = ay; byp <= by; byp++) {
                    double dy = (byp - y) / rv;
                    if (dx * dx + dy * dy + dz * dz <= 1.0) c.sink.set(bxp, byp, bzp, kind);
                }
            }
        }
    }

    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }

    private static long mix(long seed, int x, int z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    private record Clip(int x0, int z0, int minY, int maxY, Sink sink) {}
    private record Island(double x, double z, Clip clip) {}
}
