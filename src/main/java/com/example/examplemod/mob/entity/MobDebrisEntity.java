package com.example.examplemod.mob.entity;

import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.server.MobStateAccess;
import com.example.examplemod.mob.server.debris.MobDebrisController;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.UUID;

public class MobDebrisEntity extends Entity {

    private static final EntityDataAccessor<Integer> BLOCK_STATE_ID =
            SynchedEntityData.defineId(MobDebrisEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MODE_ID =
            SynchedEntityData.defineId(MobDebrisEntity.class, EntityDataSerializers.INT);

    private UUID ownerUuid;
    private double orbitRadius = 2.5D;
    private float orbitSpeed = 0.035F;
    private double orbitPhase;
    private double orbitHeight;
    private double hoverX;
    private double hoverY;
    private double hoverZ;
    private long spawnGameTime;
    private int timeoutTicks = 20 * 30;
    private boolean removalNotified;
    private float impactDamage;
    private int entityHitsRemaining;

    public MobDebrisEntity(EntityType<? extends MobDebrisEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(BLOCK_STATE_ID, 0);
        this.entityData.define(MODE_ID, MobDebrisMode.ORBIT.getId());
    }

    public void setOwnerUuid(UUID ownerUuid) {
        this.ownerUuid = ownerUuid;
    }

    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public void setStoredBlockState(BlockState state) {
        this.entityData.set(BLOCK_STATE_ID, Block.getId(state));
    }

    public BlockState getStoredBlockState() {
        return Block.stateById(this.entityData.get(BLOCK_STATE_ID));
    }

    public void setDebrisMode(MobDebrisMode mode) {
        this.entityData.set(MODE_ID, mode.getId());
        applyModeState(mode);
    }

    public MobDebrisMode getDebrisMode() {
        return MobDebrisMode.byId(this.entityData.get(MODE_ID));
    }

    public void configureOrbit(double radius, float speed, double phase, double height) {
        this.orbitRadius = radius;
        this.orbitSpeed = speed;
        this.orbitPhase = phase;
        this.orbitHeight = height;
        setDebrisMode(MobDebrisMode.ORBIT);
    }

    public void suspendAtCurrentPosition() {
        this.hoverX = getX();
        this.hoverY = getY();
        this.hoverZ = getZ();
        setDebrisMode(MobDebrisMode.SUSPEND);
    }

    public void launch(Vec3 velocity) {
        setDebrisMode(MobDebrisMode.LAUNCH);
        setDeltaMovement(velocity);
        this.hurtMarked = true;
    }

    public void dropToFall() {
        setDebrisMode(MobDebrisMode.FALL);
    }

    public void setTimeoutTicks(int timeoutTicks) {
        this.timeoutTicks = timeoutTicks;
    }

    public void setSpawnGameTime(long spawnGameTime) {
        this.spawnGameTime = spawnGameTime;
    }

    public void configureImpactFragment(float impactDamage, int entityHitsRemaining) {
        this.impactDamage = Math.max(0.0F, impactDamage);
        this.entityHitsRemaining = Math.max(0, entityHitsRemaining);
    }

    @Override
    public void tick() {
        super.tick();

        if (level().isClientSide) {
            return;
        }

        if (isTimedOut()) {
            discard();
            return;
        }

        Player owner = resolveOwner();
        if (!isOwnerValid(owner)) {
            discard();
            return;
        }

        switch (getDebrisMode()) {
            case ORBIT -> tickOrbit(owner);
            case SUSPEND -> tickSuspend();
            case LAUNCH -> tickBallistic(owner, true);
            case FALL -> tickBallistic(owner, false);
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && !removalNotified) {
            removalNotified = true;
            MobDebrisController.onDebrisRemoved(this);
        }
        super.remove(reason);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) {
            ownerUuid = tag.getUUID("Owner");
        }
        setStoredBlockState(Block.stateById(tag.getInt("BlockStateId")));
        setDebrisMode(MobDebrisMode.byId(tag.getInt("Mode")));
        orbitRadius = tag.getDouble("OrbitRadius");
        orbitSpeed = tag.getFloat("OrbitSpeed");
        orbitPhase = tag.getDouble("OrbitPhase");
        orbitHeight = tag.getDouble("OrbitHeight");
        hoverX = tag.getDouble("HoverX");
        hoverY = tag.getDouble("HoverY");
        hoverZ = tag.getDouble("HoverZ");
        spawnGameTime = tag.getLong("SpawnGameTime");
        timeoutTicks = tag.getInt("TimeoutTicks");
        impactDamage = tag.getFloat("ImpactDamage");
        entityHitsRemaining = tag.getInt("EntityHitsRemaining");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerUuid != null) {
            tag.putUUID("Owner", ownerUuid);
        }
        tag.putInt("BlockStateId", entityData.get(BLOCK_STATE_ID));
        tag.putInt("Mode", entityData.get(MODE_ID));
        tag.putDouble("OrbitRadius", orbitRadius);
        tag.putFloat("OrbitSpeed", orbitSpeed);
        tag.putDouble("OrbitPhase", orbitPhase);
        tag.putDouble("OrbitHeight", orbitHeight);
        tag.putDouble("HoverX", hoverX);
        tag.putDouble("HoverY", hoverY);
        tag.putDouble("HoverZ", hoverZ);
        tag.putLong("SpawnGameTime", spawnGameTime);
        tag.putInt("TimeoutTicks", timeoutTicks);
        tag.putFloat("ImpactDamage", impactDamage);
        tag.putInt("EntityHitsRemaining", entityHitsRemaining);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    private void tickOrbit(Player owner) {
        long age = level().getGameTime() - spawnGameTime;
        double intensity = getPresenceIntensity(owner);
        double baseYaw = Math.toRadians(owner.getYRot());
        double angle = baseYaw + orbitPhase + (age * orbitSpeed * (1.0D + (intensity * 0.35D)));
        double radiusNoise = (0.12D + (intensity * 0.12D)) * Math.sin((age * (0.11D + (intensity * 0.03D))) + (orbitPhase * 1.7D));
        double bob = (0.08D + (intensity * 0.09D)) * Math.sin((age * (0.09D + (intensity * 0.04D))) + orbitPhase);
        double weave = intensity * 0.10D * Math.cos((age * 0.07D) + (orbitPhase * 0.9D));

        Vec3 center = owner.position().add(0.0D, owner.getBbHeight() * 0.75D + orbitHeight, 0.0D);
        Vec3 desired = new Vec3(
                center.x + Math.cos(angle) * (orbitRadius + radiusNoise),
                center.y + bob + weave,
                center.z + Math.sin(angle) * (orbitRadius + radiusNoise)
        );

        Vec3 next = position().lerp(desired, Mth.clamp(0.35D + (intensity * 0.08D), 0.35D, 0.48D));
        setPos(next.x, next.y, next.z);
        setDeltaMovement(Vec3.ZERO);
        this.hurtMarked = true;
    }

