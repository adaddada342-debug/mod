package com.example.examplemod.mob.capability;

import com.example.examplemod.mob.quality.MobQualityPreset;
import net.minecraft.nbt.CompoundTag;

public interface IMobPlayerData {

    boolean isMobActive();

    void setMobActive(boolean mobActive);

    int getPercent();

    void setPercent(int percent);

    MobPowerMode getMode();

    void setMode(MobPowerMode mode);

    MobQualityPreset getQualityPreset();

    void setQualityPreset(MobQualityPreset preset);

    boolean hasReceivedGuideBook();

    void setReceivedGuideBook(boolean receivedGuideBook);

    void copyPersistentFrom(IMobPlayerData other);

    CompoundTag save();

    void load(CompoundTag tag);

    void markDirty();

    boolean isDirty();

    void clearDirty();
}