package com.example.examplemod.common.combat;

import com.example.examplemod.entity.vfx.DeathRefusalVfxEntity;
import com.example.examplemod.network.ModNetworking;
import com.example.examplemod.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.example.examplemod.Determinant;


@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DeathRefusalHandler {

    private static final String TAG_USED = "death_refusal_used";
    private static final String TAG_DELAY = "death_refusal_delay";
    private static final String TAG_ULT = "death_refusal_ult";
    private static final String TAG_AFTER = "death_refusal_after";
    private static final String TAG_AFTER_APPLIED = "death_refusal_after_applied";
    private static final String TAG_LEAK = "death_refusal_leak_active";
    private static final String TAG_VFX_ID = "death_refusal_vfx_id";

    public static final int EXPLOSION_DELAY = 360;
    public static final int CUTSCENE_DURATION = EXPLOSION_DELAY + 60;
    public static final int MERGE_TICK = 170;

    public static final int ULT_TICKS = 20 * 120;
    public static final int AFTER_TICKS = 20 * 45;
    public static final int IMPLODE_TICK = EXPLOSION_DELAY - 24; // 1.2 seconds before boom
    public static final int IMPLODE_TO_BOOM = 18; // ticks between implosion and explosion


    private DeathRefusalHandler() {}

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        CompoundTag tag = player.getPersistentData();

        if (tag.getBoolean(TAG_USED)) return;
        if (PlayerLVHandler.getLV(player) < 10) return;

        event.setCanceled(true);

        player.setHealth(1.0F);
        player.invulnerableTime = 40;

        tag.putBoolean(TAG_USED, true);
        tag.putInt(TAG_DELAY, EXPLOSION_DELAY);
        tag.putInt(TAG_ULT, 0);
        tag.putInt(TAG_AFTER, 0);
        tag.putBoolean(TAG_AFTER_APPLIED, false);
        tag.putBoolean(TAG_LEAK, true);

        // Spawn VFX entity (server-side, synced)
        DeathRefusalVfxEntity vfx = new DeathRefusalVfxEntity(ModEntities.DEATH_REFUSAL_VFX.get(), player.level());
        vfx.setPos(player.getX(), player.getY() + 0.9, player.getZ());
        player.level().addFreshEntity(vfx);
        tag.putInt(TAG_VFX_ID, vfx.getId());

        // Cutscene locks
        ModNetworking.sendCinematicInputLock(player, CUTSCENE_DURATION);
        ModNetworking.sendForceLook(player, true, player.getYRot(), player.getXRot());
        player.getPersistentData().putInt("death_refusal_look_lock", CUTSCENE_DURATION);
        ModNetworking.sendCinematicBars(player, CUTSCENE_DURATION);
        ModNetworking.sendCutscene(player, "death_refusal", CUTSCENE_DURATION);
        ModNetworking.sendCinematicSubtitle(player, " ", 1, 10);

        // Protection
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, CUTSCENE_DURATION, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, CUTSCENE_DURATION, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false));

        player.getPersistentData().putInt("death_refusal_look_lock", CUTSCENE_DURATION);


        player.level().playSound(null, player.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.0f, 0.6f);
    }

    public static int getVfxId(ServerPlayer p) {
        return p.getPersistentData().getInt(TAG_VFX_ID);
    }

    public static void clearVfxId(ServerPlayer p) {
        p.getPersistentData().remove(TAG_VFX_ID);
    }

    public static boolean isLeakActive(ServerPlayer p) {
        return p.getPersistentData().getBoolean(TAG_LEAK);
    }

    public static void setLeakActive(ServerPlayer p, boolean v) {
        p.getPersistentData().putBoolean(TAG_LEAK, v);
    }

    public static int getDelay(ServerPlayer p) {
        return p.getPersistentData().getInt(TAG_DELAY);
    }

    public static void setDelay(ServerPlayer p, int v) {
        if (v <= 0) p.getPersistentData().remove(TAG_DELAY);
        else p.getPersistentData().putInt(TAG_DELAY, v);
    }

    public static int getUlt(ServerPlayer p) {
        return p.getPersistentData().getInt(TAG_ULT);
    }

    public static void setUlt(ServerPlayer p, int v) {
        if (v <= 0) p.getPersistentData().remove(TAG_ULT);
        else p.getPersistentData().putInt(TAG_ULT, v);
    }

    public static int getAfter(ServerPlayer p) {
        return p.getPersistentData().getInt(TAG_AFTER);
    }

    public static void setAfter(ServerPlayer p, int v) {
        if (v <= 0) p.getPersistentData().remove(TAG_AFTER);
        else p.getPersistentData().putInt(TAG_AFTER, v);
    }

    public static boolean isAfterApplied(ServerPlayer p) {
        return p.getPersistentData().getBoolean(TAG_AFTER_APPLIED);
    }

    public static void markAfterApplied(ServerPlayer p) {
        p.getPersistentData().putBoolean(TAG_AFTER_APPLIED, true);
    }

    public static void triggerExplosion(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;

        level.explode(player, player.getX(), player.getY(), player.getZ(), 16f,
                net.minecraft.world.level.Level.ExplosionInteraction.TNT);

        setUlt(player, ULT_TICKS);

        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, ULT_TICKS, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, ULT_TICKS, 2, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, ULT_TICKS, 3, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ULT_TICKS, 2, false, false));
    }

    public static void applyAftermath(ServerPlayer player) {
        if (isAfterApplied(player)) return;

        markAfterApplied(player);
        setAfter(player, AFTER_TICKS);

        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, AFTER_TICKS, 2, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, AFTER_TICKS, 1, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, AFTER_TICKS, 1, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.HUNGER, AFTER_TICKS, 1, false, true));

        player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 20, 0, false, true));
    }
}
