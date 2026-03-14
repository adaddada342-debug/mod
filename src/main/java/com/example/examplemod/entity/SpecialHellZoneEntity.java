package com.example.examplemod.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

public class SpecialHellZoneEntity extends Entity implements GeoEntity {

    private static final RawAnimation IDLE =
            RawAnimation.begin().thenLoop("animation.special_hell_zone.idle");

    private final AnimatableInstanceCache cache =
            GeckoLibUtil.createInstanceCache(this);

    private static final EntityDataAccessor<Float> ALPHA =
            SynchedEntityData.defineId(SpecialHellZoneEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> TUBE_ACTIVE =
            SynchedEntityData.defineId(SpecialHellZoneEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> TUBE_HEIGHT =
            SynchedEntityData.defineId(SpecialHellZoneEntity.class, EntityDataSerializers.FLOAT);

    public SpecialHellZoneEntity(EntityType<? extends SpecialHellZoneEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(ALPHA, 0.0f);
        this.entityData.define(TUBE_ACTIVE, false);
        this.entityData.define(TUBE_HEIGHT, 0.0f);
    }

    public float getAlpha() { return this.entityData.get(ALPHA); }
    public void setAlpha(float a) { this.entityData.set(ALPHA, a); }

    public boolean isTubeActive() { return this.entityData.get(TUBE_ACTIVE); }
    public void setTubeActive(boolean b) { this.entityData.set(TUBE_ACTIVE, b); }

    public float getTubeHeight() { return this.entityData.get(TUBE_HEIGHT); }
    public void setTubeHeight(float h) { this.entityData.set(TUBE_HEIGHT, h); }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Alpha")) setAlpha(tag.getFloat("Alpha"));
        if (tag.contains("TubeActive")) setTubeActive(tag.getBoolean("TubeActive"));
        if (tag.contains("TubeHeight")) setTubeHeight(tag.getFloat("TubeHeight"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("Alpha", getAlpha());
        tag.putBoolean("TubeActive", isTubeActive());
        tag.putFloat("TubeHeight", getTubeHeight());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(
                this, "controller", 0,
                state -> {
                    state.setAndContinue(IDLE);
                    return PlayState.CONTINUE;
                }
        ));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
