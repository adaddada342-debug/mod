package com.example.examplemod.common.chara;

import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.combat.DeathRefusalHandler;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class CharaAbsoluteMode {

    public static final String TAG_ABSOLUTE_TICKS = "det_chara_absolute_ticks";
    public static final String TAG_RESET_PULSE_CD = "det_chara_reset_pulse_cd";
    public static final int DEFAULT_TICKS = 20 * 120;

    private CharaAbsoluteMode() {}

    public static boolean isActive(ServerPlayer player) {
        return player != null && player.getPersistentData().getInt(TAG_ABSOLUTE_TICKS) > 0;
    }

    public static int getTicks(ServerPlayer player) {
        return player == null ? 0 : Math.max(0, player.getPersistentData().getInt(TAG_ABSOLUTE_TICKS));
    }

    public static void start(ServerPlayer player) {
        if (player == null || !PlayerCharacterState.isChara(player)) return;
        player.getPersistentData().putInt(TAG_ABSOLUTE_TICKS, DEFAULT_TICKS);
        CharaStyleHandler.setStyle(player, CharaStyleHandler.MAX_STYLE, "ABSOLUTE");
        ModNetworking.sendCharacterState(player, false);
        ModNetworking.sendCharaDetermination(player, CharaStyleHandler.MAX_STYLE, "ABSOLUTE");
    }

    public static void stop(ServerPlayer player) {
        if (player == null) return;
        CompoundTag data = player.getPersistentData();
        data.remove(TAG_ABSOLUTE_TICKS);
        data.remove(TAG_RESET_PULSE_CD);
        DeathRefusalHandler.setUlt(player, 0);
        ModNetworking.sendCharacterState(player, false);
        CharaStyleHandler.sync(player, "");
    }

    public static void tick(ServerPlayer player) {
        if (player == null || !PlayerCharacterState.isChara(player)) return;
        CompoundTag data = player.getPersistentData();
        int ticks = data.getInt(TAG_ABSOLUTE_TICKS);
        if (ticks <= 0) return;

        applyBuffs(player);
        applyLocalTimeSlow(player);

        int pulseCd = data.getInt(TAG_RESET_PULSE_CD);
        if (pulseCd > 0) {
            data.putInt(TAG_RESET_PULSE_CD, pulseCd - 1);
        } else {
            if (tryResetPulse(player, 0.35f)) {
                data.putInt(TAG_RESET_PULSE_CD, 45);
            } else {
                data.putInt(TAG_RESET_PULSE_CD, 12);
            }
        }

        ticks--;
        if (ticks <= 0) {
            stop(player);
            DeathRefusalHandler.applyAftermath(player);
            CharaDialogueHandler.trySpeak(player, CharaDialogueTrigger.DEATH_REFUSAL_AFTERMATH, true);
        } else {
            data.putInt(TAG_ABSOLUTE_TICKS, ticks);
            if ((ticks % 20) == 0) {
                ModNetworking.sendCharacterState(player, false);
                CharaStyleHandler.sync(player, "");
            }
        }
    }

    public static void applyBuffs(ServerPlayer player) {
        player.invulnerableTime = Math.max(player.invulnerableTime, 10);
        player.setRemainingFireTicks(0);
        player.fallDistance = 0.0f;
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 30, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, 5, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 3, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 30, 0, false, false));
    }

    private static void applyLocalTimeSlow(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        AABB area = player.getBoundingBox().inflate(12.0D);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, e -> e.isAlive() && e != player)) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 12, 2, false, false));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 12, 1, false, false));
            target.setDeltaMovement(target.getDeltaMovement().scale(0.72D));
            target.hurtMarked = true;
        }
        for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, area, e -> e.isAlive())) {
            projectile.setDeltaMovement(projectile.getDeltaMovement().scale(0.62D));
            projectile.hurtMarked = true;
        }
    }

    private static boolean tryResetPulse(ServerPlayer player, float scale) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        Vec3 center = player.position().add(0, player.getBbHeight() * 0.5, 0);
        AABB area = player.getBoundingBox().inflate(7.0D);
        boolean hit = false;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, e -> e.isAlive() && e != player)) {
            Vec3 away = target.position().subtract(player.position());
            if (away.lengthSqr() < 0.001D) away = player.getLookAngle();
            away = away.normalize();
            target.hurt(level.damageSources().playerAttack(player), 5.0F + 10.0F * scale);
            target.push(away.x * (0.7D + scale), 0.25D + scale * 0.4D, away.z * (0.7D + scale));
            hit = true;
        }
        if (hit) {
            CharaExplosionService.sendVfx(level, center, com.example.examplemod.network.CharaExplosionS2CPacket.Kind.GENERIC_TEST, 5.5f, 0.42f, 65);
        }
        return hit;
    }
}
