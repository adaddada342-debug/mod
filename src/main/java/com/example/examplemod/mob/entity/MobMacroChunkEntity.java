package com.example.examplemod.mob.entity;

import com.example.examplemod.Determinant;

import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.server.MobStateAccess;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import com.example.examplemod.mob.server.macro.MobMacroChunkController;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.UUID;

public class MobMacroChunkEntity extends Entity {

    private static final boolean DEBUG_DIAGNOSTICS = true;

    private static final EntityDataAccessor<Integer> PRIMARY_BLOCK_STATE_ID =
            SynchedEntityData.defineId(MobMacroChunkEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SECONDARY_BLOCK_STATE_ID =
            SynchedEntityData.defineId(MobMacroChunkEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACCENT_BLOCK_STATE_ID =
            SynchedEntityData.defineId(MobMacroChunkEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MODE_ID =
            SynchedEntityData.defineId(MobMacroChunkEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SIZE_X =
            SynchedEntityData.defineId(MobMacroChunkEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SIZE_Y =
            SynchedEntityData.defineId(MobMacroChunkEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SIZE_Z =
            SynchedEntityData.defineId(MobMacroChunkEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BLOCK_COUNT =
            SynchedEntityData.defineId(MobMacroChunkEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> WORLD_PATTERN_ID =
            SynchedEntityData.defineId(MobMacroChunkEntity.class, EntityDataSerializers.INT);

    private UUID ownerUuid;
    private boolean autonomous;
    private double holdDistance = 4.0D;
    private double holdVerticalOffset = 1.5D;
    private double suspensionAngle;
    private float impactStrength = 1.0F;
    private long spawnGameTime;
    private int timeoutTicks = 20 * 18;
    private int modeTicks;
    private boolean removalNotified;
    private boolean impactApplied;
    private double verticalSpan;
    private double verticalRate;
    private double driftScale;

    public MobMacroChunkEntity(EntityType<? extends MobMacroChunkEntity> type, Level level) {
        super(type, level);
        this.blocksBuilding = true;
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(PRIMARY_BLOCK_STATE_ID, 0);
        this.entityData.define(SECONDARY_BLOCK_STATE_ID, 0);
        this.entityData.define(ACCENT_BLOCK_STATE_ID, 0);
        this.entityData.define(MODE_ID, MobMacroChunkMode.RISE.getId());
        this.entityData.define(SIZE_X, 1);
        this.entityData.define(SIZE_Y, 1);
        this.entityData.define(SIZE_Z, 1);
        this.entityData.define(BLOCK_COUNT, 1);
        this.entityData.define(WORLD_PATTERN_ID, MobMacroWorldPattern.ORBIT.getId());
    }

    public void setOwnerUuid(UUID ownerUuid) {
        this.ownerUuid = ownerUuid;
    }

    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public void configureMass(BlockState primary, BlockState secondary, BlockState accent,
                              int sizeX, int sizeY, int sizeZ, int blockCount) {
        this.entityData.set(PRIMARY_BLOCK_STATE_ID, Block.getId(primary));
        this.entityData.set(SECONDARY_BLOCK_STATE_ID, Block.getId(secondary));
        this.entityData.set(ACCENT_BLOCK_STATE_ID, Block.getId(accent));
        this.entityData.set(SIZE_X, Math.max(1, sizeX));
        this.entityData.set(SIZE_Y, Math.max(1, sizeY));
        this.entityData.set(SIZE_Z, Math.max(1, sizeZ));
        this.entityData.set(BLOCK_COUNT, Math.max(1, blockCount));
        refreshDimensions();
    }

    public BlockState getPrimaryBlockState() {
        return Block.stateById(this.entityData.get(PRIMARY_BLOCK_STATE_ID));
    }

    public BlockState getSecondaryBlockState() {
        return Block.stateById(this.entityData.get(SECONDARY_BLOCK_STATE_ID));
    }

    public BlockState getAccentBlockState() {
        return Block.stateById(this.entityData.get(ACCENT_BLOCK_STATE_ID));
    }

    public int getLogicalSizeX() {
        return this.entityData.get(SIZE_X);
    }

    public int getLogicalSizeY() {
        return this.entityData.get(SIZE_Y);
    }

    public int getLogicalSizeZ() {
        return this.entityData.get(SIZE_Z);
    }

    public int getMassBlockCount() {
        return this.entityData.get(BLOCK_COUNT);
    }

    public int getLogicalMaxSpan() {
        return Math.max(getLogicalSizeX(), Math.max(getLogicalSizeY(), getLogicalSizeZ()));
    }

    public void setAutonomous(boolean autonomous) {
        this.autonomous = autonomous;
    }

    public boolean isAutonomous() {
        return autonomous;
    }

    public float getImpactStrength() {
        return impactStrength;
    }

    public void setSpawnGameTime(long spawnGameTime) {
        this.spawnGameTime = spawnGameTime;
    }

    public void setTimeoutTicks(int timeoutTicks) {
        this.timeoutTicks = timeoutTicks;
    }

    public MobMacroWorldPattern getWorldPattern() {
        return MobMacroWorldPattern.byId(this.entityData.get(WORLD_PATTERN_ID));
    }

    public boolean isStormPattern() {
        return getWorldPattern() != MobMacroWorldPattern.ORBIT;
    }

    public void beginRise(double holdDistance, double holdVerticalOffset, double suspensionAngle, float impactStrength) {
        beginRise(holdDistance, holdVerticalOffset, suspensionAngle, impactStrength, MobMacroWorldPattern.ORBIT, 0.0D, 0.0D, 0.0D);
    }

    public void beginRise(double holdDistance,
                          double holdVerticalOffset,
                          double suspensionAngle,
                          float impactStrength,
                          MobMacroWorldPattern worldPattern,
                          double verticalSpan,
                          double verticalRate,
                          double driftScale) {
        this.holdDistance = holdDistance;
        this.holdVerticalOffset = holdVerticalOffset;
        this.suspensionAngle = suspensionAngle;
        this.impactStrength = impactStrength;
        this.verticalSpan = Math.max(0.0D, verticalSpan);
        this.verticalRate = verticalRate;
        this.driftScale = Math.max(0.0D, driftScale);
        this.entityData.set(WORLD_PATTERN_ID, worldPattern.getId());
        setMacroMode(MobMacroChunkMode.RISE);
    }

    public void setMacroMode(MobMacroChunkMode mode) {
        this.entityData.set(MODE_ID, mode.getId());
        this.modeTicks = 0;
        if (mode != MobMacroChunkMode.IMPACT) {
            this.impactApplied = false;
        }
        applyModeState(mode);
    }

    public MobMacroChunkMode getMacroMode() {
        return MobMacroChunkMode.byId(this.entityData.get(MODE_ID));
    }

    public boolean isHeldState() {
        MobMacroChunkMode mode = getMacroMode();
        return mode == MobMacroChunkMode.RISE || mode == MobMacroChunkMode.SUSPEND || mode == MobMacroChunkMode.AIMED;
    }

    public void launch(Vec3 velocity, float impactStrength) {
        this.impactStrength = impactStrength;
        setMacroMode(MobMacroChunkMode.LAUNCH);
        setDeltaMovement(velocity);
        this.hurtMarked = true;
    }

    public void release() {
        setMacroMode(MobMacroChunkMode.RELEASE);
    }

    @Override
    public void tick() {
        super.tick();
        this.modeTicks++;

        if (level().isClientSide) {
            return;
        }

        Player owner = resolveOwner();
        if (isTimedOut()) {
            discardWithReason(owner, "timeout");
            return;
        }

        if (!isOwnerValid(owner)) {
            discardWithReason(owner, "owner-invalid-or-inactive");
            return;
        }

        switch (getMacroMode()) {
            case RISE -> tickRise(owner);
            case SUSPEND -> tickSuspend(owner);
            case AIMED -> tickAimed(owner);
            case LAUNCH -> tickLaunch(owner);
            case IMPACT -> tickImpact(owner);
            case RELEASE -> tickRelease();
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && !removalNotified) {
            removalNotified = true;
            MobMacroChunkController.onChunkRemoved(this);
        }
        super.remove(reason);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SIZE_X.equals(key) || SIZE_Y.equals(key) || SIZE_Z.equals(key)) {
            refreshDimensions();
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) {
            ownerUuid = tag.getUUID("Owner");
        }
        this.entityData.set(PRIMARY_BLOCK_STATE_ID, tag.getInt("PrimaryBlockStateId"));
        this.entityData.set(SECONDARY_BLOCK_STATE_ID, tag.getInt("SecondaryBlockStateId"));
        this.entityData.set(ACCENT_BLOCK_STATE_ID, tag.getInt("AccentBlockStateId"));
        this.entityData.set(MODE_ID, tag.getInt("Mode"));
        this.entityData.set(SIZE_X, tag.getInt("SizeX"));
        this.entityData.set(SIZE_Y, tag.getInt("SizeY"));
        this.entityData.set(SIZE_Z, tag.getInt("SizeZ"));
        this.entityData.set(BLOCK_COUNT, tag.getInt("BlockCount"));
        this.entityData.set(WORLD_PATTERN_ID, tag.getInt("WorldPattern"));
        autonomous = tag.getBoolean("Autonomous");
        holdDistance = tag.getDouble("HoldDistance");
        holdVerticalOffset = tag.getDouble("HoldVerticalOffset");
        suspensionAngle = tag.getDouble("SuspensionAngle");
        impactStrength = tag.getFloat("ImpactStrength");
        spawnGameTime = tag.getLong("SpawnGameTime");
        timeoutTicks = tag.getInt("TimeoutTicks");
        verticalSpan = tag.getDouble("VerticalSpan");
        verticalRate = tag.getDouble("VerticalRate");
        driftScale = tag.getDouble("DriftScale");
        refreshDimensions();
        applyModeState(getMacroMode());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerUuid != null) {
            tag.putUUID("Owner", ownerUuid);
        }
        tag.putInt("PrimaryBlockStateId", this.entityData.get(PRIMARY_BLOCK_STATE_ID));
        tag.putInt("SecondaryBlockStateId", this.entityData.get(SECONDARY_BLOCK_STATE_ID));
        tag.putInt("AccentBlockStateId", this.entityData.get(ACCENT_BLOCK_STATE_ID));
        tag.putInt("Mode", this.entityData.get(MODE_ID));
        tag.putInt("SizeX", getLogicalSizeX());
        tag.putInt("SizeY", getLogicalSizeY());
        tag.putInt("SizeZ", getLogicalSizeZ());
        tag.putInt("BlockCount", getMassBlockCount());
        tag.putInt("WorldPattern", this.entityData.get(WORLD_PATTERN_ID));
        tag.putBoolean("Autonomous", autonomous);
        tag.putDouble("HoldDistance", holdDistance);
        tag.putDouble("HoldVerticalOffset", holdVerticalOffset);
        tag.putDouble("SuspensionAngle", suspensionAngle);
        tag.putFloat("ImpactStrength", impactStrength);
        tag.putLong("SpawnGameTime", spawnGameTime);
        tag.putInt("TimeoutTicks", timeoutTicks);
        tag.putDouble("VerticalSpan", verticalSpan);
        tag.putDouble("VerticalRate", verticalRate);
        tag.putDouble("DriftScale", driftScale);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double baseRange = isStormPattern() ? 960.0D : 196.0D;
        double scaledRange = baseRange + (getLogicalMaxSpan() * (isStormPattern() ? 24.0D : 8.0D));
        return distance < (scaledRange * scaledRange);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        float width = Math.max(1.0F, Math.max(getLogicalSizeX(), getLogicalSizeZ()) * 0.85F);
        float height = Math.max(1.0F, getLogicalSizeY() * 0.85F);
        return EntityDimensions.scalable(width, height);
    }

    private void tickRise(Player owner) {
        Vec3 desired = autonomous ? getAutonomousHoldAnchor(owner) : getControlledHoldAnchor(owner);
        double response = autonomous
                ? getApproachStrength(isStormPattern() ? 0.14D : 0.28D)
                : getApproachStrength(0.32D);
        moveKinematicallyToward(desired, response);
        if (position().distanceToSqr(desired) <= (0.14D + Math.min(0.42D, getMassRoot() * 0.035D))) {
            setMacroMode(autonomous ? MobMacroChunkMode.SUSPEND : MobMacroChunkMode.AIMED);
        }
    }

    private void tickSuspend(Player owner) {
        moveKinematicallyToward(getAutonomousHoldAnchor(owner), getApproachStrength(isStormPattern() ? 0.12D : 0.22D));
    }

    private void tickAimed(Player owner) {
        moveKinematicallyToward(getControlledHoldAnchor(owner), getApproachStrength(0.24D));
    }

    private void tickLaunch(Player owner) {
        Vec3 motion = getDeltaMovement();
        AABB nextBox = getBoundingBox().move(motion);
        boolean terrainCollision = !level().noCollision(this, nextBox);
        move(MoverType.SELF, motion);
        this.hurtMarked = true;

        boolean entityCollision = !level().getEntitiesOfClass(
                LivingEntity.class,
                getBoundingBox().inflate(0.15D),
                this::canImpactLiving
        ).isEmpty();

        int maxFlightTicks = isStormPattern() ? 110 : 70;
        if (terrainCollision || horizontalCollision || verticalCollision || onGround() || entityCollision || modeTicks >= maxFlightTicks) {
            setMacroMode(MobMacroChunkMode.IMPACT);
            return;
        }

        Vec3 nextMotion = motion.scale(isStormPattern() ? 0.996D : 0.992D)
                .add(0.0D, isStormPattern() ? -0.008D : -0.012D, 0.0D);
        setDeltaMovement(nextMotion);
    }

    private void tickImpact(Player owner) {
        if (!impactApplied) {
            impactApplied = true;
            applyImpact(owner);
        }
        setMacroMode(MobMacroChunkMode.RELEASE);
    }

    private void tickRelease() {
        if (modeTicks >= (isStormPattern() ? 6 : 4)) {
            discard();
        }
    }

    private void applyImpact(Player owner) {
        if (!(owner instanceof ServerPlayer serverPlayer)) {
            return;
        }

        double eventScale = switch (getWorldPattern()) {
            case HELIX_LEFT, HELIX_RIGHT -> 1.22D;
            case CALAMITY -> 1.42D;
            case ORBIT -> 1.0D;
        };
        Vec3 impactMotion = getDeltaMovement();
        double radius = Math.max(1.75D,
                ((getLogicalMaxSpan() * 0.45D) + (Math.cbrt(getMassBlockCount()) * 0.18D) + (impactStrength * 1.10D)) * eventScale);
        float damage = (float) ((4.0D + (Math.cbrt(getMassBlockCount()) * 2.4D) + (impactStrength * 4.5D)) * eventScale);
        Vec3 origin = position().add(0.0D, getBbHeight() * 0.35D, 0.0D);
        AABB box = getBoundingBox().inflate(radius);

        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box, this::canImpactLiving)) {
            Vec3 away = target.position().subtract(origin);
            double distanceSq = Math.max(0.01D, away.lengthSqr());
            double strength = 1.0D - Math.min(1.0D, Math.sqrt(distanceSq) / radius);
            Vec3 direction = away.lengthSqr() < 0.0001D ? new Vec3(0.0D, 0.1D, 0.0D) : away.normalize();
            Vec3 knockback = direction.scale((0.55D + (impactStrength * 0.45D)) * strength * eventScale)
                    .add(0.0D, 0.18D + (0.18D * strength) + ((eventScale - 1.0D) * 0.10D), 0.0D);
            target.setDeltaMovement(target.getDeltaMovement().scale(isStormPattern() ? 0.12D : 0.25D).add(knockback));
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
            target.invulnerableTime = 0;
            target.hurt(owner.damageSources().playerAttack(owner), damage * (float) Math.max(0.4D, strength));
            int slowDuration = 10 + Mth.floor((float) (impactStrength * 8.0D * Math.max(0.35D, strength) * eventScale));
            int slowAmplifier = strength > 0.65D && impactStrength >= 2.0F ? (isStormPattern() ? 2 : 1) : (isStormPattern() ? 1 : 0);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slowDuration, slowAmplifier, false, false, true));
            if (isStormPattern()) {
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, slowDuration + 20, Math.max(0, slowAmplifier), false, false, true));
            }
        }

        for (Projectile projectile : level().getEntitiesOfClass(
                Projectile.class,
                box,
                projectile -> projectile.isAlive() && projectile.getOwner() != owner)) {
            Vec3 away = projectile.position().subtract(origin);
            if (away.lengthSqr() < 0.001D) {
                away = new Vec3(0.0D, 0.1D, 0.0D);
            }
            projectile.setDeltaMovement(away.normalize().scale((0.9D + (impactStrength * 0.55D)) * eventScale).add(0.0D, 0.08D, 0.0D));
            projectile.hurtMarked = true;
        }

        for (ItemEntity item : level().getEntitiesOfClass(
                ItemEntity.class,
                box,
                item -> item.isAlive())) {
            Vec3 away = item.position().subtract(origin);
            if (away.lengthSqr() < 0.0001D) {
                away = new Vec3(0.0D, 0.12D, 0.0D);
            }
            item.setDeltaMovement(away.normalize().scale((0.45D + (impactStrength * 0.22D)) * eventScale).add(0.0D, 0.12D, 0.0D));
            item.hurtMarked = true;
        }

        MobMacroChunkController.handleImpactCascade(serverPlayer, this, origin, impactMotion);
        MobAudioSyncController.playCue(serverPlayer, MobAudioCue.PSYCHIC_SHOCKWAVE);
        ModNetworking.sendImpactFxToTracking((ServerLevel) level(), origin, (float) (1.8F + (impactStrength * 0.8F * eventScale)), isStormPattern() ? 12 : 8, isStormPattern() ? 3 : 2);
    }

