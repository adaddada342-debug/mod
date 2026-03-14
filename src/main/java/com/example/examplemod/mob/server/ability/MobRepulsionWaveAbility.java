package com.example.examplemod.mob.server.ability;

import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import com.example.examplemod.mob.server.debris.MobDebrisController;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MobRepulsionWaveAbility {

    private static final int MAX_LIVING_AFFECTED = 24;
    private static final int MAX_PROJECTILES_AFFECTED = 20;

    private MobRepulsionWaveAbility() {}

    public static boolean execute(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        double scale = MobAbilityRouter.getPowerScale(data);
        double radius = 4.5D + (scale * 4.0D);
        double radiusSq = radius * radius;
        Vec3 origin = player.position().add(0.0D, player.getBbHeight() * 0.45D, 0.0D);
        AABB box = player.getBoundingBox().inflate(radius, 2.5D, radius);

        int affected = 0;
        for (LivingEntity target : player.serverLevel().getEntitiesOfClass(
                LivingEntity.class,
                box,
                target -> target != player && target.isAlive())) {
            if (affected >= MAX_LIVING_AFFECTED) {
                break;
            }
            Vec3 away = target.position().subtract(origin);
            if (away.lengthSqr() > radiusSq || away.lengthSqr() < 0.0001D) {
                continue;
            }

            Vec3 push = away.normalize().scale(0.60D + (0.55D * scale)).add(0.0D, 0.20D + (0.18D * scale), 0.0D);
            target.setDeltaMovement(push);
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
            affected++;
        }

        int projectilesAffected = 0;
        for (Projectile projectile : player.serverLevel().getEntitiesOfClass(
                Projectile.class,
                box,
                projectile -> projectile.isAlive() && projectile.getOwner() != player)) {
            if (projectilesAffected >= MAX_PROJECTILES_AFFECTED) {
                break;
            }
            Vec3 away = projectile.position().subtract(origin);
            if (away.lengthSqr() > radiusSq || away.lengthSqr() < 0.0001D) {
                continue;
            }

            Vec3 push = away.normalize().scale(0.85D + (0.85D * scale)).add(0.0D, 0.08D, 0.0D);
            projectile.setDeltaMovement(push);
            projectile.hurtMarked = true;
            projectilesAffected++;
        }

        MobDebrisController.launchOwnedDebris(player, player.getLookAngle(), 0.70D + (0.45D * scale));
        boolean executed = affected > 0 || projectilesAffected > 0 || MobDebrisController.getOwnedDebrisCount(player) > 0;
        if (executed) {
            MobAudioSyncController.playCue(player, MobAudioCue.PSYCHIC_SHOCKWAVE);
        }
        return executed;
    }
}