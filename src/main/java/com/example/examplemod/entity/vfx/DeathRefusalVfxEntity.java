package com.example.examplemod.entity.vfx;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

public class DeathRefusalVfxEntity extends Entity implements GeoEntity {

    // States (keep yours)
    public static final int STATE_LEAKING = 0;
    public static final int STATE_STABILIZE = 1;

    // Phases for the sphere/beam visual arc
    private static final int PHASE_EXPAND = 0;
    private static final int PHASE_IMPLODE = 1;
    private static final int PHASE_POST = 2;

    // Timing (tune these)
    public static final int EXPAND_TICKS = 60;     // slower expand
    public static final int IMPLODE_TICKS = 14;    // quick collapse
    public static final int POST_TICKS = 18;       // little aftermath before discard

    // Scale targets (renderer caps final world size anyway)
    public static final float START_SCALE = 0.6f;
    public static final float EXPAND_PEAK_SCALE = 12.5f; // this maps to ~50 blocks with your renderer setup
    public static final float IMPLODE_END_SCALE = 0.15f; // tiny “pinpoint” before 2nd explosion

    // Shockwave config (layer)
    public static final int SHOCKWAVE_DURATION_TICKS = 45;
    public static final float SHOCKWAVE_MAX_SCALE = 280f;

    private static final EntityDataAccessor<Integer> STATE =
            SynchedEntityData.defineId(DeathRefusalVfxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> AGE =
            SynchedEntityData.defineId(DeathRefusalVfxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SCALE =
            SynchedEntityData.defineId(DeathRefusalVfxEntity.class, EntityDataSerializers.FLOAT);

    // NEW: phase + timer for phase
    private static final EntityDataAccessor<Integer> PHASE =
            SynchedEntityData.defineId(DeathRefusalVfxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PHASE_T =
            SynchedEntityData.defineId(DeathRefusalVfxEntity.class, EntityDataSerializers.INT);

    // NEW: tells server-side ticker that the implosion “hit zero”
    private static final EntityDataAccessor<Boolean> READY_FOR_SECOND_BOOM =
            SynchedEntityData.defineId(DeathRefusalVfxEntity.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Integer> SHOCKWAVE_AGE =
            SynchedEntityData.defineId(DeathRefusalVfxEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public DeathRefusalVfxEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(STATE, STATE_LEAKING);
        this.entityData.define(AGE, 0);
        this.entityData.define(SCALE, START_SCALE);

        this.entityData.define(PHASE, PHASE_EXPAND);
        this.entityData.define(PHASE_T, 0);
        this.entityData.define(READY_FOR_SECOND_BOOM, false);

        this.entityData.define(SHOCKWAVE_AGE, -1);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // none
    }

    public int getState() { return this.entityData.get(STATE); }
    public int getAge() { return this.entityData.get(AGE); }
    public float getScale() { return this.entityData.get(SCALE); }

    public void stabilize() {
        this.entityData.set(STATE, STATE_STABILIZE);
    }

    // Called by ticker when you want the shockwave
    public void startShockwave() {
        this.entityData.set(SHOCKWAVE_AGE, 0);
    }

    public boolean isShockwaveActive() {
        return this.entityData.get(SHOCKWAVE_AGE) >= 0;
    }

    public float getShockwaveProgress(float partialTicks) {
        int a = this.entityData.get(SHOCKWAVE_AGE);
        if (a < 0) return 0f;
        return Mth.clamp((a + partialTicks) / (float) SHOCKWAVE_DURATION_TICKS, 0f, 1f);
    }

    // Server ticker reads this once to trigger second explosion
    public boolean consumeReadyForSecondBoom() {
        if (!this.entityData.get(READY_FOR_SECOND_BOOM)) return false;
        this.entityData.set(READY_FOR_SECOND_BOOM, false);
        return true;
    }

    @Override
    public void tick() {
        super.tick();

        this.setDeltaMovement(0, 0, 0);
        this.noPhysics = true;
        this.setNoGravity(true);

        this.setBoundingBox(new AABB(
                getX() - 2, getY() - 2, getZ() - 2,
                getX() + 2, getY() + 2, getZ() + 2
        ));

        if (this.level().isClientSide) return;

        this.entityData.set(AGE, getAge() + 1);

        // Tick shockwave timer
        int sw = this.entityData.get(SHOCKWAVE_AGE);
        if (sw >= 0) {
            sw++;
            if (sw >= SHOCKWAVE_DURATION_TICKS) this.entityData.set(SHOCKWAVE_AGE, -1);
            else this.entityData.set(SHOCKWAVE_AGE, sw);
        }

        // Main visual arc runs while leaking
        if (getState() == STATE_LEAKING) {
            int phase = this.entityData.get(PHASE);
            int pt = this.entityData.get(PHASE_T) + 1;
            this.entityData.set(PHASE_T, pt);

            if (phase == PHASE_EXPAND) {
                float t = Mth.clamp(pt / (float) EXPAND_TICKS, 0f, 1f);
                float eased = 1f - (float) Math.pow(1f - t, 3f); // ease-out expand
                float s = Mth.lerp(eased, START_SCALE, EXPAND_PEAK_SCALE);
                this.entityData.set(SCALE, s);

                if (pt >= EXPAND_TICKS) {
                    this.entityData.set(PHASE, PHASE_IMPLODE);
                    this.entityData.set(PHASE_T, 0);
                }
                return;
            }

            if (phase == PHASE_IMPLODE) {
                float t = Mth.clamp(pt / (float) IMPLODE_TICKS, 0f, 1f);
                // ease-in collapse (starts slow then snaps)
                float eased = t * t;
                float s = Mth.lerp(eased, EXPAND_PEAK_SCALE, IMPLODE_END_SCALE);
                this.entityData.set(SCALE, s);

                if (pt >= IMPLODE_TICKS) {
                    // Tell server: “implosion hit 0” → trigger second explosion
                    this.entityData.set(READY_FOR_SECOND_BOOM, true);

                    this.entityData.set(PHASE, PHASE_POST);
                    this.entityData.set(PHASE_T, 0);
                }
                return;
            }

            // Post: keep tiny for a brief moment (lets the second explosion read)
            if (phase == PHASE_POST) {
                this.entityData.set(SCALE, IMPLODE_END_SCALE);

                if (pt >= POST_TICKS) {
                    // Now stabilize/shrink/discard logic can take over if you want
                    this.entityData.set(STATE, STATE_STABILIZE);
                    this.entityData.set(PHASE_T, 0);
                }
                return;
            }
        }

        // Stabilize: shrink out AFTER everything
        if (getState() == STATE_STABILIZE) {
            float scale = getScale() * 0.82f;
            this.entityData.set(SCALE, scale);

            if (scale < 0.06f && !isShockwaveActive()) {
                this.discard();
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