    private void tickSuspend() {
        long age = level().getGameTime() - spawnGameTime;
        Player owner = resolveOwner();
        double intensity = owner == null ? 0.0D : getPresenceIntensity(owner);
        double bob = (0.04D + (intensity * 0.05D)) * Math.sin((age * 0.08D) + orbitPhase);
        double sway = intensity * 0.06D * Math.cos((age * 0.05D) + (orbitPhase * 1.2D));
        Vec3 desired = new Vec3(hoverX + sway, hoverY + bob, hoverZ - sway);
        Vec3 next = position().lerp(desired, Mth.clamp(0.30D + (intensity * 0.06D), 0.30D, 0.40D));
        setPos(next.x, next.y, next.z);
        setDeltaMovement(Vec3.ZERO);
        this.hurtMarked = true;
    }

    private void tickBallistic(Player owner, boolean launchMode) {
        Vec3 motion = getDeltaMovement();
        move(MoverType.SELF, motion);

        if (!onGround()) {
            motion = motion.add(0.0D, -0.04D, 0.0D);
        }
        motion = motion.scale(onGround() ? 0.70D : 0.98D);
        setDeltaMovement(motion);
        this.hurtMarked = true;

        if (entityHitsRemaining > 0) {
            LivingEntity hitTarget = findImpactTarget(owner);
            if (hitTarget != null) {
                applyEntityImpact(owner, hitTarget, motion);
                return;
            }
        }

        if (launchMode && (horizontalCollision || verticalCollision)) {
            setDebrisMode(MobDebrisMode.FALL);
            return;
        }

        if (onGround()) {
            setDeltaMovement(motion.x * 0.60D, 0.0D, motion.z * 0.60D);
            if (motion.horizontalDistanceSqr() < 0.0004D) {
                discard();
            }
        }
    }

