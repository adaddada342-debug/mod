package com.example.examplemod.mob.server.ability;

import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.fx.MobCinematicEvent;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import com.example.examplemod.mob.server.debris.MobDebrisController;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MobRepulsionWaveAbility {

    private static final int MAX_LIVING_AFFECTED = 24;
    private static final int MAX_PROJECTILES_AFFECTED = 20;
    private static final int MAX_ITEMS_AFFECTED = 24;

    private MobRepulsionWaveAbility() {}

    public static boolean execute(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        if (state.repulsionState != null) {
            state.setActionFeedback("Pressure is already coiling for release.");
            return false;
        }

        double scale = MobAbilityRouter.getPowerScale(data);
        if (!hasRepulsionTargets(player, scale) && MobDebrisController.getOwnedDebrisCount(player) <= 0) {
            return false;
        }

        MobAbilityRouter.RepulsionState repulsionState = new MobAbilityRouter.RepulsionState(scale);
        repulsionState.releaseGameTime = player.level().getGameTime() + 4L;
        state.repulsionState = repulsionState;
        state.setActionFeedback("Pressure coils outward around you.");
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.REPULSION_CHARGE, 0.68F + (float) (scale * 0.24D));
        return true;
    }

    public static void tick(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        MobAbilityRouter.RepulsionState repulsionState = state.repulsionState;
        if (repulsionState == null) {
            return;
        }
        if (player.level().getGameTime() < repulsionState.releaseGameTime) {
            return;
        }

        releaseWave(player, repulsionState.scale, state);
        state.repulsionState = null;
    }

    private static void releaseWave(ServerPlayer player, double scale, MobAbilityRouter.OwnerState state) {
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

        int itemsAffected = 0;
        for (ItemEntity item : player.serverLevel().getEntitiesOfClass(
                ItemEntity.class,
                box,
                item -> item.isAlive())) {
            if (itemsAffected >= MAX_ITEMS_AFFECTED) {
                break;
            }
            Vec3 away = item.position().subtract(origin);
            if (away.lengthSqr() > radiusSq || away.lengthSqr() < 0.0001D) {
                continue;
            }

            Vec3 push = away.normalize().scale(0.45D + (0.35D * scale)).add(0.0D, 0.18D, 0.0D);
            item.setDeltaMovement(push);
            item.hurtMarked = true;
            itemsAffected++;
        }

        int ownedDebris = MobDebrisController.getOwnedDebrisCount(player);
        MobDebrisController.launchOwnedDebris(player, player.getLookAngle(), 0.70D + (0.45D * scale));
        boolean executed = affected > 0 || projectilesAffected > 0 || itemsAffected > 0 || ownedDebris > 0;
        if (executed) {
            player.displayClientMessage(Component.literal(ownedDebris > 0
                    ? "Repulsion detonates and hurls everything loose away from you."
                    : "Repulsion detonates in a violent pressure wave."), true);
            MobAudioSyncController.playCue(player, MobAudioCue.PSYCHIC_SHOCKWAVE);
            ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.REPULSION_RELEASE, 0.82F + (float) (scale * 0.22D));
            ModNetworking.sendImpactFxToTracking(player.serverLevel(), origin, 0.82F + (float) (scale * 0.35D), 6, 1);
        }
    }

    private static boolean hasRepulsionTargets(ServerPlayer player, double scale) {
        double radius = 4.5D + (scale * 4.0D);
        AABB box = player.getBoundingBox().inflate(radius, 2.5D, radius);
        return !player.serverLevel().getEntitiesOfClass(LivingEntity.class, box, target -> target != player && target.isAlive()).isEmpty()
                || !player.serverLevel().getEntitiesOfClass(Projectile.class, box, projectile -> projectile.isAlive() && projectile.getOwner() != player).isEmpty()
                || !player.serverLevel().getEntitiesOfClass(ItemEntity.class, box, ItemEntity::isAlive).isEmpty();
    }
}