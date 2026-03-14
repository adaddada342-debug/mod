package com.example.examplemod.client.cutscene;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public class CutsceneCameraEntity extends Entity {

    public CutsceneCameraEntity(Level level) {
        super(EntityType.MARKER, level);

        // Marker entity is perfect for camera: make it totally non-physical and invisible
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvisible(true);
        this.setInvulnerable(true);
    }

    /**
     * Factory used by CutsceneManager
     */
    public static CutsceneCameraEntity createClientCamera() {
        // Client-only entity; level is available from Minecraft when called.
        // Note: CutsceneManager already checks mc.level != null
        Level level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return null;

        CutsceneCameraEntity e = new CutsceneCameraEntity(level);
        // Add to level so the camera entity exists for rendering/view calculations
        level.addFreshEntity(e);
        return e;
    }

    @Override
    public void tick() {
        // Camera is driven externally. Do NOT let vanilla movement/physics touch it.
        this.setDeltaMovement(0.0, 0.0, 0.0);
        this.setNoGravity(true);
        this.noPhysics = true;
        this.fallDistance = 0.0F;
        super.tick();
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double dist) {
        return false;
    }

    @Override
    public boolean isInvisible() {
        return true;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
