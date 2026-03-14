package com.example.examplemod.mob.server.transform;

import com.example.examplemod.Determinant;
import com.example.examplemod.integration.CmdCamUtil;
import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.server.MobPsychicFieldService;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import com.example.examplemod.mob.server.debris.MobDebrisController;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class MobTransformationController {

    private static final int HUNDRED_BURST_TICKS = 18;
    private static final int QUESTION_ENTRY_TICKS = 52;
    private static final int QUESTION_MAX_PROJECTILES = 24;
    private static final int QUESTION_MAX_MOBS = 20;

    private static final Map<UUID, RuntimeState> RUNTIME = new HashMap<>();

    private MobTransformationController() {}

    public static void tick(ServerPlayer player, IMobPlayerData data) {
        if (!data.isMobActive()) {
            cleanupForOwner(player);
            return;
        }

        RuntimeState runtimeState = RUNTIME.computeIfAbsent(player.getUUID(), ignored -> new RuntimeState());
        runtimeState.mode = data.getMode();

        if (data.getMode() == MobPowerMode.QUESTION) {
            enforceQuestionDominance(player, data);
        }
    }

    public static void syncPlayerState(ServerPlayer player, IMobPlayerData data) {
        if (!data.isMobActive()) {
            RuntimeState removed = RUNTIME.remove(player.getUUID());
            cleanupPresentation(player, removed);
            return;
        }

        RuntimeState runtimeState = RUNTIME.computeIfAbsent(player.getUUID(), ignored -> new RuntimeState());
        runtimeState.mode = data.getMode();

        if (data.getMode() == MobPowerMode.QUESTION) {
            runtimeState.questionCameraOwned = false;
            runtimeState.questionBarsExpireGameTime = 0L;
            runtimeState.questionFxActive = true;
            ModNetworking.sendMobQuestionFx(player, true, 0);
        } else {
            cleanupPresentation(player, runtimeState);
        }
    }

    public static void onStateChanged(ServerPlayer player,
                                      boolean oldActive,
                                      int oldPercent,
                                      MobPowerMode oldMode,
                                      boolean newActive,
                                      int newPercent,
                                      MobPowerMode newMode) {
        if (!newActive) {
            cleanupForOwner(player);
            return;
        }

        RuntimeState runtimeState = RUNTIME.computeIfAbsent(player.getUUID(), ignored -> new RuntimeState());
        runtimeState.mode = newMode;

        if (oldMode == MobPowerMode.QUESTION && newMode != MobPowerMode.QUESTION) {
            exitQuestionMode(player, runtimeState);
        }

        if (oldMode != MobPowerMode.HUNDRED && newMode == MobPowerMode.HUNDRED && oldMode != MobPowerMode.QUESTION) {
            enterHundredState(player);
        }

        if (oldMode != MobPowerMode.QUESTION && newMode == MobPowerMode.QUESTION) {
            enterQuestionMode(player, runtimeState);
        }
    }

    public static void cleanupForOwner(ServerPlayer player) {
        RuntimeState runtimeState = RUNTIME.remove(player.getUUID());
        cleanupPresentation(player, runtimeState);
        MobAudioSyncController.cleanupForOwner(player);
    }

    public static void clearRuntime() {
        RUNTIME.clear();
        MobAudioSyncController.clearRuntime();
    }

    private static void enterHundredState(ServerPlayer player) {
        triggerHundredRelease(player);
        ModNetworking.sendMobHundredBurst(player, HUNDRED_BURST_TICKS);
        MobAudioSyncController.playCue(player, MobAudioCue.PSYCHIC_SHOCKWAVE);
    }

    private static void enterQuestionMode(ServerPlayer player, RuntimeState runtimeState) {
        MobDebrisController.suspendOwnedDebris(player);
        MobAudioSyncController.playCue(player, MobAudioCue.REALITY_DIM);
        ModNetworking.sendMobQuestionFx(player, true, QUESTION_ENTRY_TICKS);
        runtimeState.questionFxActive = true;

        ModNetworking.sendCinematicBars(player, QUESTION_ENTRY_TICKS);
        runtimeState.questionBarsExpireGameTime = player.level().getGameTime() + QUESTION_ENTRY_TICKS;

        boolean started = CmdCamUtil.playOrbit(player.serverLevel().getServer(), player, 2400, 3.2D, -0.15D, 64.0D, 0);
        runtimeState.questionCameraOwned = started;
        if (!started) {
            Determinant.LOGGER.warn("Mob QUESTION cinematic camera failed to start for {}", player.getScoreboardName());
        }
    }

    private static void exitQuestionMode(ServerPlayer player, RuntimeState runtimeState) {
        cleanupPresentation(player, runtimeState);
        MobDebrisController.resumeOwnedOrbit(player);
    }

    private static void triggerHundredRelease(ServerPlayer player) {
        double radius = 6.5D;
        double radiusSq = radius * radius;
        Vec3 origin = player.position().add(0.0D, player.getBbHeight() * 0.45D, 0.0D);
        AABB box = player.getBoundingBox().inflate(radius, 3.0D, radius);

        int affectedMobs = 0;
        for (Mob mob : player.serverLevel().getEntitiesOfClass(
                Mob.class,
                box,
                mob -> mob.isAlive())) {
            if (affectedMobs >= 18) {
                break;
            }
            Vec3 away = mob.position().subtract(origin);
            if (away.lengthSqr() > radiusSq || away.lengthSqr() < 0.0001D) {
                continue;
            }

            Vec3 push = away.normalize().scale(1.05D).add(0.0D, 0.40D, 0.0D);
            mob.setDeltaMovement(push);
            mob.fallDistance = 0.0F;
            mob.hurtMarked = true;
            affectedMobs++;
        }

        int affectedProjectiles = 0;
        for (Projectile projectile : player.serverLevel().getEntitiesOfClass(
                Projectile.class,
                box,
                projectile -> projectile.isAlive() && projectile.getOwner() != player)) {
            if (affectedProjectiles >= 20) {
                break;
            }
            Vec3 away = projectile.position().subtract(origin);
            if (away.lengthSqr() > radiusSq || away.lengthSqr() < 0.0001D) {
                continue;
            }

            projectile.setDeltaMovement(away.normalize().scale(1.30D).add(0.0D, 0.08D, 0.0D));
            projectile.hurtMarked = true;
            affectedProjectiles++;
        }

        MobDebrisController.upliftTerrain(player, 6);
        MobDebrisController.launchOwnedDebris(player, player.getLookAngle(), 1.15D);
        ModNetworking.sendImpactFxToTracking(player.serverLevel(), origin, 2.6F, 10, 2);
    }

    private static void enforceQuestionDominance(ServerPlayer player, IMobPlayerData data) {
        int cadenceSeed = Math.floorMod(player.tickCount + player.getId(), 6);
        double radius = MobPsychicFieldService.getFieldRadius(data);
        double radiusSq = radius * radius;
        AABB box = player.getBoundingBox().inflate(radius, 5.0D, radius);

        if (cadenceSeed == 0) {
            int affectedProjectiles = 0;
            for (Projectile projectile : player.serverLevel().getEntitiesOfClass(
                    Projectile.class,
                    box,
                    projectile -> projectile.isAlive() && projectile.getOwner() != player)) {
                if (affectedProjectiles >= QUESTION_MAX_PROJECTILES) {
                    break;
                }
                Vec3 offset = player.position().subtract(projectile.position());
                if (offset.lengthSqr() > radiusSq || offset.lengthSqr() < 0.0001D) {
                    continue;
                }

                projectile.setDeltaMovement(projectile.getDeltaMovement().scale(0.12D));
                projectile.hurtMarked = true;
                affectedProjectiles++;
            }

            int affectedMobs = 0;
            for (Mob mob : player.serverLevel().getEntitiesOfClass(
                    Mob.class,
                    box,
                    mob -> mob.isAlive() && !mob.isNoAi())) {
                if (affectedMobs >= QUESTION_MAX_MOBS) {
                    break;
                }
                Vec3 offset = player.position().subtract(mob.position());
                if (offset.lengthSqr() > radiusSq || offset.lengthSqr() < 0.0001D) {
                    continue;
                }

                Vec3 damped = mob.getDeltaMovement().scale(0.18D);
                double lift = Math.max(damped.y, 0.12D);
                Vec3 next = new Vec3(damped.x * 0.35D, lift, damped.z * 0.35D);
                mob.setDeltaMovement(next);
                mob.fallDistance = 0.0F;
                mob.hurtMarked = true;
                affectedMobs++;
            }
        }

        if (Math.floorMod(player.tickCount + player.getId(), 12) == 0) {
            MobDebrisController.suspendOwnedDebris(player);
        }
    }

    private static void cleanupPresentation(ServerPlayer player, RuntimeState runtimeState) {
        if (runtimeState == null) {
            return;
        }

        if (runtimeState.questionCameraOwned) {
            CmdCamUtil.stop(player.serverLevel().getServer(), player);
            runtimeState.questionCameraOwned = false;
        }

        if (runtimeState.questionBarsExpireGameTime > player.level().getGameTime()) {
            ModNetworking.sendCinematicBars(player, 0);
        }
        runtimeState.questionBarsExpireGameTime = 0L;

        if (runtimeState.questionFxActive) {
            ModNetworking.sendMobQuestionFx(player, false, 0);
            runtimeState.questionFxActive = false;
        }
    }

    private static final class RuntimeState {
        private MobPowerMode mode = MobPowerMode.NORMAL;
        private boolean questionFxActive;
        private boolean questionCameraOwned;
        private long questionBarsExpireGameTime;
    }
}
