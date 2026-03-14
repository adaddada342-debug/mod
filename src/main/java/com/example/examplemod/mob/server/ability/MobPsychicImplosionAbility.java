package com.example.examplemod.mob.server.ability;

import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.entity.MobDebrisEntity;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class MobPsychicImplosionAbility {

    private static final int MAX_LIVING_AFFECTED = 20;
    private static final int MAX_PROJECTILES_AFFECTED = 20;
    private static final int MAX_DEBRIS_AFFECTED = 24;

    private MobPsychicImplosionAbility() {}

    public static boolean execute(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        if (state.implosionState != null) {
            return false;
        }

        double scale = MobAbilityRouter.getPowerScale(data);
        double range = 5.0D + (scale * 4.0D);
        double radius = 3.5D + (scale * 2.5D);
        HitResult hitResult = player.pick(range, 0.0F, false);
        Vec3 center = hitResult.getLocation();
        long expireTime = player.level().getGameTime() + 28L + Math.round(20.0D * scale);
        state.implosionState = new MobAbilityRouter.ImplosionState(center, radius, expireTime);
        state.implosionState.nextPulseGameTime = player.level().getGameTime();
        MobAudioSyncController.playCue(player, MobAudioCue.PSYCHIC_IMPLOSION);
        return true;
    }

    public static void tick(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        MobAbilityRouter.ImplosionState implosionState = state.implosionState;
        if (implosionState == null) {
            return;
        }

        long gameTime = player.level().getGameTime();
        if (gameTime >= implosionState.expireGameTime) {
            state.implosionState = null;
            return;
        }
        if (gameTime < implosionState.nextPulseGameTime) {
            return;
        }
        implosionState.nextPulseGameTime = gameTime + 2L;

        double scale = MobAbilityRouter.getPowerScale(data);
        double radius = implosionState.radius;
        double radiusSq = radius * radius;
        AABB box = new AABB(implosionState.center, implosionState.center).inflate(radius, radius, radius);
        boolean damagePulse = Math.floorMod(gameTime, 6L) == 0L;

        int livingAffected = 0;
        for (LivingEntity target : player.serverLevel().getEntitiesOfClass(
                LivingEntity.class,
                box,
                target -> target != player && target.isAlive())) {
            if (livingAffected >= MAX_LIVING_AFFECTED) {
                break;
            }
            Vec3 pull = implosionState.center.subtract(target.position());
            double distanceSq = pull.lengthSqr();
            if (distanceSq > radiusSq || distanceSq < 0.0001D) {
                continue;
            }

            Vec3 velocity = pull.normalize().scale(0.16D + (0.12D * scale)).add(0.0D, 0.04D + (0.04D * scale), 0.0D);
            target.setDeltaMovement(clampVelocity(velocity, 0.40D + (0.15D * scale), 0.32D + (0.10D * scale)));
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
            if (damagePulse && distanceSq <= 3.0D) {
                target.invulnerableTime = 0;
                target.hurt(player.damageSources().playerAttack(player), 1.5F + (float) (2.0D * scale));
            }
            livingAffected++;
        }

        int projectileAffected = 0;
        for (Projectile projectile : player.serverLevel().getEntitiesOfClass(
                Projectile.class,
                box,
                projectile -> projectile.isAlive() && projectile.getOwner() != player)) {
            if (projectileAffected >= MAX_PROJECTILES_AFFECTED) {
                break;
            }
            Vec3 pull = implosionState.center.subtract(projectile.position());
            if (pull.lengthSqr() > radiusSq || pull.lengthSqr() < 0.0001D) {
                continue;
            }

            projectile.setDeltaMovement(pull.normalize().scale(0.30D + (0.20D * scale)));
            projectile.hurtMarked = true;
            projectileAffected++;
        }

        int debrisAffected = 0;
        for (MobDebrisEntity debris : player.serverLevel().getEntitiesOfClass(
                MobDebrisEntity.class,
                box,
                debris -> debris.isAlive() && debris.getOwnerUuid() != null && debris.getOwnerUuid().equals(player.getUUID()))) {
            if (debrisAffected >= MAX_DEBRIS_AFFECTED) {
                break;
            }
            Vec3 pull = implosionState.center.subtract(debris.position());
            if (pull.lengthSqr() > radiusSq || pull.lengthSqr() < 0.0001D) {
                continue;
            }

            debris.launch(pull.normalize().scale(0.18D + (0.12D * scale)).add(0.0D, 0.02D, 0.0D));
            debrisAffected++;
        }
    }

    private static Vec3 clampVelocity(Vec3 velocity, double maxHorizontal, double maxVertical) {
        double horizontal = Math.sqrt((velocity.x * velocity.x) + (velocity.z * velocity.z));
        double x = velocity.x;
        double z = velocity.z;
        if (horizontal > maxHorizontal && horizontal > 0.0001D) {
            double scale = maxHorizontal / horizontal;
            x *= scale;
            z *= scale;
        }
        return new Vec3(x, Math.max(-maxVertical, Math.min(maxVertical, velocity.y)), z);
    }
}