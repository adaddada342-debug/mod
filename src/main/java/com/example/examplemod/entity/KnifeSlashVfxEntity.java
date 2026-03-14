package com.example.examplemod.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Pure VFX entity for the Real Knife slash.
 * Slower, huge, super visible debug version.
 */
public class KnifeSlashVfxEntity extends Entity {

    public static final int FRAME_COUNT = 5;        // knife_slash1 ... knife_slash5
    public static final int TICKS_PER_FRAME = 2 ;    // slower: 6 ticks per frame
    public static final int LIFETIME = FRAME_COUNT * TICKS_PER_FRAME; // 30 ticks total

    private static final EntityDataAccessor<Float> ROLL_DEG =
            SynchedEntityData.defineId(KnifeSlashVfxEntity.class, EntityDataSerializers.FLOAT);

    private static final EntityDataAccessor<Float> SCALE =
            SynchedEntityData.defineId(KnifeSlashVfxEntity.class, EntityDataSerializers.FLOAT);

    private int age = 0;

    public KnifeSlashVfxEntity(EntityType<? extends KnifeSlashVfxEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        updateBigBB();
    }

    public KnifeSlashVfxEntity(EntityType<? extends KnifeSlashVfxEntity> type, Level level,
                               double x, double y, double z, float rollDeg, float scale) {
        this(type, level);
        setPos(x, y, z);
        setRollDeg(rollDeg);
        setScale(scale);
        updateBigBB();
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(ROLL_DEG, 0.0f);
        this.entityData.define(SCALE, 10.0f); // huge default for debugging
    }

    @Override
    public void tick() {
        super.tick();

        // keep BB valid and non-zero
        updateBigBB();

        age++;
        if (age >= LIFETIME) {
            discard();
        }
    }

    /**
     * 0..FRAME_COUNT-1, used by renderer to select knife_slash{frame+1}.png
     */
    public int getFrameIndex() {
        int frame = age / TICKS_PER_FRAME;
        if (frame < 0) return 0;
        if (frame >= FRAME_COUNT) return FRAME_COUNT - 1;
        return frame;
    }

    public int getAge() {
        return age;
    }

    public float getRollDeg() {
        return this.entityData.get(ROLL_DEG);
    }

    public void setRollDeg(float deg) {
        this.entityData.set(ROLL_DEG, deg);
    }

    public float getScale() {
        return this.entityData.get(SCALE);
    }

    public void setScale(float s) {
        this.entityData.set(SCALE, s);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        age = tag.getInt("Age");
        if (tag.contains("RollDeg")) setRollDeg(tag.getFloat("RollDeg"));
        if (tag.contains("Scale")) setScale(tag.getFloat("Scale"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Age", age);
        tag.putFloat("RollDeg", getRollDeg());
        tag.putFloat("Scale", getScale());
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double dist) {
        return dist < 512.0D * 512.0D;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isInvisible() {
        return false;
    }

    /**
     * This is the correct hook in 1.20.x to prevent render culling.
     * We return an absurdly inflated box (debug mode).
     */
    @Override
    public AABB getBoundingBoxForCulling() {
        return this.getBoundingBox().inflate(64.0D);
    }

    /**
     * Ensure the entity has a real bounding box. Some VFX-only entities effectively
     * end up with a tiny/invalid BB and get culled before your renderer draws.
     */
    private void updateBigBB() {
        this.setBoundingBox(new AABB(
                getX() - 1.0D, getY() - 1.0D, getZ() - 1.0D,
                getX() + 1.0D, getY() + 1.0D, getZ() + 1.0D
        ));
    }
}
