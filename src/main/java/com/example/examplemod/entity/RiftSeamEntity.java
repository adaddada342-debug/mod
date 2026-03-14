package com.example.examplemod.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class RiftSeamEntity extends Entity {

    private Vec3 a = Vec3.ZERO;
    private Vec3 b = Vec3.ZERO;

    private int lifeTicks = 0;
    private int maxLife = 14;

    private double width = 0.35;

    // ✅ reference height used for "local ground" raycasts (feet-ish, not eyes)
    private double refY = 0.0;

    // ===== RED-ONLY PARTICLES =====
    private static final DustParticleOptions RED_CORE =
            new DustParticleOptions(new Vector3f(0.85f, 0.05f, 0.05f), 1.7f);

    private static final DustParticleOptions RED_SOFT =
            new DustParticleOptions(new Vector3f(0.60f, 0.05f, 0.05f), 1.2f);

    private static final DustParticleOptions RED_FLASH =
            new DustParticleOptions(new Vector3f(1.00f, 0.15f, 0.15f), 2.5f);

    public RiftSeamEntity(EntityType<? extends RiftSeamEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /** Call right after spawning */
    public void init(Vec3 start, Vec3 end, int lifetimeTicks, double seamWidth) {
        this.a = start;
        this.b = end;
        this.maxLife = Math.max(1, lifetimeTicks);
        this.width = Math.max(0.05, seamWidth);

        // ✅ if start is still somewhat high, force refY downward so it won't spawn in your face
        this.refY = start.y - 1.2;

        Vec3 mid = start.add(end).scale(0.5);
        this.setPos(mid.x, mid.y, mid.z);
    }

    @Override
    protected void defineSynchedData() { }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.lifeTicks = tag.getInt("LifeTicks");
        this.maxLife = tag.getInt("MaxLife");
        this.width = tag.getDouble("Width");
        this.refY = tag.getDouble("RefY");

        this.a = new Vec3(tag.getDouble("Ax"), tag.getDouble("Ay"), tag.getDouble("Az"));
        this.b = new Vec3(tag.getDouble("Bx"), tag.getDouble("By"), tag.getDouble("Bz"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("LifeTicks", this.lifeTicks);
        tag.putInt("MaxLife", this.maxLife);
        tag.putDouble("Width", this.width);
        tag.putDouble("RefY", this.refY);

        tag.putDouble("Ax", this.a.x);
        tag.putDouble("Ay", this.a.y);
        tag.putDouble("Az", this.a.z);

        tag.putDouble("Bx", this.b.x);
        tag.putDouble("By", this.b.y);
        tag.putDouble("Bz", this.b.z);
    }

    @Override
    public void tick() {
        super.tick();

        if (level().isClientSide) return;
        if (!(level() instanceof ServerLevel sl)) return;

        lifeTicks++;
        if (lifeTicks > maxLife) {
            discard();
            return;
        }

        float prog = lifeTicks / (float) maxLife;
        Vec3 head = a.add(b.subtract(a).scale(prog));

        spawnGroundRiftGrowing(sl, a, head, width, prog, lifeTicks == 1, refY);
    }

    private static void spawnGroundRiftGrowing(ServerLevel sl, Vec3 start, Vec3 head, double baseWidth,
                                               float prog, boolean firstTick, double refY) {

        Vec3 d = head.subtract(start);
        double len = d.length();
        if (len < 0.05) return;

        Vec3 dir = d.scale(1.0 / len);

        // denser early, calmer later
        int points = 16 + (int) (12 * (1.0f - prog));
        double seamWidth = baseWidth;

        // opening pop at start point on ground (RED ONLY)
        if (firstTick) {
            Vec3 gp0 = groundPoint(sl, start.x, start.z, refY);
            sl.sendParticles(RED_FLASH, gp0.x, gp0.y, gp0.z,
                    14, 0.35, 0.03, 0.35, 0.01);
            sl.sendParticles(RED_CORE, gp0.x, gp0.y, gp0.z,
                    10, 0.25, 0.02, 0.25, 0.00);
        }

        // seam line (RED ONLY)
        for (int i = 0; i < points; i++) {
            double t = (i + sl.random.nextDouble()) / points;
            Vec3 p3 = start.add(dir.scale(len * t));
            Vec3 gp = groundPoint(sl, p3.x, p3.z, refY);

            // Core crack
            sl.sendParticles(RED_CORE, gp.x, gp.y, gp.z,
                    1, seamWidth * 0.55, 0.02, seamWidth * 0.55, 0.0);

            // Soft aura fringe (low chance)
            if (sl.random.nextFloat() < 0.45f) {
                sl.sendParticles(RED_SOFT, gp.x, gp.y, gp.z,
                        1, seamWidth * 0.80, 0.03, seamWidth * 0.80, 0.0);
            }
        }

        // energy head "sphere" (ground-clamped) — RED ONLY
        Vec3 headGround = groundPoint(sl, head.x, head.z, refY);

        double r = 0.25 + 1.10 * prog;
        int spherePts = 10 + (int) (10 * prog);

        spawnGroundSphere(sl, headGround, r, spherePts, refY);

        // forward flare (RED ONLY)
        if (sl.random.nextFloat() < 0.80f) {
            Vec3 forward = headGround.add(dir.scale(0.8));
            Vec3 fg = groundPoint(sl, forward.x, forward.z, refY);

            sl.sendParticles(RED_FLASH, fg.x, fg.y, fg.z,
                    8, 0.30, 0.03, 0.30, 0.01);

            sl.sendParticles(RED_CORE, fg.x, fg.y, fg.z,
                    5, 0.22, 0.02, 0.22, 0.00);
        }
    }

    private static void spawnGroundSphere(ServerLevel sl, Vec3 center, double radius, int points, double refY) {
        for (int i = 0; i < points; i++) {
            double x = (sl.random.nextDouble() * 2.0 - 1.0);
            double y = (sl.random.nextDouble() * 2.0 - 1.0);
            double z = (sl.random.nextDouble() * 2.0 - 1.0);

            double mag = Math.sqrt(x * x + y * y + z * z);
            if (mag < 1e-6) continue;

            x /= mag; y /= mag; z /= mag;

            double rr = radius * (0.70 + sl.random.nextDouble() * 0.30);

            double px = center.x + x * rr;
            double pz = center.z + z * rr;

            Vec3 gp = groundPoint(sl, px, pz, refY);

            // Use a mix of core + soft for depth (still red-only)
            DustParticleOptions dust = (sl.random.nextFloat() < 0.55f) ? RED_CORE : RED_SOFT;

            sl.sendParticles(dust, gp.x, gp.y, gp.z,
                    1, 0.14, 0.02, 0.14, 0.0);

            // Rare flash speck (still red-only)
            if (sl.random.nextFloat() < 0.18f) {
                sl.sendParticles(RED_FLASH, gp.x, gp.y, gp.z,
                        1, 0.10, 0.02, 0.10, 0.0);
            }
        }
    }

    /**
     * Local ground projection (works indoors/caves):
     * Raycast down from refY to find nearest floor.
     * Ray depth is 32 blocks so it rarely misses.
     */
    private static Vec3 groundPoint(ServerLevel sl, double x, double z, double referenceY) {
        Vec3 from = new Vec3(x, referenceY + 2.0, z);
        Vec3 to   = new Vec3(x, referenceY - 32.0, z);

        HitResult hit = sl.clip(new ClipContext(
                from, to,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                null
        ));

        if (hit.getType() != HitResult.Type.MISS) {
            Vec3 loc = hit.getLocation();
            return new Vec3(x, loc.y + 0.08, z);
        }

        // fallback: never return eye height. keep it low.
        return new Vec3(x, referenceY - 1.0, z);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        return false;
    }
}
