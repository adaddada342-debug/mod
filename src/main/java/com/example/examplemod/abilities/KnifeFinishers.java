package com.example.examplemod.abilities;

import com.example.examplemod.events.RealKnifeKillTracker;
import com.example.examplemod.network.ImpactFXS2CPacket;
import com.example.examplemod.network.KnifeSlashComboS2CPacket;
import com.example.examplemod.network.ModNetworking;
import com.example.examplemod.network.RealKnifeKillsS2CPacket;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.List;

public final class KnifeFinishers {

    private KnifeFinishers() {}

    public static boolean tryExecute(ServerLevel level, ServerPlayer player, LivingEntity target, int lv) {
        FinisherType type = FinisherResolver.resolve(player, target, lv);
        if (type == null) return false;

        switch (type) {
            case EXECUTION -> doExecution(level, player, target);
            case CLEAVE -> doCleave(level, player);
            case AERIAL -> doAerial(level, player);
        }

        // reuse your existing "big slash" combo VFX packet
        ModNetworking.CHANNEL.send(
                PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
                new KnifeSlashComboS2CPacket(4)
        );


        return true;
    }

    private static void doExecution(ServerLevel level, ServerPlayer player, LivingEntity target) {
        if (target == null || !target.isAlive()) return;

        // impact frames BEFORE damage
        sendImpact(player, 1.35f, 6, 3);

        Vec3 p = target.position().add(0, target.getBbHeight() * 0.6, 0);
        level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 40, 0.25, 0.25, 0.25, 0.35);
        level.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 20, 0.20, 0.20, 0.20, 0.02);


        // small lunge
        Vec3 look = player.getLookAngle().normalize();
        player.push(look.x * 0.45, 0.0, look.z * 0.45);
        player.hurtMarked = true;

        DamageSource src = level.damageSources().playerAttack(player);

        int streak = getStreak(player);
        // Guarantee lethal: we already decided it's "killable next strike".
// Use a big hit so armor/resistance doesn't accidentally stop the finisher.
        float damage = Math.max(target.getHealth() + target.getAbsorptionAmount() + 5.0f, 60.0f);
        target.hurt(src, damage);


        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.2f, 0.85f);

        setStreak(player, 0);
    }

    private static void doCleave(ServerLevel level, ServerPlayer player) {
        sendImpact(player, 1.05f, 7, 2);

        Vec3 p = player.position().add(0, 1.0, 0);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 35, 0.8, 0.4, 0.8, 0.25);



        DamageSource src = level.damageSources().playerAttack(player);

        int streak = getStreak(player);
        float damage = (10.0f + streak * 0.45f) * 1.6f;

        Vec3 eye = player.getEyePosition();
        Vec3 forward = player.getLookAngle().normalize();

        AABB box = player.getBoundingBox().inflate(4.0, 2.0, 4.0);
        List<LivingEntity> hits = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && e != player);

        for (LivingEntity e : hits) {
            Vec3 to = e.getEyePosition().subtract(eye);
            double dist = to.length();
            if (dist < 0.001) continue;

            Vec3 dir = to.scale(1.0 / dist);
            double dot = dir.dot(forward);

            // cone in front
            if (dot < 0.15) continue;

            e.hurt(src, damage);
            e.push(forward.x * 0.7, 0.18, forward.z * 0.7);
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2f, 1.1f);

        setStreak(player, Math.max(0, streak / 2));
    }

    private static void doAerial(ServerLevel level, ServerPlayer player) {
        sendImpact(player, 1.65f, 10, 4);

        Vec3 p = player.position();
        level.sendParticles(ParticleTypes.EXPLOSION, p.x, p.y + 0.1, p.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.CLOUD, p.x, p.y + 0.1, p.z, 55, 1.2, 0.2, 1.2, 0.03);
        level.sendParticles(ParticleTypes.CRIT, p.x, p.y + 0.8, p.z, 45, 0.9, 0.4, 0.9, 0.28);


        player.setDeltaMovement(0.0, -2.4, 0.0);
        player.hurtMarked = true;

        DamageSource src = level.damageSources().playerAttack(player);

        int streak = getStreak(player);
        float damage = (11.0f + streak * 0.50f) * 2.0f;

        AABB box = player.getBoundingBox().inflate(4.25, 2.0, 4.25);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && e != player)) {
            e.hurt(src, damage);
            e.push(0.0, 1.15, 0.0);
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.9f, 1.45f);

        setStreak(player, Math.max(0, streak - 10));
    }

    private static void sendImpact(ServerPlayer player, float strength, int shakeTicks, int flashTicks) {
        ModNetworking.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> player),
                new ImpactFXS2CPacket(strength, shakeTicks, flashTicks)
        );
    }

    private static int getStreak(ServerPlayer player) {
        return player.getPersistentData().getInt(RealKnifeKillTracker.TAG_STREAK);
    }

    private static void setStreak(ServerPlayer player, int value) {
        player.getPersistentData().putInt(RealKnifeKillTracker.TAG_STREAK, value);

        ModNetworking.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> player),
                new RealKnifeKillsS2CPacket(value)
        );

        if (value == 0) {
            player.getPersistentData().putLong(RealKnifeKillTracker.TAG_LAST_KILL_TICK, 0L);
        }
    }
}
