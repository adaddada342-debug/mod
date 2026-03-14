package com.example.examplemod.common.combat;

import com.example.examplemod.Determinant;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class LoveGainHandler {

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) return;

        // Who killed this entity?
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            // Don’t award XP for suicide / killing yourself
            if (event.getEntity() == player) return;

            // 1 XP per kill. You can make this depend on mob type later.
            PlayerLVHandler.addKillXP(player, 1);
        }
    }
}
