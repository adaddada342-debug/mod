package com.example.examplemod.mob.server.ability;

import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.fx.MobCinematicEvent;
import com.example.examplemod.mob.server.debris.MobDebrisController;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class MobPsychicBarrageAbility {

    private MobPsychicBarrageAbility() {}

    public static boolean execute(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        if (state.barrageState != null) {
            state.setActionFeedback("Psychic Barrage is already underway.");
            return false;
        }

        List<LivingEntity> targets = MobAbilityRouter.resolveGrabbedTargets(player, state);
        if (targets.isEmpty()) {
            targets = acquireTargets(player, data);
        }
        if (targets.isEmpty()) {
            return false;
        }

        MobAbilityRouter.BarrageState barrageState = new MobAbilityRouter.BarrageState(getHitCount(data));
        int maxTargets = Math.min(getMaxTargets(data), targets.size());
        for (int i = 0; i < maxTargets; i++) {
            barrageState.entityIds.add(targets.get(i).getId());
        }
        barrageState.nextHitGameTime = player.level().getGameTime();
        state.barrageState = barrageState;
        state.setActionFeedback(maxTargets == 1
                ? "Unseen force begins hammering the target from every angle."
                : "Unseen force begins hammering " + maxTargets + " targets from every angle.");
        return true;
    }

    public static void tick(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        MobAbilityRouter.BarrageState barrageState = state.barrageState;
        if (barrageState == null) {
            return;
        }

        long gameTime = player.level().getGameTime();
        if (gameTime < barrageState.nextHitGameTime) {
            return;
        }

        int volleyIndex = barrageState.totalHits - barrageState.hitsRemaining;
        boolean finishingVolley = barrageState.hitsRemaining <= 1;
        barrageState.nextHitGameTime = gameTime + getCadenceDelay(volleyIndex, finishingVolley);

        double scale = MobAbilityRouter.getPowerScale(data);
        float damage = 1.5F + (float) (2.0D * scale);
        List<Integer> validIds = new ArrayList<>();

        for (Integer entityId : barrageState.entityIds) {
            var entity = player.serverLevel().getEntity(entityId);
            if (!(entity instanceof LivingEntity target) || !MobTelekineticGrabAbility.isValidGrabTarget(player, target)) {
                continue;
            }

            Vec3 hitMotion = getVolleyImpulse(player, target, scale, volleyIndex, finishingVolley);
            target.invulnerableTime = 0;
            target.hurt(player.damageSources().playerAttack(player), finishingVolley ? damage + 0.8F : damage);
            target.setDeltaMovement(hitMotion);
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, finishingVolley ? 14 : 10, finishingVolley ? 1 : 0, false, false, true));
            spawnBarrageFragments(player, target, hitMotion, scale, finishingVolley);
            validIds.add(entityId);
        }

        barrageState.entityIds.clear();
        barrageState.entityIds.addAll(validIds);
        barrageState.hitsRemaining--;

        if (!validIds.isEmpty()) {
            if (finishingVolley) {
                ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.BARRAGE_FINISH, 0.80F + (float) (scale * 0.16D));
                ModNetworking.sendImpactFxToTracking(player.serverLevel(), player.position().add(0.0D, player.getBbHeight() * 0.45D, 0.0D), 0.42F, 3, 1);
                player.displayClientMessage(Component.literal(validIds.size() == 1
                        ? "The barrage lands with a final authored snap."
                        : "The barrage ends in a synchronized finishing snap."), true);
            } else {
                ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.BARRAGE_HIT, 0.34F + (float) (scale * 0.10D));
            }
        }

        if (barrageState.hitsRemaining <= 0 || barrageState.entityIds.isEmpty()) {
            state.barrageState = null;
        }
    }

    private static Vec3 getVolleyImpulse(ServerPlayer player, LivingEntity target, double scale, int volleyIndex, boolean finishingVolley) {
        Vec3 center = target.position().add(0.0D, target.getBbHeight() * 0.45D, 0.0D);
        Vec3 fromPlayer = center.subtract(player.position());
        Vec3 forward = fromPlayer.lengthSqr() > 0.0001D ? fromPlayer.normalize() : player.getLookAngle().normalize();
        Vec3 lateral = forward.cross(new Vec3(0.0D, 1.0D, 0.0D));
        if (lateral.lengthSqr() < 0.0001D) {
            lateral = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            lateral = lateral.normalize();
        }
        double swing = ((volleyIndex % 4) - 1.5D) * 0.24D;
        if (volleyIndex % 2 == 0) {
            swing = -swing;
        }
        Vec3 impulse = lateral.scale(swing)
                .add(forward.scale(0.10D + (0.08D * scale)))
                .add(0.0D, finishingVolley ? 0.16D : 0.08D, 0.0D);
        return impulse;
    }

    private static void spawnBarrageFragments(ServerPlayer player, LivingEntity target, Vec3 direction, double scale, boolean finishingVolley) {
        BlockState fragmentState = resolveFragmentState(target);
        MobDebrisController.spawnImpactFragments(
                player,
                target.position().add(0.0D, target.getBbHeight() * 0.45D, 0.0D),
                direction,
                fragmentState,
                fragmentState,
                fragmentState,
                finishingVolley ? 3 : 2,
                0.28D,
                0.16D + (0.05D * scale),
                0.0F,
                12
        );
    }

    private static BlockState resolveFragmentState(LivingEntity target) {
        BlockState below = target.level().getBlockState(target.blockPosition().below());
        if (!below.isAir()) {
            return below;
        }
        BlockState atPos = target.level().getBlockState(target.blockPosition());
        if (!atPos.isAir()) {
            return atPos;
        }
        return Blocks.STONE.defaultBlockState();
    }

    private static List<LivingEntity> acquireTargets(ServerPlayer player, IMobPlayerData data) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        double range = 6.0D + (MobAbilityRouter.getPowerScale(data) * 4.0D);
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(2.5D, 2.0D, 2.5D);

        List<LivingEntity> targets = player.serverLevel().getEntitiesOfClass(
                LivingEntity.class,
                box,
                target -> MobTelekineticGrabAbility.isValidGrabTarget(player, target)
        );
        targets.sort(Comparator
                .comparingDouble((LivingEntity target) -> -look.dot(target.getEyePosition().subtract(eye).normalize()))
                .thenComparingDouble(target -> eye.distanceToSqr(target.getEyePosition())));
        return targets;
    }

    private static long getCadenceDelay(int volleyIndex, boolean finishingVolley) {
        if (finishingVolley) {
            return 2L;
        }
        return volleyIndex % 2 == 0 ? 2L : 3L;
    }

    private static int getHitCount(IMobPlayerData data) {
        int percent = MobAbilityRouter.getEffectivePercent(data);
        if (percent >= 100) {
            return 7;
        }
        if (percent >= 80) {
            return 6;
        }
        return 5;
    }

    private static int getMaxTargets(IMobPlayerData data) {
        int percent = MobAbilityRouter.getEffectivePercent(data);
        if (percent >= 100) {
            return 3;
        }
        if (percent >= 60) {
            return 2;
        }
        return 1;
    }
}