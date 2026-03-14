package com.example.examplemod.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

public class VoidRingEntity extends Entity implements GeoEntity {

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private static final EntityDataAccessor<Integer> MAX_LIFE =
            SynchedEntityData.defineId(VoidRingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> START_TICK =
            SynchedEntityData.defineId(VoidRingEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> BOOM_MULT =
            SynchedEntityData.defineId(VoidRingEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DID_BURST =
            SynchedEntityData.defineId(VoidRingEntity.class, EntityDataSerializers.BOOLEAN);

    private static final int DEFAULT_MAX_LIFE = 200;

    // Must match renderer timing
    private static final float EXTEND_END = 0.55f;
    private static final float FLASH_END  = 0.75f;

    // Must match renderer line length
    private static final float LINE_LENGTH_BLOCKS = 12.0f;

    // === RED ONLY PARTICLES (no vanilla ParticleTypes at all) ===
    private static final DustParticleOptions RED_CORE =
            new DustParticleOptions(new Vector3f(0.85f, 0.05f, 0.05f), 1.6f);

    private static final DustParticleOptions RED_SOFT =
            new DustParticleOptions(new Vector3f(0.60f, 0.05f, 0.05f), 1.1f);

    private static final DustParticleOptions RED_FLASH =
            new DustParticleOptions(new Vector3f(1.00f, 0.15f, 0.15f), 2.4f);

    public VoidRingEntity(EntityType<? extends VoidRingEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public void init(Vec3 groundPos, int lifetime) {
        double cx = Math.floor(groundPos.x) + 0.5;
        double cz = Math.floor(groundPos.z) + 0.5;

        this.setPos(cx, groundPos.y + 0.02, cz);

        entityData.set(MAX_LIFE, Math.max(1, lifetime));
        entityData.set(START_TICK, this.level().getGameTime());
        entityData.set(DID_BURST, false);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(128.0);
    }

    public float getProgress(float partialTick) {
        long start = entityData.get(START_TICK);
        int max = Math.max(1, entityData.get(MAX_LIFE));
        float age = (this.level().getGameTime() - start) + partialTick;
        return Math.min(1f, age / (float) max);
    }

    public void setBoomMult(float mult) {
        entityData.set(BOOM_MULT, Math.max(0.1f, mult));
    }

    public float getBoomMult() {
        return entityData.get(BOOM_MULT);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;

        ServerLevel sl = (ServerLevel) level();
        long start = entityData.get(START_TICK);
        int max = Math.max(1, entityData.get(MAX_LIFE));
        long ageTicks = this.level().getGameTime() - start;

        if (ageTicks > max) {
            discard();
            return;
        }

        float t = Math.min(1f, ageTicks / (float) max);
        float boom = Math.max(1.0f, getBoomMult());

        // One-time detonation when the line finishes extending
        if (!entityData.get(DID_BURST) && t >= EXTEND_END) {
            entityData.set(DID_BURST, true);
            detonate(sl, boom);
        }

        // Short controlled afterglow during flash window (RED ONLY)
        if (t >= EXTEND_END && t < FLASH_END) {
            float u = (t - EXTEND_END) / (FLASH_END - EXTEND_END); // 0..1
            afterglow(sl, boom, u);
        }
    }

    private void detonate(ServerLevel sl, float boom) {
        // Structured red burst along the line: clean + ominous (no spam)
        int points = 18 + (int) (8 * boom);
        double half = LINE_LENGTH_BLOCKS * 0.5;

        // Main seam burst
        for (int i = 0; i < points; i++) {
            double x = getX() + (-half + (LINE_LENGTH_BLOCKS * i / (double) (points - 1)));
            double y = getY() + 0.06;
            double z = getZ();

            sl.sendParticles(
                    RED_CORE,
                    x, y, z,
                    1,
                    0.05, 0.02, 0.05,
                    0.0
            );

            // Soft fringe (every few points, still red)
            if ((i % 3) == 0) {
                sl.sendParticles(
                        RED_SOFT,
                        x, y, z,
                        1,
                        0.10, 0.03, 0.10,
                        0.0
                );
            }
        }

        // Central flash (red-only “impact frame”)
        sl.sendParticles(
                RED_FLASH,
                getX(), getY() + 0.10, getZ(),
                14 + (int) (10 * boom),
                0.35, 0.06, 0.35,
                0.01
        );

        // Two end pops (still red)
        pop(sl, getX() - half, boom);
        pop(sl, getX() + half, boom);
    }

    private void pop(ServerLevel sl, double x, float boom) {
        int countCore = 6 + (int) (4 * boom);
        int countSoft = 4 + (int) (3 * boom);

        sl.sendParticles(
                RED_CORE,
                x, getY() + 0.07, getZ(),
                countCore,
                0.14, 0.03, 0.14,
                0.01
        );

        sl.sendParticles(
                RED_SOFT,
                x, getY() + 0.07, getZ(),
                countSoft,
                0.18, 0.04, 0.18,
                0.00
        );
    }

    private void afterglow(ServerLevel sl, float boom, float u) {
        // Peak mid-window
        float peak = (float) Math.sin(Math.PI * u); // 0->1->0

        // Rate-limit hard (avoid spam)
        double chance = 0.18 + 0.30 * peak; // 18%..48%
        if (random.nextDouble() > chance) return;

        // A couple embers near center
        int count = 1 + (random.nextDouble() < (0.25 * peak) ? 1 : 0);

        for (int i = 0; i < count; i++) {
            double px = getX() + (random.nextDouble() - 0.5) * (LINE_LENGTH_BLOCKS * 0.35);
            double pz = getZ() + (random.nextDouble() - 0.5) * (0.45 + 0.65 * peak);
            double py = getY() + 0.06 + random.nextDouble() * 0.04;

            // Mix core + soft red for depth (still red-only)
            DustParticleOptions dust = (random.nextDouble() < 0.55) ? RED_SOFT : RED_CORE;

            sl.sendParticles(
                    dust,
                    px, py, pz,
                    1,
                    0.03, 0.02, 0.03,
                    0.0
            );

            // Rare tiny "spark" via brighter red dust (still red-only)
            if (random.nextDouble() < 0.18 * peak * boom) {
                sl.sendParticles(
                        RED_FLASH,
                        px, py, pz,
                        1,
                        0.02, 0.02, 0.02,
                        0.0
                );
            }
        }
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(MAX_LIFE, DEFAULT_MAX_LIFE);
        entityData.define(START_TICK, 0L);
        entityData.define(BOOM_MULT, 1.0f);
        entityData.define(DID_BURST, false);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        int ml = tag.getInt("MaxLife");
        if (ml <= 0) ml = DEFAULT_MAX_LIFE;
        entityData.set(MAX_LIFE, ml);

        entityData.set(START_TICK, tag.getLong("StartTick"));

        if (tag.contains("BoomMult")) {
            entityData.set(BOOM_MULT, Math.max(0.1f, tag.getFloat("BoomMult")));
        }
        if (tag.contains("DidBurst")) {
            entityData.set(DID_BURST, tag.getBoolean("DidBurst"));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("MaxLife", entityData.get(MAX_LIFE));
        tag.putLong("StartTick", entityData.get(START_TICK));
        tag.putFloat("BoomMult", entityData.get(BOOM_MULT));
        tag.putBoolean("DidBurst", entityData.get(DID_BURST));
    }

    @Override
    public boolean isPickable() { return false; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) { }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
