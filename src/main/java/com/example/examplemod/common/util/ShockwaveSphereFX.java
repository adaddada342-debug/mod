package com.example.examplemod.common.util;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ShockwaveSphereFX {

    private ShockwaveSphereFX() {}

    // Big, visible red dust. Slightly pinkish red to pop against dark areas.
    private static DustParticleOptions red(float size) {
        return new DustParticleOptions(new Vector3f(1.0f, 0.05f, 0.05f), Mth.clamp(size, 0.25f, 3.5f));
    }

    // One active sphere per key (player UUID is perfect)
    private static final Map<UUID, Sphere> ACTIVE = new HashMap<>();

    /** Call once at the second-explosion moment */
    public static void start(ServerLevel level, UUID key, Vec3 center) {
        ACTIVE.put(key, new Sphere(center));

        // Tiny “birth pop” at the center so it feels like it starts from a point.
        level.sendParticles(red(3.5f), center.x, center.y, center.z, 24, 0.18, 0.18, 0.18, 0.0);
    }

    /** Call every tick while the effect is active */
    public static void tick(ServerLevel level, UUID key) {
        Sphere s = ACTIVE.get(key);
        if (s == null) return;

        if (s.tickAndRender(level)) {
            ACTIVE.remove(key);
        }
    }

    // ------------------------------------------------------------

    private static final class Sphere {
        private static final int LIFE_TICKS = 44;   // feel free to tune
        private static final float START_R = 1.5f;
        private static final float END_R = 280f;    // “hundreds of blocks” ✅

        private final Vec3 c;
        private int age = 0;

        Sphere(Vec3 c) {
            this.c = c;
        }

        boolean tickAndRender(ServerLevel level) {
            age++;
            float t = age / (float) LIFE_TICKS;
            if (t >= 1f) return true;

            // Ease-out expansion: fast start, slows near max
            float eased = 1f - (float) Math.pow(1f - t, 3f);
            float r = Mth.lerp(eased, START_R, END_R);

            // Fade-out strategy for dust:
            // - size shrinks over time
            // - density reduces over time
            float particleSize = Mth.lerp(t, 3.2f, 0.35f);
            int basePoints = (int) Mth.lerp(t, 220f, 55f);

            // Thickness: still ONE sphere, just a thicker shell.
            // This makes it read like a “sphere wall” from far away.
            float thickness = Mth.lerp(t, 5.5f, 1.2f); // thick early, thinner later
            int shells = 3; // keep small = performance-friendly
            for (int s = 0; s < shells; s++) {
                float rr = r - (s * (thickness / shells));
                renderSphereShell(level, rr, basePoints, particleSize);
            }

            return false;
        }

        private void renderSphereShell(ServerLevel level, float radius, int points, float size) {
            // A few latitude rings makes it read as a sphere at huge scale.
            int rings = 8; // increase to 10 if you want denser (costs more)
            for (int j = 0; j < rings; j++) {
                float v = (j / (float) (rings - 1)) * 2f - 1f;  // -1..1
                float yOff = v * radius;
                float ringR = Mth.sqrt(Math.max(0f, 1f - v * v)) * radius;

                int ringPoints = Math.max(18, (int) (points * (0.35f + 0.65f * (1f - Math.abs(v)))));
                for (int i = 0; i < ringPoints; i++) {
                    double a = (Math.PI * 2.0) * (i / (double) ringPoints);
                    double px = c.x + Math.cos(a) * ringR;
                    double py = c.y + yOff;
                    double pz = c.z + Math.sin(a) * ringR;

                    level.sendParticles(red(size), px, py, pz, 1, 0, 0, 0, 0.0);
                }
            }
        }
    }
}
