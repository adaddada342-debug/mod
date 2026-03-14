package com.example.examplemod.mob.capability;

import com.example.examplemod.Determinant;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MobCapabilities {

    public static final Capability<IMobPlayerData> MOB_PLAYER_DATA =
            CapabilityManager.get(new CapabilityToken<>() {});

    private MobCapabilities() {}

    @SubscribeEvent
    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.register(IMobPlayerData.class);
    }
}
