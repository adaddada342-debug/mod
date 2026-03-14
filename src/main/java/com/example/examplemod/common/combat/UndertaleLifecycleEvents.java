package com.example.examplemod.common.combat;

import com.example.examplemod.Determinant;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class UndertaleLifecycleEvents {

    private UndertaleLifecycleEvents() {}

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!(event.getOriginal() instanceof ServerPlayer original)) return;
        if (!(event.getEntity() instanceof ServerPlayer clone)) return;

        UndertaleRuntimeCleanup.copyPersistentProgress(original, clone);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        UndertaleRuntimeCleanup.cleanupRuntime(player, true, true);
        UndertaleRuntimeCleanup.reapplyProgression(player);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        UndertaleRuntimeCleanup.cleanupRuntime(player, true, true);
        UndertaleRuntimeCleanup.reapplyProgression(player);
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        UndertaleRuntimeCleanup.cleanupRuntime(player, true, true);
        UndertaleRuntimeCleanup.reapplyProgression(player);
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        UndertaleRuntimeCleanup.cleanupRuntime(player, true, false);
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            UndertaleRuntimeCleanup.cleanupRuntime(player, true, false);
        }
    }
}
