package com.example.examplemod.mob.server;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.server.ability.MobAbilityRouter;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import com.example.examplemod.mob.server.debris.MobDebrisController;
import com.example.examplemod.mob.server.macro.MobMacroChunkController;
import com.example.examplemod.mob.server.transform.MobTransformationController;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MobPlayerTicker {

    private MobPlayerTicker() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (event.player.level().isClientSide) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player)) {
            return;
        }

        MobStateAccess.get(player).ifPresent(data -> tickActivePlayer(player, data));
    }

    private static void tickActivePlayer(ServerPlayer player, IMobPlayerData data) {
        MobSurvivalProgressionService.tick(player, data);

        if (!data.isMobActive()) {
            MobTransformationController.cleanupForOwner(player);
            MobAbilityRouter.cleanupForOwner(player);
            MobDebrisController.cleanupForOwner(player);
            MobMacroChunkController.cleanupForOwner(player);
            MobExtractionPressureService.cleanupForOwner(player);
            return;
        }

        MobTransformationController.tick(player, data);
        MobExtractionPressureService.tick(player, data, MobTransformationController.getQuestionPhase(player));
        MobPsychicFieldService.tick(player, data);
        MobPresenceService.tick(player, data);
        MobDebrisController.tickOwner(player, data);
        MobMacroChunkController.tickOwner(player, data);
        MobAbilityRouter.tick(player, data);
        MobAudioSyncController.tick(player, data);
    }
}