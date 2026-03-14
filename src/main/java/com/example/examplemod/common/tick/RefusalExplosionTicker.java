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

    // One-shot subtitle flags
    private static final String SUB_1 = "dr_sub_1";
    private static final String SUB_2 = "dr_sub_2";

    private RefusalExplosionTicker() {}

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (!(player.level() instanceof ServerLevel level)) return;

        // ===== Look lock countdown (prevents softlock) =====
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

        // ===== Refusal delay phase =====
        int delay = DeathRefusalHandler.getDelay(player);
        if (delay > 0) {
            delay--;

            int t = DeathRefusalHandler.EXPLOSION_DELAY - delay;

            // Shorter, refusal-only subtitles (NOT Special Hell)
            // Tune these timings freely; these are tight and match a shorter cutscene.
            fireSubtitleOnce(player, t, 4,  SUB_1, "No.", 1, 20);
            fireSubtitleOnce(player, t, 14, SUB_2, "I refuse.", 1, 35);

            // If you want the cutscene to be shorter than before, also reduce EXPLOSION_DELAY
            // in DeathRefusalHandler, but this works even if you don’t.

            if (delay <= 0) {
                DeathRefusalHandler.setDelay(player, 0);

                // Start boom countdown (implosion -> boom)
                player.getPersistentData().putInt("death_refusal_implode_boom", DeathRefusalHandler.IMPLODE_TO_BOOM);

            } else {
                DeathRefusalHandler.setDelay(player, delay);
            }
            return;
        }

        // ===== Boom countdown phase =====
        int boom = player.getPersistentData().getInt("death_refusal_implode_boom");
        if (boom > 0) {
            boom--;

            if (boom == 0) {
                player.getPersistentData().remove("death_refusal_implode_boom");

                // Clear subtitle flags so next refusal shows them again
                clearSubtitleFlags(player);

                // Unlock camera immediately at the boom (cuts the post-subtitle dead time)
                ModNetworking.sendForceLook(player, false, 0f, 0f);
                player.getPersistentData().remove(TAG_LOOK_LOCK);

                // Your real explosion logic (sphere + beam etc.)
                DeathRefusalHandler.triggerExplosion(player);

                // Start spotlight shockwave
                startShockwaveVfxEntity(player);

                // Impact frame synced
                ModNetworking.sendImpactFxToTracking(level, player.position(), 1.35f, 12, 6);

                // NOW stabilize/shrink the core VFX entity (after the big moment)
                // This prevents the sphere/beam being tiny during the actual explosion.
                stabilizeVfxEntity(player);

            } else {
                player.getPersistentData().putInt("death_refusal_implode_boom", boom);
            }
            return;
        }

        // ===== After phase (unchanged) =====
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

    private static void triggerSecondExplosionIfReady(ServerPlayer player, ServerLevel level) {
        int id = DeathRefusalHandler.getVfxId(player);
        if (id <= 0) return;

        var e = player.level().getEntity(id);
        if (!(e instanceof DeathRefusalVfxEntity vfx)) return;

        if (vfx.consumeReadyForSecondBoom()) {
            vfx.startShockwave();
            ModNetworking.sendImpactFxToTracking(level, player.position(), 1.6f, 14, 7);

            // Optional: if your second explosion should do the actual damage:
            // DeathRefusalHandler.triggerExplosion(player);
        }
    }


    private static void stabilizeVfxEntity(ServerPlayer player) {
        int id = DeathRefusalHandler.getVfxId(player);
        if (id <= 0) return;

        var e = player.level().getEntity(id);
        if (e instanceof DeathRefusalVfxEntity vfx) {
            vfx.stabilize();
        } else {
            DeathRefusalHandler.clearVfxId(player);
        }
    }

    private static void startShockwaveVfxEntity(ServerPlayer player) {
        int id = DeathRefusalHandler.getVfxId(player);
        if (id <= 0) return;

        var e = player.level().getEntity(id);
        if (e instanceof DeathRefusalVfxEntity vfx) {
            vfx.startShockwave();
        } else {
            DeathRefusalHandler.clearVfxId(player);
        }
    }
}