    private boolean canImpactLiving(LivingEntity entity) {
        if (entity == null || !entity.isAlive()) {
            return false;
        }
        if (ownerUuid != null && ownerUuid.equals(entity.getUUID())) {
            return false;
        }
        if (entity instanceof Player player && (player.isSpectator() || player.isCreative())) {
            return false;
        }
        return true;
    }

    private Vec3 getControlledHoldAnchor(Player owner) {
        double age = level().getGameTime() - spawnGameTime;
        double massRoot = getMassRoot();
        Vec3 look = owner.getLookAngle();
        if (look.lengthSqr() < 0.0001D) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        }
        look = look.normalize();
        Vec3 right = look.cross(new Vec3(0.0D, 1.0D, 0.0D));
        if (right.lengthSqr() < 0.0001D) {
            right = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            right = right.normalize();
        }

        double distance = holdDistance + (massRoot * 0.18D);
        double lift = holdVerticalOffset + (getLogicalSizeY() * 0.11D);
        double sway = (0.05D + (massRoot * 0.015D)) * (autonomous ? 0.8D : 1.0D);
        double heave = 0.04D + (massRoot * 0.008D);
        Vec3 pressureOffset = right.scale(Math.sin((age * 0.05D) + suspensionAngle) * sway)
                .add(0.0D, Math.cos((age * 0.035D) + suspensionAngle) * heave, 0.0D);

