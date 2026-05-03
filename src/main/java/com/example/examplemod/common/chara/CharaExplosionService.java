package com.example.examplemod.common.chara;

import com.example.examplemod.network.CharaExplosionS2CPacket;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

public final class CharaExplosionService {

    private static final int MAX_BLOCKS_DESTROYED = 240;
    private static final double TRACKING_DISTANCE = 192.0D;

    private CharaExplosionService() {}

    public static void fireDeathRefusal(ServerLevel level, ServerPlayer owner) {
        Vec3 center = owner.position().add(0.0D, owner.getBbHeight() * 0.45D, 0.0D);
        applyExplosionGameplay(level, owner, center, 34.0f, 90.0f, 3.2f, true);
        sendVfx(level, center, CharaExplosionS2CPacket.Kind.DEATH_REFUSAL, 160.0f, 34.0f, 2.4f, 10, 56, 150);
        ModNetworking.sendImpactFxToTracking(level, center, 2.2f, 26, 3);
        level.playSound(null, center.x, center.y, center.z, SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 2.0f, 0.45f);
        level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3.2f, 0.62f);
        CharaDialogueHandler.trySpeak(owner, CharaDialogueTrigger.DEATH_REFUSAL_BOOM, true);
    }

    public static void fireGenericTest(ServerLevel level, ServerPlayer owner, Vec3 center, float radius) {
        float safeRadius = Mth.clamp(radius, 96.0f, 160.0f);
        sendVfx(level, center, CharaExplosionS2CPacket.Kind.GENERIC_TEST, safeRadius, 0.0f, 1.2f, 10, 56, 140);
        ModNetworking.sendImpactFxToTracking(level, center, 1.0f, 12, 2);
        if (owner != null) {
            CharaDialogueHandler.trySpeak(owner, CharaDialogueTrigger.DEV_DEBUG, true);
        }
    }

    public static void fireVoidLine(ServerLevel level, ServerPlayer owner, Vec3 center, float radius, float damage) {
        applyExplosionGameplay(level, owner, center, Mth.clamp(radius, 4.0f, 24.0f), damage, 1.5f, false);
        sendVfx(level, center, CharaExplosionS2CPacket.Kind.VOID_LINE, Math.max(radius * 2.4f, 64.0f), Mth.clamp(radius, 4.0f, 24.0f), 1.35f, 8, 34, 100);
        ModNetworking.sendImpactFxToTracking(level, center, 1.35f, 14, 2);
        CharaDialogueHandler.trySpeak(owner, CharaDialogueTrigger.VOID_LINE_DETONATE);
    }

    public static void sendSpecialHellVfx(ServerLevel level, Vec3 center) {
        sendVfx(level, center, CharaExplosionS2CPacket.Kind.SPECIAL_HELL, 96.0f, 18.0f, 1.75f, 10, 50, 130);
        ModNetworking.sendImpactFxToTracking(level, center, 1.75f, 18, 2);
    }

    public static void sendVfx(ServerLevel level, Vec3 center, CharaExplosionS2CPacket.Kind kind,
                               float visualRadius, float gameplayRadius, float intensity,
                               int prechargeTicks, int detonationTick, int durationTicks) {
        if (level == null || center == null || kind == null) return;
        float safeVisual = Mth.clamp(visualRadius, 1.0f, 240.0f);
        float safeGameplay = Mth.clamp(gameplayRadius, 0.0f, 64.0f);
        float safeIntensity = Mth.clamp(intensity, 0.05f, 4.0f);
        int safeDuration = Mth.clamp(durationTicks, 20, 200);
        long seed = level.random.nextLong();
        CharaExplosionS2CPacket packet = new CharaExplosionS2CPacket(
                kind, center.x, center.y, center.z, safeVisual, safeGameplay, safeIntensity,
                Mth.clamp(prechargeTicks, 0, 80), Mth.clamp(detonationTick, 8, 160), safeDuration, seed
        );
        double maxSqr = TRACKING_DISTANCE * TRACKING_DISTANCE;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(center) <= maxSqr) {
                ModNetworking.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
            }
        }
    }

    private static void applyExplosionGameplay(ServerLevel level, ServerPlayer owner, Vec3 center,
                                               float radius, float maxDamage, float knockback,
                                               boolean destroyBlocks) {
        if (level == null || owner == null || center == null) return;
        float safeRadius = Mth.clamp(radius, 1.0f, 40.0f);
        AABB area = new AABB(
                center.x - safeRadius, center.y - safeRadius, center.z - safeRadius,
                center.x + safeRadius, center.y + safeRadius, center.z + safeRadius
        );
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, e -> e.isAlive() && e != owner)) {
            double distance = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D).distanceTo(center);
            if (distance > safeRadius) continue;
            double falloff = 1.0D - (distance / safeRadius);
            float damage = (float) (maxDamage * (0.35D + falloff * 0.65D));
            target.hurt(level.damageSources().playerAttack(owner), damage);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 45, 2, false, true));

            Vec3 away = target.position().subtract(center);
            if (away.lengthSqr() < 0.0001D) away = owner.getLookAngle();
            away = away.normalize();
            double push = knockback * (0.35D + falloff);
            target.push(away.x * push, 0.45D + push * 0.18D, away.z * push);
            target.hurtMarked = true;
        }

        if (destroyBlocks) {
            destroyBlocks(level, center, safeRadius);
        }
    }

    private static void destroyBlocks(ServerLevel level, Vec3 center, float radius) {
        int destroyed = 0;
        int r = Mth.ceil(Math.min(radius, 12.0f));
        BlockPos origin = BlockPos.containing(center);
        for (int y = -r / 2; y <= r / 2 && destroyed < MAX_BLOCKS_DESTROYED; y++) {
            for (int x = -r; x <= r && destroyed < MAX_BLOCKS_DESTROYED; x++) {
                for (int z = -r; z <= r && destroyed < MAX_BLOCKS_DESTROYED; z++) {
                    if (level.random.nextFloat() > 0.34f) continue;
                    BlockPos pos = origin.offset(x, y, z);
                    if (pos.distSqr(origin) > radius * radius) continue;
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()) continue;
                    if (state.getDestroySpeed(level, pos) < 0.0f) continue;
                    level.destroyBlock(pos, false);
                    destroyed++;
                }
            }
        }
    }
}
