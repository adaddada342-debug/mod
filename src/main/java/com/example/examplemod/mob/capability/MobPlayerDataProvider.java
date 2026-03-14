package com.example.examplemod.mob.capability;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class MobPlayerDataProvider implements ICapabilitySerializable<CompoundTag> {

    private final MobPlayerData backend = new MobPlayerData();
    private final LazyOptional<IMobPlayerData> optional = LazyOptional.of(() -> backend);

    @Override
    public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        return MobCapabilities.MOB_PLAYER_DATA.orEmpty(cap, optional);
    }

    @Override
    public CompoundTag serializeNBT() {
        return backend.save();
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        backend.load(nbt);
    }

    public void invalidate() {
        optional.invalidate();
    }
}
