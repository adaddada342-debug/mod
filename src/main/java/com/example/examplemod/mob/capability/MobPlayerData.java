package com.example.examplemod.mob.capability;

import net.minecraft.nbt.CompoundTag;

public class MobPlayerData implements IMobPlayerData {

    private static final String TAG_ACTIVE = "MobActive";
    private static final String TAG_PERCENT = "Percent";
    private static final String TAG_MODE = "Mode";

    private boolean mobActive;
    private int percent;
    private MobPowerMode mode = MobPowerMode.NORMAL;

    private transient boolean dirty;

    @Override
    public boolean isMobActive() {
        return mobActive;
    }

    @Override
    public void setMobActive(boolean mobActive) {
        this.mobActive = mobActive;
    }

    @Override
    public int getPercent() {
        return percent;
    }

    @Override
    public void setPercent(int percent) {
        this.percent = Math.max(0, Math.min(100, percent));
    }

    @Override
    public MobPowerMode getMode() {
        return mode;
    }

    @Override
    public void setMode(MobPowerMode mode) {
        this.mode = mode == null ? MobPowerMode.NORMAL : mode;
    }

    @Override
    public void copyPersistentFrom(IMobPlayerData other) {
        setMobActive(other.isMobActive());
        setPercent(other.getPercent());
        setMode(other.getMode());
    }

    @Override
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(TAG_ACTIVE, mobActive);
        tag.putInt(TAG_PERCENT, percent);
        tag.putString(TAG_MODE, mode.getSerializedName());
        return tag;
    }

    @Override
    public void load(CompoundTag tag) {
        setMobActive(tag.getBoolean(TAG_ACTIVE));
        setPercent(tag.getInt(TAG_PERCENT));
        setMode(MobPowerMode.byName(tag.getString(TAG_MODE)));
        clearDirty();
    }

    @Override
    public void markDirty() {
        dirty = true;
    }

    @Override
    public boolean isDirty() {
        return dirty;
    }

    @Override
    public void clearDirty() {
        dirty = false;
    }
}
