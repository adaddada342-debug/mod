package com.example.examplemod.common.tick;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.combat.DeathRefusalHandler;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RefusalExplosionTicker {

    private static final String TAG_LOOK_LOCK = "death_refusal_look_lock";

    private RefusalExplosionTicker() {}

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (!(player.level() instanceof ServerLevel level)) return;

        tickLookLock(player);
        tickDeathRefusalSequence(level, player);
        tickAftermath(player);
    }

    private static void tickLookLock(ServerPlayer player) {
        int lookLock = player.getPersistentData().getInt(TAG_LOOK_LOCK);
        if (lookLock <= 0) return;
        lookLock--;
        if (lookLock == 0) {
            ModNetworking.sendForceLook(player, false, 0f, 0f);
            player.getPersistentData().remove(TAG_LOOK_LOCK);
        } else {
            player.getPersistentData().putInt(TAG_LOOK_LOCK, lookLock);
        }
    }

    private static void tickDeathRefusalSequence(ServerLevel level, ServerPlayer player) {
        if (!DeathRefusalHandler.isSequenceActive(player)) return;

        int t = DeathRefusalHandler.getSequenceTick(player);
        player.setDeltaMovement(0.0D, 0.0D, 0.0D);
        player.hurtMarked = true;
        player.fallDistance = 0.0f;
        player.invulnerableTime = Math.max(player.invulnerableTime, 20);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 8, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 8, 0, false, false));

        if (t == DeathRefusalHandler.CINEMATIC_START_TICK) {
            DeathRefusalHandler.sendCinematicVfx(player);
        } else if (t == DeathRefusalHandler.MERGE_TICK) {
            float targetHealth = Math.max(player.getHealth(), player.getMaxHealth() * 0.40f);
            player.setHealth(Math.min(player.getMaxHealth(), targetHealth));
        } else if (t == DeathRefusalHandler.GAMEPLAY_DETONATION_TICK) {
            DeathRefusalHandler.applyGameplayDetonation(player);
        } else if (t == DeathRefusalHandler.OVERRIDE_START_TICK) {
            DeathRefusalHandler.startOverride(player);
        } else if (t == 220) {
            ModNetworking.sendCinematicSubtitle(player, "", 1, 0);
        } else if (t >= DeathRefusalHandler.CUTSCENE_DURATION) {
            ModNetworking.sendForceLook(player, false, 0f, 0f);
            ModNetworking.sendCinematicInputLock(player, 0);
            ModNetworking.sendCinematicBars(player, 0);
            ModNetworking.sendCinematicSubtitle(player, "", 1, 0);
            ModNetworking.sendCutscene(player, "", 0);
            DeathRefusalHandler.finishSequence(player);
            return;
        }

        DeathRefusalHandler.setSequenceTick(player, t + 1);
    }

    private static void tickAftermath(ServerPlayer player) {
        int after = DeathRefusalHandler.getAfter(player);
        if (after <= 0) return;
        after--;
        DeathRefusalHandler.setAfter(player, after);
    }

}
