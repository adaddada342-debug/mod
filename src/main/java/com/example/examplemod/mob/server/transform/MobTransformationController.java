package com.example.examplemod.mob.server.transform;

import com.example.examplemod.Determinant;
import com.example.examplemod.integration.CmdCamUtil;
import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.fx.MobCinematicEvent;
import com.example.examplemod.mob.server.MobExtractionPressureService;
import com.example.examplemod.mob.server.MobPsychicFieldService;
import com.example.examplemod.mob.server.MobPsychicTuning;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import com.example.examplemod.mob.server.debris.MobDebrisController;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class MobTransformationController {

    private static final boolean DEBUG_DIAGNOSTICS = true;
    private static final int HUNDRED_ENTRY_TICKS = 112;
    private static final int HUNDRED_INPUT_LOCK_TICKS = 84;
    private static final int QUESTION_ENTRY_TICKS = 164;
    private static final int QUESTION_INPUT_LOCK_TICKS = 122;
    private static final int QUESTION_MAX_PROJECTILES = 40;
    private static final int QUESTION_MAX_MOBS = 28;

    private static final Map<UUID, RuntimeState> RUNTIME = new HashMap<>();

    private MobTransformationController() {}

    public static void tick(ServerPlayer player, IMobPlayerData data) {
        if (!data.isMobActive()) {
            cleanupForOwner(player);
            return;
        }

        RuntimeState runtimeState = RUNTIME.computeIfAbsent(player.getUUID(), ignored -> new RuntimeState());
        runtimeState.mode = data.getMode();

        if (data.getMode() == MobPowerMode.HUNDRED) {
            tickHundredState(player, runtimeState);
        }

        if (data.getMode() == MobPowerMode.QUESTION) {
            tickQuestionEntrySequence(player, runtimeState);
            if (runtimeState.questionEntryStartGameTime < 0L) {
                tickQuestionPhase(player, data, runtimeState);
            }
            enforceQuestionDominance(player, data, runtimeState);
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
            runtimeState.questionFxActive = true;
            if (runtimeState.questionPhase == null) {
                runtimeState.questionPhase = MobQuestionPhase.PRESSURE;
                runtimeState.questionPhaseStartGameTime = player.level().getGameTime();
            }
            ModNetworking.sendMobQuestionFx(player, true, 0);
            ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.QUESTION_PRESSURE, 1.0F);
        } else if (data.getMode() != MobPowerMode.HUNDRED) {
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

        if (oldMode == MobPowerMode.HUNDRED && newMode != MobPowerMode.HUNDRED) {
            exitHundredState(runtimeState);
        }
        if (oldMode == MobPowerMode.QUESTION && newMode != MobPowerMode.QUESTION) {
            exitQuestionMode(player, runtimeState);
        }

        if (oldMode != MobPowerMode.HUNDRED && newMode == MobPowerMode.HUNDRED && oldMode != MobPowerMode.QUESTION) {
            debugRuntime(player, "entered 100%");
            enterHundredState(player, runtimeState);
        }

        if (oldMode != MobPowerMode.QUESTION && newMode == MobPowerMode.QUESTION) {
            debugRuntime(player, "entered ???");
            enterQuestionMode(player, runtimeState);
        }
    }

    public static MobQuestionPhase getQuestionPhase(ServerPlayer player) {
        RuntimeState runtimeState = RUNTIME.get(player.getUUID());
        return runtimeState == null || runtimeState.questionPhase == null ? MobQuestionPhase.PRESSURE : runtimeState.questionPhase;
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

    private static void enterHundredState(ServerPlayer player, RuntimeState runtimeState) {
        runtimeState.hundredEntryStartGameTime = player.level().getGameTime();
        runtimeState.hundredEntryStage = 0;
        runtimeState.hundredEntryComplete = false;
        debugRuntime(player, "100% cinematic started");
        triggerHundredRelease(player);
        MobAudioSyncController.playCue(player, MobAudioCue.REALITY_DIM);
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.HUNDRED_ENTRY, 1.0F);
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.HUNDRED_STILLNESS, 1.0F);
        ModNetworking.sendMobHundredBurst(player, HUNDRED_ENTRY_TICKS);
        ModNetworking.sendCinematicBars(player, HUNDRED_ENTRY_TICKS);
        ModNetworking.sendCinematicInputLock(player, HUNDRED_INPUT_LOCK_TICKS);
        runtimeState.cinematicBarsExpireGameTime = player.level().getGameTime() + HUNDRED_ENTRY_TICKS;
        runtimeState.cinematicCameraOwned = startCameraShot(player, 1800, 1.8D, -0.25D, 42.0D);
    }

    private static void tickHundredState(ServerPlayer player, RuntimeState runtimeState) {
        if (runtimeState.hundredEntryStartGameTime >= 0L) {
            long elapsed = player.level().getGameTime() - runtimeState.hundredEntryStartGameTime;
            if (runtimeState.hundredEntryStage == 0 && elapsed >= 10L) {
                triggerGroundFractureRing(player, 10.0D, 14, 2);
                MobDebrisController.upliftTerrain(player, 6);
                runtimeState.hundredEntryStage = 1;
            }
            if (runtimeState.hundredEntryStage == 1 && elapsed >= 28L) {
                MobAudioSyncController.playCue(player, MobAudioCue.TELEKINETIC_GRAB);
                ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.HUNDRED_SURGE, 1.0F);
                triggerGroundFractureRing(player, 18.0D, 20, 3);
                MobDebrisController.upliftTerrain(player, 10);
                runtimeState.hundredEntryStage = 2;
            }
            if (runtimeState.hundredEntryStage == 2 && elapsed >= 50L) {
                triggerHundredRelease(player);
                MobAudioSyncController.playCue(player, MobAudioCue.PSYCHIC_SHOCKWAVE);
                ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.HUNDRED_REVEAL, 1.0F);
                runtimeState.cinematicCameraOwned = startCameraShot(player, 2600, 18.0D, 14.0D, 86.0D) || runtimeState.cinematicCameraOwned;
                runtimeState.hundredEntryStage = 3;
            }
            if (runtimeState.hundredEntryStage == 3 && elapsed >= 78L) {
                triggerGroundFractureRing(player, 28.0D, 28, 4);
                MobDebrisController.upliftTerrain(player, 12);
                runtimeState.hundredEntryStage = 4;
            }
            if (elapsed >= HUNDRED_ENTRY_TICKS) {
                runtimeState.hundredEntryStartGameTime = -1L;
                runtimeState.hundredEntryStage = 0;
                runtimeState.hundredEntryComplete = true;
                finishEntryCinematic(player, runtimeState, "100% cinematic completed");
            }
        }

        if (Math.floorMod(player.tickCount + player.getId(), 26) == 0) {
            triggerGroundFractureRing(player, 14.0D + player.getRandom().nextDouble() * 16.0D, 12, 1);
        }
    }

    private static void enterQuestionMode(ServerPlayer player, RuntimeState runtimeState) {
        runtimeState.questionPhase = MobQuestionPhase.PRESSURE;
        runtimeState.questionPhaseStartGameTime = player.level().getGameTime();
        runtimeState.questionEntryStartGameTime = player.level().getGameTime();
        runtimeState.questionEntryStage = 0;
        runtimeState.questionEntryComplete = false;
        MobDebrisController.suspendOwnedDebris(player);
        MobAudioSyncController.playCue(player, MobAudioCue.REALITY_DIM);
        ModNetworking.sendMobQuestionFx(player, true, QUESTION_ENTRY_TICKS);
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.QUESTION_ENTRY, 1.0F);
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.QUESTION_STILLNESS, 1.0F);
        runtimeState.questionFxActive = true;
        debugRuntime(player, "??? cinematic started");

        ModNetworking.sendCinematicBars(player, QUESTION_ENTRY_TICKS);
        ModNetworking.sendCinematicInputLock(player, QUESTION_INPUT_LOCK_TICKS);
        runtimeState.cinematicBarsExpireGameTime = player.level().getGameTime() + QUESTION_ENTRY_TICKS;
        runtimeState.cinematicCameraOwned = startCameraShot(player, 2600, 1.2D, -0.55D, 32.0D);
    }

    private static void tickQuestionEntrySequence(ServerPlayer player, RuntimeState runtimeState) {
        if (runtimeState.questionEntryStartGameTime < 0L) {
            return;
        }

        long elapsed = player.level().getGameTime() - runtimeState.questionEntryStartGameTime;
        if (runtimeState.questionEntryStage == 0 && elapsed >= 12L) {
            ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.QUESTION_PRESSURE, 1.0F);
            triggerGroundFractureRing(player, 14.0D, 16, 2);
            runtimeState.questionEntryStage = 1;
        }
        if (runtimeState.questionEntryStage == 1 && elapsed >= 36L) {
            ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.QUESTION_GRAVITY_FAIL, 1.0F);
            MobDebrisController.upliftTerrain(player, 10);
            triggerGroundFractureRing(player, 24.0D, 22, 3);
            runtimeState.questionEntryStage = 2;
        }
        if (runtimeState.questionEntryStage == 2 && elapsed >= 76L) {
            ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.QUESTION_EXTRACTION_SURGE, 1.0F);
            MobAudioSyncController.playCue(player, MobAudioCue.TELEKINETIC_GRAB);
            runtimeState.cinematicCameraOwned = startCameraShot(player, 2200, 7.5D, 4.0D, 62.0D) || runtimeState.cinematicCameraOwned;
            runtimeState.questionEntryStage = 3;
        }
        if (runtimeState.questionEntryStage == 3 && elapsed >= 118L) {
            ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.QUESTION_REVEAL, 1.0F);
            MobAudioSyncController.playCue(player, MobAudioCue.PSYCHIC_SHOCKWAVE);
            triggerGroundFractureRing(player, 38.0D, 32, 4);
            runtimeState.cinematicCameraOwned = startCameraShot(player, 3200, 22.0D, 18.0D, 92.0D) || runtimeState.cinematicCameraOwned;
            runtimeState.questionEntryStage = 4;
        }
        if (elapsed >= QUESTION_ENTRY_TICKS) {
            runtimeState.questionEntryStartGameTime = -1L;
            runtimeState.questionEntryStage = 0;
            runtimeState.questionEntryComplete = true;
            runtimeState.questionPhase = MobQuestionPhase.PRESSURE;
            runtimeState.questionPhaseStartGameTime = player.level().getGameTime();
            finishEntryCinematic(player, runtimeState, "??? cinematic completed");
        }
    }

    private static void exitHundredState(RuntimeState runtimeState) {
        runtimeState.hundredEntryStartGameTime = -1L;
        runtimeState.hundredEntryStage = 0;
        runtimeState.hundredEntryComplete = false;
    }

    private static void exitQuestionMode(ServerPlayer player, RuntimeState runtimeState) {
        cleanupPresentation(player, runtimeState);
        MobDebrisController.resumeOwnedOrbit(player);
        runtimeState.questionPhase = null;
        runtimeState.questionPhaseStartGameTime = 0L;
        runtimeState.questionEntryStartGameTime = -1L;
        runtimeState.questionEntryStage = 0;
        runtimeState.questionEntryComplete = false;
    }

    private static void tickQuestionPhase(ServerPlayer player, IMobPlayerData data, RuntimeState runtimeState) {
        if (runtimeState.questionPhase == null) {
            runtimeState.questionPhase = MobQuestionPhase.PRESSURE;
            runtimeState.questionPhaseStartGameTime = player.level().getGameTime();
            return;
        }

        long gameTime = player.level().getGameTime();
        long elapsed = gameTime - runtimeState.questionPhaseStartGameTime;
        long phaseDuration = MobPsychicTuning.getQuestionPhaseDuration(data, runtimeState.questionPhase);
        double budgetRatio = MobExtractionPressureService.getAvailabilityRatio(player, data, runtimeState.questionPhase);

        boolean advance = elapsed >= phaseDuration;
        if (!advance && runtimeState.questionPhase == MobQuestionPhase.CATASTROPHIC_CONTROL && budgetRatio <= 0.12D) {
            advance = true;
        }
        if (!advance && runtimeState.questionPhase == MobQuestionPhase.AFTERMATH
                && budgetRatio >= 0.82D
                && elapsed >= Math.max(30L, phaseDuration / 2L)) {
            advance = true;
        }

        if (advance) {
            setQuestionPhase(player, runtimeState, runtimeState.questionPhase.nextLoopingPhase());
        }
    }

    private static void setQuestionPhase(ServerPlayer player, RuntimeState runtimeState, MobQuestionPhase nextPhase) {
        runtimeState.questionPhase = nextPhase;
        runtimeState.questionPhaseStartGameTime = player.level().getGameTime();

        switch (nextPhase) {
            case PRESSURE -> {
                MobDebrisController.suspendOwnedDebris(player);
                MobAudioSyncController.playCue(player, MobAudioCue.REALITY_DIM);
                ModNetworking.sendMobQuestionFx(player, true, 0);
                ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.QUESTION_PRESSURE, 0.90F);
            }
            case EXTRACTION_SURGE -> {
                MobDebrisController.suspendOwnedDebris(player);
                ModNetworking.sendMobQuestionFx(player, true, 0);
                ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.QUESTION_EXTRACTION_SURGE, 1.0F);
            }
            case CATASTROPHIC_CONTROL -> {
                MobDebrisController.suspendOwnedDebris(player);
                MobAudioSyncController.playCue(player, MobAudioCue.PSYCHIC_SHOCKWAVE);
                ModNetworking.sendMobQuestionFx(player, true, 0);
                ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.QUESTION_CATASTROPHIC_CONTROL, 1.10F);
            }
            case AFTERMATH -> {
                MobDebrisController.resumeOwnedOrbit(player);
                ModNetworking.sendMobQuestionFx(player, true, 0);
                ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.QUESTION_AFTERMATH, 0.82F);
            }
        }
    }

    private static void triggerHundredRelease(ServerPlayer player) {
        double radius = 9.5D;
        double radiusSq = radius * radius;
        Vec3 origin = player.position().add(0.0D, player.getBbHeight() * 0.45D, 0.0D);
        AABB box = player.getBoundingBox().inflate(radius, 4.0D, radius);

        int affectedMobs = 0;
        for (Mob mob : player.serverLevel().getEntitiesOfClass(
                Mob.class,
                box,
                mob -> mob.isAlive())) {
            if (affectedMobs >= 24) {
                break;
            }
            Vec3 away = mob.position().subtract(origin);
            if (away.lengthSqr() > radiusSq || away.lengthSqr() < 0.0001D) {
                continue;
            }

            Vec3 push = away.normalize().scale(1.55D).add(0.0D, 0.58D, 0.0D);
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
            if (affectedProjectiles >= 28) {
                break;
            }
            Vec3 away = projectile.position().subtract(origin);
            if (away.lengthSqr() > radiusSq || away.lengthSqr() < 0.0001D) {
                continue;
            }

            projectile.setDeltaMovement(away.normalize().scale(1.70D).add(0.0D, 0.10D, 0.0D));
            projectile.hurtMarked = true;
            affectedProjectiles++;
        }

        MobDebrisController.upliftTerrain(player, 12);
        MobDebrisController.launchOwnedDebris(player, player.getLookAngle(), 1.45D);
        ModNetworking.sendImpactFxToTracking(player.serverLevel(), origin, 3.2F, 12, 3);
    }

    private static void enforceQuestionDominance(ServerPlayer player, IMobPlayerData data, RuntimeState runtimeState) {
        MobQuestionPhase phase = runtimeState.questionPhase == null ? MobQuestionPhase.PRESSURE : runtimeState.questionPhase;
        int cadenceSeed = Math.floorMod(player.tickCount + player.getId(), phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 3 : phase == MobQuestionPhase.EXTRACTION_SURGE ? 4 : 5);
        double radius = MobPsychicFieldService.getFieldRadius(data);
        double radiusSq = radius * radius;
        AABB box = player.getBoundingBox().inflate(radius, 8.0D, radius);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 8, 1, false, false, false));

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

                double damp = switch (phase) {
                    case PRESSURE -> 0.06D;
                    case EXTRACTION_SURGE -> 0.04D;
                    case CATASTROPHIC_CONTROL -> 0.02D;
                    case AFTERMATH -> 0.08D;
                };
                Vec3 radial = offset.normalize();
                Vec3 next = projectile.getDeltaMovement().scale(damp);
                if (phase == MobQuestionPhase.CATASTROPHIC_CONTROL && offset.lengthSqr() < (radiusSq * 0.28D)) {
                    next = next.subtract(radial.scale(0.30D));
                } else {
                    next = next.add(radial.scale(phase == MobQuestionPhase.AFTERMATH ? 0.04D : 0.10D));
                }
                projectile.setDeltaMovement(next);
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

                Vec3 radial = offset.normalize();
                Vec3 damped = mob.getDeltaMovement().scale(phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 0.08D : 0.16D);
                double lift = switch (phase) {
                    case PRESSURE -> 0.14D;
                    case EXTRACTION_SURGE -> 0.20D;
                    case CATASTROPHIC_CONTROL -> 0.28D;
                    case AFTERMATH -> 0.12D;
                };
                Vec3 next = new Vec3(
                        damped.x + (radial.x * 0.03D),
                        Math.max(damped.y, lift),
                        damped.z + (radial.z * 0.03D)
                );
                mob.setDeltaMovement(next);
                mob.fallDistance = 0.0F;
                mob.hurtMarked = true;
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 2 : 1, false, false, false));
                mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 10, 1, false, false, false));
                affectedMobs++;
            }
        }

        if (phase != MobQuestionPhase.AFTERMATH && Math.floorMod(player.tickCount + player.getId(), 12) == 0) {
            MobDebrisController.suspendOwnedDebris(player);
            triggerGroundFractureRing(player,
                    phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 42.0D : phase == MobQuestionPhase.EXTRACTION_SURGE ? 28.0D : 18.0D,
                    phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 26 : 18,
                    phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 4 : 2);
        }
    }

    private static boolean startCameraShot(ServerPlayer player, int durationMs, double radius, double heightAboveEyes, double fov) {
        boolean started = CmdCamUtil.playOrbit(player.serverLevel().getServer(), player, durationMs, radius, heightAboveEyes, fov, 0);
        if (!started) {
            Determinant.LOGGER.warn("Mob transformation cinematic camera failed to start for {}", player.getScoreboardName());
        }
        return started;
    }

    private static void triggerGroundFractureRing(ServerPlayer player, double radius, int spokes, int breakBudget) {
        int broken = 0;
        for (int i = 0; i < spokes && broken < breakBudget; i++) {
            double angle = ((Math.PI * 2.0D) * i) / Math.max(1, spokes);
            angle += (player.getRandom().nextDouble() - 0.5D) * 0.22D;
            int x = (int) Math.floor(player.getX() + (Math.cos(angle) * radius));
            int z = (int) Math.floor(player.getZ() + (Math.sin(angle) * radius));
            int y = player.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            if (y < player.serverLevel().getMinBuildHeight() + 1 || y > player.serverLevel().getMaxBuildHeight() - 2) {
                continue;
            }

            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = player.serverLevel().getBlockState(pos);
            if (!canFractureBlock(player, pos, state)) {
                continue;
            }
            if (player.serverLevel().destroyBlock(pos, false)) {
                broken++;
                ModNetworking.sendImpactFxToTracking(player.serverLevel(), Vec3.atCenterOf(pos), 1.05F, 4, 1);
            }
        }
    }

    private static boolean canFractureBlock(ServerPlayer player, BlockPos pos, BlockState state) {
        if (state.isAir() || state.hasBlockEntity()) {
            return false;
        }
        if (!state.getFluidState().isEmpty()) {
            return false;
        }
        if (state.getRenderShape() == RenderShape.INVISIBLE) {
            return false;
        }
        if (state.getCollisionShape(player.serverLevel(), pos).isEmpty()) {
            return false;
        }
        float destroySpeed = state.getDestroySpeed(player.serverLevel(), pos);
        if (destroySpeed < 0.0F || destroySpeed > 2.8F) {
            return false;
        }
        return player.serverLevel().getBlockState(pos.above()).isAir();
    }

    private static void cleanupPresentation(ServerPlayer player, RuntimeState runtimeState) {
        if (runtimeState == null) {
            return;
        }

        if (runtimeState.cinematicCameraOwned) {
            CmdCamUtil.stop(player.serverLevel().getServer(), player);
            runtimeState.cinematicCameraOwned = false;
        }

        if (runtimeState.cinematicBarsExpireGameTime > player.level().getGameTime()) {
            ModNetworking.sendCinematicBars(player, 0);
        }
        runtimeState.cinematicBarsExpireGameTime = 0L;

        ModNetworking.sendCinematicInputLock(player, 0);

        if (runtimeState.questionFxActive) {
            ModNetworking.sendMobQuestionFx(player, false, 0);
            ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.QUESTION_END, 1.0F);
            runtimeState.questionFxActive = false;
        }
        runtimeState.hundredEntryStartGameTime = -1L;
        runtimeState.hundredEntryStage = 0;
        runtimeState.hundredEntryComplete = false;
        runtimeState.questionEntryStartGameTime = -1L;
        runtimeState.questionEntryStage = 0;
        runtimeState.questionEntryComplete = false;
    }

    private static void finishEntryCinematic(ServerPlayer player, RuntimeState runtimeState, String message) {
        if (runtimeState.cinematicCameraOwned) {
            CmdCamUtil.stop(player.serverLevel().getServer(), player);
            runtimeState.cinematicCameraOwned = false;
        }
        ModNetworking.sendCinematicInputLock(player, 0);
        if (runtimeState.cinematicBarsExpireGameTime > 0L) {
            ModNetworking.sendCinematicBars(player, 0);
            runtimeState.cinematicBarsExpireGameTime = 0L;
        }
        debugRuntime(player, message);
    }

    private static void debugRuntime(ServerPlayer player, String message) {
        Determinant.LOGGER.info("[MobTransform] {} - {}", player.getScoreboardName(), message);
        if (DEBUG_DIAGNOSTICS) {
            player.displayClientMessage(Component.literal("[MobDbg] " + message), true);
        }
    }

    private static final class RuntimeState {
        private MobPowerMode mode = MobPowerMode.NORMAL;
        private boolean questionFxActive;
        private boolean cinematicCameraOwned;
        private long cinematicBarsExpireGameTime;
        private MobQuestionPhase questionPhase;
        private long questionPhaseStartGameTime;
        private long hundredEntryStartGameTime = -1L;
        private int hundredEntryStage;
        private boolean hundredEntryComplete;
        private long questionEntryStartGameTime = -1L;
        private int questionEntryStage;
        private boolean questionEntryComplete;
    }
}