    private boolean isTimedOut() {
        return timeoutTicks > 0 && (level().getGameTime() - spawnGameTime) >= timeoutTicks;
    }

    private LivingEntity findImpactTarget(Player owner) {
        return level().getEntitiesOfClass(
                        LivingEntity.class,
                        getBoundingBox().inflate(0.18D),
                        target -> canImpactEntity(owner, target))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private boolean canImpactEntity(Player owner, LivingEntity target) {
        if (target == null || !target.isAlive()) {
            return false;
        }
        if (target == owner) {
            return false;
        }
        if (ownerUuid != null && ownerUuid.equals(target.getUUID())) {
            return false;
        }
        if (target instanceof Player player && (player.isSpectator() || player.isCreative())) {
            return false;
        }
        return !target.isRemoved();
    }

    private void applyEntityImpact(Player owner, LivingEntity target, Vec3 motion) {
        Vec3 direction = motion.lengthSqr() > 0.0001D
                ? motion.normalize()
                : new Vec3(0.0D, 0.15D, 0.0D);
        float damage = impactDamage;
        if (damage > 0.0F) {
            target.invulnerableTime = 0;
            if (owner != null) {
                target.hurt(owner.damageSources().playerAttack(owner), damage);
            } else {
                target.hurt(damageSources().generic(), damage);
            }
        }

        Vec3 push = direction.scale(0.30D + (damage * 0.08D)).add(0.0D, 0.10D, 0.0D);
        target.setDeltaMovement(target.getDeltaMovement().scale(0.25D).add(push));
        target.fallDistance = 0.0F;
        target.hurtMarked = true;

        entityHitsRemaining = Math.max(0, entityHitsRemaining - 1);
        impactDamage *= 0.65F;
        setDebrisMode(MobDebrisMode.FALL);
        setDeltaMovement(motion.scale(0.42D).add(0.0D, 0.04D, 0.0D));
        this.hurtMarked = true;
    }

    private Player resolveOwner() {
        if (ownerUuid == null) {
            return null;
        }
        if (!(level() instanceof ServerLevel serverLevel)) {
            return null;
        }
        return serverLevel.getPlayerByUUID(ownerUuid);
    }

    private boolean isOwnerValid(Player owner) {
        if (owner == null || !owner.isAlive() || owner.level() != level()) {
            return false;
        }
        return MobStateAccess.get(owner)
                .map(data -> data.isMobActive())
                .orElse(false);
    }

    private double getPresenceIntensity(Player owner) {
        if (owner == null) {
            return 0.0D;
        }
        return MobStateAccess.get(owner)
                .map(data -> {
                    if (data.getMode() == MobPowerMode.QUESTION) {
                        return 1.0D;
                    }
                    if (data.getMode() == MobPowerMode.HUNDRED) {
                        return 0.72D;
                    }
                    return Mth.clamp(data.getPercent() / 100.0D, 0.0D, 0.58D);
                })
                .orElse(0.0D);
    }

    private void applyModeState(MobDebrisMode mode) {
        boolean kinematic = mode == MobDebrisMode.ORBIT || mode == MobDebrisMode.SUSPEND;
        this.noPhysics = kinematic;
        this.setNoGravity(kinematic);
        if (kinematic) {
            setDeltaMovement(Vec3.ZERO);
        }
        if (mode == MobDebrisMode.SUSPEND) {
            hoverX = getX();
            hoverY = getY();
            hoverZ = getZ();
        }
    }
}
