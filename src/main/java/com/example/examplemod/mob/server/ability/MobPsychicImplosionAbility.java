package com.example.examplemod.mob.server.ability;

import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.entity.MobDebrisEntity;
import com.example.examplemod.mob.fx.MobCinematicEvent;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import com.example.examplemod.mob.server.debris.MobDebrisController;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class MobPsychicImplosionAbility {

    private static final int MAX_LIVING_AFFECTED = 20;
    private static final int MAX_PROJECTILES_AFFECTED = 20;
    private static final int MAX_DEBRIS_AFFECTED = 24;
    private static final int MAX_ITEMS_AFFECTED = 20;

    private MobPsychicImplosionAbility() {}

    public static boolean execute(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        if (state.implosionState != null) {
            state.setActionFeedback("A pressure knot is already active.");
            return false;
        }

        double scale = MobAbilityRouter.getPowerScale(data);
        double range = 5.0D + (scale * 4.0D);
        double radius = 3.5D + (scale * 2.5D);
        HitResult hitResult = player.pick(range, 0.0F, false);
        Vec3 center = hitResult.getLocation();
        long warmupEnd = player.level().getGameTime() + 6L;
        long expireTime = warmupEnd + 26L + Math.round(20.0D * scale);
        state.implosionState = new MobAbilityRouter.ImplosionState(center, radius, warmupEnd, expireTime);
        state.implosionState.nextPulseGameTime = warmupEnd;
        state.setActionFeedback("Space buckles into a dense pressure knot.");
        MobAudioSyncController.playCue(player, MobAudioCue.PSYCHIC_IMPLOSION);
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.IMPLOSION_START, 0.78F + (float) (scale * 0.18D));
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

        double scale = MobAbilityRouter.getPowerScale(data);
        if (gameTime < implosionState.warmupEndGameTime) {
            tickWarmup(player, implosionState, scale);
            return;
        }

        long remaining = implosionState.expireGameTime - gameTime;
        if (!implosionState.climaxTriggered && remaining <= 5L) {
            implosionState.climaxTriggered = true;
            triggerClimax(player, implosionState, scale);
        }
        if (gameTime < implosionState.nextPulseGameTime) {
            return;
        }
        implosionState.nextPulseGameTime = gameTime + 2L;

        double radius = implosionState.radius;
        double radiusSq = radius * radius;
        AABB box = new AABB(implosionState.center, implosionState.center).inflate(radius, radius, radius);
        boolean damagePulse = Math.floorMod(gameTime, implosionState.climaxTriggered ? 4L : 6L) == 0L;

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

            double phaseScale = implosionState.climaxTriggered ? 1.30D : 1.0D;
            Vec3 velocity = pull.normalize().scale((0.16D + (0.12D * scale)) * phaseScale)
                    .add(0.0D, (0.04D + (0.04D * scale)) * phaseScale, 0.0D);
            target.setDeltaMovement(clampVelocity(velocity, 0.40D + (0.15D * scale * phaseScale), 0.32D + (0.10D * scale * phaseScale)));
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
            if (damagePulse && distanceSq <= (implosionState.climaxTriggered ? 4.0D : 3.0D)) {
                target.invulnerableTime = 0;
                target.hurt(player.damageSources().playerAttack(player), implosionState.climaxTriggered
                        ? 2.2F + (float) (2.2D * scale)
                        : 1.5F + (float) (2.0D * scale));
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

            projectile.setDeltaMovement(pull.normalize().scale((0.30D + (0.20D * scale)) * (implosionState.climaxTriggered ? 1.18D : 1.0D)));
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

        int itemsAffected = 0;
        for (ItemEntity item : player.serverLevel().getEntitiesOfClass(
                ItemEntity.class,
                box,
                item -> item.isAlive())) {
            if (itemsAffected >= MAX_ITEMS_AFFECTED) {
                break;
            }
            Vec3 pull = implosionState.center.subtract(item.position());
            if (pull.lengthSqr() > radiusSq || pull.lengthSqr() < 0.0001D) {
                continue;
            }

            item.setDeltaMovement(clampVelocity(pull.normalize().scale(0.20D + (0.12D * scale)), 0.35D + (0.12D * scale), 0.24D + (0.08D * scale)));
            item.hurtMarked = true;
            itemsAffected++;
        }
    }

    private static void tickWarmup(ServerPlayer player, MobAbilityRouter.ImplosionState implosionState, double scale) {
        double radius = implosionState.radius * 0.82D;
        double radiusSq = radius * radius;
        AABB box = new AABB(implosionState.center, implosionState.center).inflate(radius, radius, radius);
        for (LivingEntity target : player.serverLevel().getEntitiesOfClass(
                LivingEntity.class,
                box,
                target -> target != player && target.isAlive())) {
            Vec3 pull = implosionState.center.subtract(target.position());
            if (pull.lengthSqr() > radiusSq || pull.lengthSqr() < 0.0001D) {
                continue;
            }
            Vec3 damped = target.getDeltaMovement().scale(0.25D).add(pull.normalize().scale(0.05D + (0.03D * scale)));
            target.setDeltaMovement(damped);
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
        }
    }

    private static void triggerClimax(ServerPlayer player, MobAbilityRouter.ImplosionState implosionState, double scale) {
        Vec3 center = implosionState.center;
        BlockState fragment = resolveFragmentState(player, center);
        MobDebrisController.spawnImpactFragments(
                player,
                center,
                new Vec3(0.0D, -1.0D, 0.0D),
                fragment,
                fragment,
                fragment,
                3,
                0.35D,
                0.16D + (0.04D * scale),
                0.0F,
                16
        );
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.IMPLOSION_CLIMAX, 0.92F + (float) (scale * 0.18D));
        ModNetworking.sendImpactFxToTracking(player.serverLevel(), center, 0.72F + (float) (scale * 0.24D), 6, 1);
    }

    private static BlockState resolveFragmentState(ServerPlayer player, Vec3 center) {
        BlockPos pos = BlockPos.containing(center);
        BlockState at = player.level().getBlockState(pos);
        if (!at.isAir()) {
            return at;
        }
        BlockState below = player.level().getBlockState(pos.below());
        if (!below.isAir()) {
            return below;
        }
        return Blocks.STONE.defaultBlockState();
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