package com.example.examplemod.mob.entity;

import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.server.MobStateAccess;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import com.example.examplemod.mob.server.macro.MobMacroChunkController;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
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

    public void beginRise(double holdDistance, double holdVerticalOffset, double suspensionAngle, float impactStrength) {
        this.holdDistance = holdDistance;
        this.holdVerticalOffset = holdVerticalOffset;
        this.suspensionAngle = suspensionAngle;
        this.impactStrength = impactStrength;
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

        if (isTimedOut()) {
            discard();
            return;
        }

        Player owner = resolveOwner();
        if (!isOwnerValid(owner)) {
            discard();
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
        autonomous = tag.getBoolean("Autonomous");
        holdDistance = tag.getDouble("HoldDistance");
        holdVerticalOffset = tag.getDouble("HoldVerticalOffset");
        suspensionAngle = tag.getDouble("SuspensionAngle");
        impactStrength = tag.getFloat("ImpactStrength");
        spawnGameTime = tag.getLong("SpawnGameTime");
        timeoutTicks = tag.getInt("TimeoutTicks");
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
        tag.putBoolean("Autonomous", autonomous);
        tag.putDouble("HoldDistance", holdDistance);
        tag.putDouble("HoldVerticalOffset", holdVerticalOffset);
        tag.putDouble("SuspensionAngle", suspensionAngle);
        tag.putFloat("ImpactStrength", impactStrength);
        tag.putLong("SpawnGameTime", spawnGameTime);
        tag.putInt("TimeoutTicks", timeoutTicks);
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
    public EntityDimensions getDimensions(Pose pose) {
        float width = Math.max(1.0F, Math.max(getLogicalSizeX(), getLogicalSizeZ()) * 0.85F);
        float height = Math.max(1.0F, getLogicalSizeY() * 0.85F);
        return EntityDimensions.scalable(width, height);
    }

    private void tickRise(Player owner) {
        Vec3 desired = autonomous ? getAutonomousHoldAnchor(owner) : getControlledHoldAnchor(owner);
        moveKinematicallyToward(desired, 0.18D + (impactStrength * 0.05D));
        if (position().distanceToSqr(desired) <= 0.20D) {
            setMacroMode(autonomous ? MobMacroChunkMode.SUSPEND : MobMacroChunkMode.AIMED);
        }
    }

    private void tickSuspend(Player owner) {
        moveKinematicallyToward(getAutonomousHoldAnchor(owner), 0.16D);
    }

    private void tickAimed(Player owner) {
        moveKinematicallyToward(getControlledHoldAnchor(owner), 0.18D);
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

        if (terrainCollision || horizontalCollision || verticalCollision || onGround() || entityCollision || modeTicks >= 70) {
            setMacroMode(MobMacroChunkMode.IMPACT);
            return;
        }

        Vec3 nextMotion = motion.scale(0.992D).add(0.0D, -0.012D, 0.0D);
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
        if (modeTicks >= 4) {
            discard();
        }
    }

    private void applyImpact(Player owner) {
        if (!(owner instanceof ServerPlayer serverPlayer)) {
            return;
        }

        Vec3 impactMotion = getDeltaMovement();
        double radius = Math.max(1.75D, (getLogicalMaxSpan() * 0.45D) + (Math.cbrt(getMassBlockCount()) * 0.18D) + (impactStrength * 1.10D));
        float damage = (float) (4.0D + (Math.cbrt(getMassBlockCount()) * 2.4D) + (impactStrength * 4.5D));
        Vec3 origin = position().add(0.0D, getBbHeight() * 0.35D, 0.0D);
        AABB box = getBoundingBox().inflate(radius);

        for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, box, this::canImpactLiving)) {
            Vec3 away = target.position().subtract(origin);
            double distanceSq = Math.max(0.01D, away.lengthSqr());
            double strength = 1.0D - Math.min(1.0D, Math.sqrt(distanceSq) / radius);
            Vec3 direction = away.lengthSqr() < 0.0001D ? new Vec3(0.0D, 0.1D, 0.0D) : away.normalize();
            Vec3 knockback = direction.scale((0.55D + (impactStrength * 0.45D)) * strength)
                    .add(0.0D, 0.18D + (0.18D * strength), 0.0D);
            target.setDeltaMovement(target.getDeltaMovement().scale(0.25D).add(knockback));
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
            target.invulnerableTime = 0;
            target.hurt(owner.damageSources().playerAttack(owner), damage * (float) Math.max(0.4D, strength));
            int slowDuration = 10 + Mth.floor((float) (impactStrength * 8.0D * Math.max(0.35D, strength)));
            int slowAmplifier = strength > 0.65D && impactStrength >= 2.0F ? 1 : 0;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slowDuration, slowAmplifier, false, false, true));
        }

        for (Projectile projectile : level().getEntitiesOfClass(
                Projectile.class,
                box,
                projectile -> projectile.isAlive() && projectile.getOwner() != owner)) {
            Vec3 away = projectile.position().subtract(origin);
            if (away.lengthSqr() < 0.001D) {
                away = new Vec3(0.0D, 0.1D, 0.0D);
            }
            projectile.setDeltaMovement(away.normalize().scale(0.9D + (impactStrength * 0.55D)).add(0.0D, 0.08D, 0.0D));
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
            item.setDeltaMovement(away.normalize().scale(0.45D + (impactStrength * 0.22D)).add(0.0D, 0.12D, 0.0D));
            item.hurtMarked = true;
        }

        MobMacroChunkController.handleImpactCascade(serverPlayer, this, origin, impactMotion);
        MobAudioSyncController.playCue(serverPlayer, MobAudioCue.PSYCHIC_SHOCKWAVE);
        ModNetworking.sendImpactFxToTracking((ServerLevel) level(), origin, 1.8F + (impactStrength * 0.8F), 8, 2);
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
        Vec3 look = owner.getLookAngle().normalize();
        double distance = holdDistance + (Math.cbrt(getMassBlockCount()) * 0.10D);
        return owner.getEyePosition()
                .add(look.scale(distance))
                .add(0.0D, holdVerticalOffset + (getLogicalSizeY() * 0.10D), 0.0D);
    }

    private Vec3 getAutonomousHoldAnchor(Player owner) {
        double age = level().getGameTime() - spawnGameTime;
        double radius = Math.max(3.0D, 2.4D + (getLogicalMaxSpan() * 0.30D));
        double angle = suspensionAngle + (age * 0.018D);
        Vec3 center = owner.position().add(0.0D, owner.getBbHeight() * 0.95D + holdVerticalOffset, 0.0D);
        return new Vec3(
                center.x + (Math.cos(angle) * radius),
                center.y + (0.08D * Math.sin((age * 0.05D) + suspensionAngle)),
                center.z + (Math.sin(angle) * radius)
        );
    }

    private void moveKinematicallyToward(Vec3 desired, double response) {
        Vec3 next = position().lerp(desired, Math.min(0.32D, response));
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

    private void applyModeState(MobMacroChunkMode mode) {
        boolean kinematic = mode == MobMacroChunkMode.RISE || mode == MobMacroChunkMode.SUSPEND || mode == MobMacroChunkMode.AIMED;
        this.noPhysics = kinematic;
        this.setNoGravity(kinematic);
        if (kinematic) {
            setDeltaMovement(Vec3.ZERO);
        }
    }
}

