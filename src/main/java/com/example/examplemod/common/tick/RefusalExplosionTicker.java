package com.example.examplemod.common.tick;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.combat.DeathRefusalHandler;
import com.example.examplemod.entity.vfx.DeathRefusalVfxEntity;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RefusalExplosionTicker {

    private static final String TAG_LOOK_LOCK = "death_refusal_look_lock";
    private static final String TAG_IMPLODE_BOOM = "death_refusal_implode_boom";
    private static final String SUB_1 = "dr_sub_1";
    private static final String SUB_2 = "dr_sub_2";

    private RefusalExplosionTicker() {}

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (!(player.level() instanceof ServerLevel level)) return;

        int lookLock = player.getPersistentData().getInt(TAG_LOOK_LOCK);
        if (lookLock > 0) {
            lookLock--;
            if (lookLock == 0) {
                ModNetworking.sendForceLook(player, false, 0f, 0f);
                player.getPersistentData().remove(TAG_LOOK_LOCK);
            } else {
                player.getPersistentData().putInt(TAG_LOOK_LOCK, lookLock);
            }
        }

        int delay = DeathRefusalHandler.getDelay(player);
        if (delay > 0) {
            delay--;

            int t = DeathRefusalHandler.EXPLOSION_DELAY - delay;
            fireSubtitleOnce(player, t, 4, SUB_1, "No.", 1, 20);
            fireSubtitleOnce(player, t, 14, SUB_2, "I refuse.", 1, 35);

            if (delay <= 0) {
                DeathRefusalHandler.setDelay(player, 0);
                player.getPersistentData().putInt(TAG_IMPLODE_BOOM, DeathRefusalHandler.IMPLODE_TO_BOOM);
            } else {
                DeathRefusalHandler.setDelay(player, delay);
            }
            return;
        }

        int boom = player.getPersistentData().getInt(TAG_IMPLODE_BOOM);
        if (boom > 0) {
            boom--;

            if (boom == 0) {
                player.getPersistentData().remove(TAG_IMPLODE_BOOM);
                clearSubtitleFlags(player);

                ModNetworking.sendForceLook(player, false, 0f, 0f);
                player.getPersistentData().remove(TAG_LOOK_LOCK);

                DeathRefusalHandler.triggerExplosion(player);
                startShockwaveVfxEntity(player);
                ModNetworking.sendImpactFxToTracking(level, player.position(), 1.35f, 12, 6);
                stabilizeVfxEntity(player);
            } else {
                player.getPersistentData().putInt(TAG_IMPLODE_BOOM, boom);
            }
            return;
        }

        int after = DeathRefusalHandler.getAfter(player);
        if (after > 0) {
            after--;
            DeathRefusalHandler.setAfter(player, after);

            if (after == 0) {
                clearSubtitleFlags(player);
            }
        }
    }

    private static void fireSubtitleOnce(ServerPlayer player, int t, int atTick,
                                         String flagKey, String text, int ticksPerChar, int durationTicks) {
        if (t != atTick) return;
        if (player.getPersistentData().getBoolean(flagKey)) return;

        player.getPersistentData().putBoolean(flagKey, true);
        ModNetworking.sendCinematicSubtitle(player, text, ticksPerChar, durationTicks);
    }

    private static void clearSubtitleFlags(ServerPlayer player) {
        player.getPersistentData().remove(SUB_1);
        player.getPersistentData().remove(SUB_2);
    }

    private static void stabilizeVfxEntity(ServerPlayer player) {
        DeathRefusalVfxEntity vfx = DeathRefusalHandler.getVfxEntity(player);
        if (vfx != null) {
            vfx.stabilize();
        } else {
            DeathRefusalHandler.clearVfxId(player);
        }
    }

    private static void startShockwaveVfxEntity(ServerPlayer player) {
        DeathRefusalVfxEntity vfx = DeathRefusalHandler.getVfxEntity(player);
        if (vfx != null) {
            vfx.startShockwave();
        } else {
            DeathRefusalHandler.clearVfxId(player);
        }
    }
}
