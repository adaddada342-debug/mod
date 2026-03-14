package com.example.examplemod.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

public class KnifeActorEntity extends Entity implements GeoEntity {

    private static final EntityDataAccessor<String> OWNER_UUID =
            SynchedEntityData.defineId(KnifeActorEntity.class, EntityDataSerializers.STRING);

    private static final EntityDataAccessor<Integer> TARGET_ID =
            SynchedEntityData.defineId(KnifeActorEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private static final RawAnimation STAB_SOUL = RawAnimation.begin().thenPlay("stab_soul");

    // Offsets (tuned by you)
    private static final double RIGHT = 0.20;
    private static final double FORWARD = -0.38;

    // Model forward correction
    private static final float MODEL_YAW_OFFSET = -90.0F;

    // Lifetime + timing
    private static final int MAX_TICKS = 25;
    private static final int IMPACT_TICK = 9;

    private boolean didImpact = false;
    private boolean latchedToTarget = false;

    public KnifeActorEntity(EntityType<? extends KnifeActorEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /** Call once after spawning */
    public void setOwner(Player owner) {
        this.entityData.set(OWNER_UUID, owner.getUUID().toString());
    }

    public UUID getOwnerUUID() {
        String s = this.entityData.get(OWNER_UUID);
        if (s == null || s.isBlank()) return null;
        try { return UUID.fromString(s); } catch (IllegalArgumentException e) { return null; }
    }

    public void setTarget(Entity e) {
        this.entityData.set(TARGET_ID, e == null ? -1 : e.getId());
    }

    public Entity getTarget() {
        int id = this.entityData.get(TARGET_ID);
        if (id < 0) return null;
        return level().getEntity(id);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(OWNER_UUID, "");
        this.entityData.define(TARGET_ID, -1);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("OwnerUUID")) this.entityData.set(OWNER_UUID, tag.getString("OwnerUUID"));
        if (tag.contains("TargetId")) this.entityData.set(TARGET_ID, tag.getInt("TargetId"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("OwnerUUID", this.entityData.get(OWNER_UUID));
        tag.putInt("TargetId", this.entityData.get(TARGET_ID));
    }

    @Override
    public void tick() {
        super.tick();

        Player owner = findOwner();
        if (owner == null) {
            if (!level().isClientSide) discard();
            return;
        }

        // Target latch evaluation (declare ONCE)
        Entity t = getTarget();
        boolean canLatch = (t instanceof LivingEntity le && le.isAlive());

        // After impact tick, snap to target if valid
        if (this.tickCount >= IMPACT_TICK && canLatch) {
            latchedToTarget = true;
        }

        // ----------------- Position + rotation -----------------
        if (latchedToTarget && canLatch) {
            LivingEntity target = (LivingEntity) t;

            // Stick into chest/heart-ish area
            Vec3 p = target.position().add(0, target.getBbHeight() * 0.65, 0);

            // Small forward offset based on target yaw so it's not buried in hitbox
            float yawDeg = target.getYRot();
            float yawRad = yawDeg * ((float) Math.PI / 180f);
            Vec3 forward = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad)).normalize();
            p = p.add(forward.scale(0.15));

            this.setPos(p.x, p.y, p.z);

            float yaw = target.getYRot() + MODEL_YAW_OFFSET;
            this.setYRot(yaw);
            this.setXRot(0);
            this.setYHeadRot(yaw);
            this.setYBodyRot(yaw);
            this.yRotO = yaw;
            this.xRotO = 0;

        } else {
            // Pre-impact: follow owner hand area
            Vec3 pos = computeAttachPos(owner);
            this.setPos(pos.x, pos.y, pos.z);

            float yaw = owner.getYRot() + MODEL_YAW_OFFSET;
            float pitch = owner.getXRot();

            this.setYRot(yaw);
            this.setXRot(pitch);
            this.setYHeadRot(yaw);
            this.setYBodyRot(yaw);
            this.yRotO = yaw;
            this.xRotO = pitch;
        }

        // ----------------- Impact moment -----------------
        if (!level().isClientSide && !didImpact && this.tickCount == IMPACT_TICK) {
            didImpact = true;

            Player owner2 = findOwner();
            if (owner2 == null) return;

            Entity te = getTarget();
            if (!(te instanceof LivingEntity target) || !target.isAlive()) return;

            // DAMAGE
            float dmg = 18.0F;
            target.hurt(level().damageSources().playerAttack(owner2), dmg);

            // KNOCKBACK “energy release”
            Vec3 dir = target.position().subtract(owner2.position()).normalize();
            target.push(dir.x * 1.6, 0.55, dir.z * 1.6);

            // VFX (server-side so everyone sees it)
            ServerLevel sl = (ServerLevel) level();
            Vec3 p = target.position().add(0, target.getBbHeight() * 0.6, 0);

            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                    p.x, p.y, p.z, 28, 0.25, 0.25, 0.25, 0.02);
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,
                    p.x, p.y, p.z, 18, 0.35, 0.20, 0.35, 0.01);
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,
                    p.x, p.y, p.z, 20, 0.25, 0.25, 0.25, 0.25);

            // Screen shake / flash
            com.example.examplemod.network.ModNetworking.sendImpactFxToTracking(sl, p, 1.2f, 10, 3);

            // Sound
            sl.playSound(null, p.x, p.y, p.z,
                    net.minecraft.sounds.SoundEvents.TRIDENT_HIT, net.minecraft.sounds.SoundSource.PLAYERS,
                    1.0f, 0.7f);
        }

        // Auto-despawn safety (server only)
        if (!level().isClientSide && this.tickCount > MAX_TICKS) {
            discard();
        }
    }

    private Player findOwner() {
        UUID id = getOwnerUUID();
        if (id == null) return null;

        if (level() instanceof ServerLevel sl) {
            return sl.getPlayerByUUID(id);
        } else {
            for (Player p : level().players()) {
                if (id.equals(p.getUUID())) return p;
            }
            return null;
        }
    }

    /** Compute a position offset from the owner's yaw (stable forward/right). */
    private Vec3 computeAttachPos(Player owner) {
        float yawDeg = owner.getYRot();
        float yawRad = yawDeg * ((float) Math.PI / 180f);

        Vec3 forward = new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad)).normalize();
        Vec3 right = new Vec3(forward.z, 0.0, -forward.x).normalize();

        Vec3 base = owner.getEyePosition().add(0.0, -0.65, 0.0);

        return base
                .add(right.scale(RIGHT))
                .add(forward.scale(FORWARD));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(
                this,
                "main",
                0,
                (AnimationState<KnifeActorEntity> state) -> state.setAndContinue(STAB_SOUL)
        ));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