        return owner.getEyePosition()
                .add(look.scale(distance))
                .add(0.0D, lift, 0.0D)
                .add(pressureOffset);
    }

    private Vec3 getAutonomousHoldAnchor(Player owner) {
        return switch (getWorldPattern()) {
            case HELIX_LEFT, HELIX_RIGHT -> getHelixHoldAnchor(owner);
            case CALAMITY -> getCalamityHoldAnchor(owner);
            case ORBIT -> getOrbitHoldAnchor(owner);
        };
    }

    private Vec3 getOrbitHoldAnchor(Player owner) {
        double age = level().getGameTime() - spawnGameTime;
        double massRoot = getMassRoot();
        double radius = Math.max(3.2D, 2.6D + (getLogicalMaxSpan() * 0.34D) + (massRoot * 0.22D));
        double angularRate = Mth.clamp(0.026D - (massRoot * 0.0018D), 0.009D, 0.024D);
        double angle = suspensionAngle + (age * angularRate);
        double radialPulse = 0.10D + (massRoot * 0.020D);
        double verticalWave = 0.06D + (massRoot * 0.012D);
        double instability = getInstabilityScale(owner);
        Vec3 center = owner.position().add(0.0D, owner.getBbHeight() * 0.95D + holdVerticalOffset, 0.0D);
        double dynamicRadius = radius + (Math.sin((age * 0.024D) + suspensionAngle) * radialPulse);
        return new Vec3(
                center.x + (Math.cos(angle) * dynamicRadius),
                center.y + (Math.sin((age * 0.045D) + suspensionAngle) * verticalWave)
                        + (Math.cos((age * 0.11D) + (suspensionAngle * 0.7D)) * instability),
                center.z + (Math.sin(angle) * dynamicRadius)
        );
    }

    private Vec3 getHelixHoldAnchor(Player owner) {
        double age = level().getGameTime() - spawnGameTime;
        double massRoot = getMassRoot();
        double seed = 0.5D + (0.5D * Math.sin((suspensionAngle * 0.71D) + (getId() * 0.13D)));
        double radius = Math.max(18.0D,
                holdDistance + (massRoot * 0.75D)
                        + (Math.sin((age * 0.010D) + suspensionAngle) * driftScale * 0.32D));
        double angularRate = Mth.clamp((0.028D / (1.0D + (massRoot * 0.18D))), 0.004D, 0.024D);
        double direction = getWorldPattern() == MobMacroWorldPattern.HELIX_LEFT ? 1.0D : -1.0D;
        double angle = suspensionAngle + (age * angularRate * direction);
        double rise = (seed * verticalSpan) + (age * verticalRate);
        double yWave = Math.sin((age * 0.018D) + (suspensionAngle * 1.4D)) * (0.45D + (driftScale * 0.20D));
        Vec3 center = owner.position();
        return new Vec3(
                center.x + (Math.cos(angle) * radius),
                center.y + holdVerticalOffset + rise + yWave,
                center.z + (Math.sin(angle) * radius)
        );
    }

    private Vec3 getCalamityHoldAnchor(Player owner) {
        double age = level().getGameTime() - spawnGameTime;
        double massRoot = getMassRoot();
        double seedA = 0.5D + (0.5D * Math.sin((suspensionAngle * 0.53D) + (getId() * 0.17D)));
        double seedB = 0.5D + (0.5D * Math.cos((suspensionAngle * 0.91D) + (getId() * 0.11D)));
        double baseRadius = Math.max(16.0D, holdDistance + (seedA * driftScale * 1.4D) + (massRoot * 0.65D));
        double orbitalRate = Mth.clamp((0.016D / (1.0D + (massRoot * 0.16D))), 0.0025D, 0.014D);
        double direction = ((getId() & 1) == 0) ? 1.0D : -1.0D;
        double angle = suspensionAngle + (age * orbitalRate * direction)
                + (Math.sin((age * 0.013D) + (suspensionAngle * 1.7D)) * 0.85D);
        double surgePulse = Math.pow(Math.max(0.0D, Math.sin((age * 0.037D) + (suspensionAngle * 2.1D))), 6.0D);
        double rearrange = surgePulse * (6.0D + (driftScale * 0.90D));
        double radial = baseRadius
                + (Math.sin((age * 0.009D) + (suspensionAngle * 0.8D)) * driftScale * 0.85D)
                + (Math.cos((age * 0.016D) + (suspensionAngle * 1.3D)) * driftScale * 0.40D)
                + ((((getId() & 2) == 0) ? 1.0D : -0.65D) * rearrange);
        double swirlX = Math.sin((age * 0.011D) + (suspensionAngle * 0.6D)) * driftScale * 0.60D;
        double swirlZ = Math.cos((age * 0.010D) + (suspensionAngle * 0.9D)) * driftScale * 0.60D;
        double verticalJolt = Math.pow(Math.max(0.0D, Math.cos((age * 0.031D) + (suspensionAngle * 1.4D))), 8.0D)
                * (3.5D + (driftScale * 0.30D));
        double y = owner.getY()
                + holdVerticalOffset
                + (seedB * verticalSpan)
                + (Math.sin((age * 0.014D) + (suspensionAngle * 1.2D)) * driftScale * 0.55D)
                + ((((getId() & 4) == 0) ? 1.0D : -0.35D) * verticalJolt)
                + (age * verticalRate * (((getId() & 8) == 0) ? 0.10D : -0.05D));
        return new Vec3(
                owner.getX() + (Math.cos(angle) * radial) + swirlX,
                y,
                owner.getZ() + (Math.sin(angle) * radial) + swirlZ
        );
    }

    private double getApproachStrength(double baseResponse) {
        return Mth.clamp(baseResponse / (0.86D + (getMassRoot() * 0.10D)), 0.05D, 0.30D);
    }

    private double getMassRoot() {
        return Math.cbrt(Math.max(1, getMassBlockCount()));
    }

    private double getInstabilityScale(Player owner) {
        return MobStateAccess.get(owner)
                .map(data -> {
                    if (data.getMode() == MobPowerMode.QUESTION) {
                        return 0.05D + Math.min(0.10D, getMassRoot() * 0.010D);
                    }
                    if (data.getMode() == MobPowerMode.HUNDRED) {
                        return 0.032D + Math.min(0.06D, getMassRoot() * 0.008D);
                    }
                    return 0.014D + Math.min(0.03D, getMassRoot() * 0.005D);
                })
                .orElse(0.02D);
    }

    private void moveKinematicallyToward(Vec3 desired, double response) {
        Vec3 delta = desired.subtract(position());
        Vec3 next = position().add(delta.scale(Mth.clamp(response, 0.05D, 0.32D)));
        setPos(next.x, next.y, next.z);
        setDeltaMovement(Vec3.ZERO);
        this.hurtMarked = true;
    }

    private boolean isTimedOut() {
        return timeoutTicks > 0 && (level().getGameTime() - spawnGameTime) >= timeoutTicks;
    }

    private Player resolveOwner() {
        if (ownerUuid == null || !(level() instanceof ServerLevel serverLevel)) {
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

    private void discardWithReason(Player owner, String reason) {
        if (!level().isClientSide && autonomous) {
            String ownerName = owner instanceof ServerPlayer serverPlayer ? serverPlayer.getScoreboardName() : ownerUuid != null ? ownerUuid.toString() : "unknown";
            Determinant.LOGGER.warn("[MobMacro] {} autonomous discard pattern={} reason={} mode={} blocks={}",
                    ownerName,
                    getWorldPattern().name(),
                    reason,
                    getMacroMode().name(),
                    getMassBlockCount());
            if (DEBUG_DIAGNOSTICS && owner instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.literal("[MobDbg] discard " + getWorldPattern().name() + ": " + reason), true);
            }
        }
        discard();
    }

    private void applyModeState(MobMacroChunkMode mode) {
        boolean kinematic = mode == MobMacroChunkMode.RISE || mode == MobMacroChunkMode.SUSPEND || mode == MobMacroChunkMode.AIMED;
        this.noPhysics = kinematic;
        this.setNoGravity(kinematic);
        if (kinematic) {
            setDeltaMovement(Vec3.ZERO);
        }
    }
}