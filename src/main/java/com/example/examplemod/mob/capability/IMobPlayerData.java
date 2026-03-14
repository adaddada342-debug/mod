package com.example.examplemod.mob.capability;

import net.minecraft.nbt.CompoundTag;

public interface IMobPlayerData {

    boolean isMobActive();

    void setMobActive(boolean mobActive);

    int getPercent();

    void setPercent(int percent);

    MobPowerMode getMode();

    void setMode(MobPowerMode mode);

    void copyPersistentFrom(IMobPlayerData other);

    CompoundTag save();

    void load(CompoundTag tag);

    void markDirty();

    boolean isDirty();

    void clearDirty();
}
