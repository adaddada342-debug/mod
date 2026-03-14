package com.example.examplemod.mob.server.ability;

import com.example.examplemod.mob.capability.IMobPlayerData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class MobPsychicBarrageAbility {

    private MobPsychicBarrageAbility() {}

    public static boolean execute(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        if (state.barrageState != null) {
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
        barrageState.nextHitGameTime = gameTime + 3L;

        double scale = MobAbilityRouter.getPowerScale(data);
        float damage = 1.5F + (float) (2.0D * scale);
        List<Integer> validIds = new ArrayList<>();

        for (Integer entityId : barrageState.entityIds) {
            var entity = player.serverLevel().getEntity(entityId);
            if (!(entity instanceof LivingEntity target) || !MobTelekineticGrabAbility.isValidGrabTarget(player, target)) {
                continue;
            }

            Vec3 impulse = player.getLookAngle().normalize().scale(0.18D + (0.10D * scale));
            Vec3 randomNudge = new Vec3(
                    (player.getRandom().nextDouble() - 0.5D) * 0.22D,
                    0.05D + (player.getRandom().nextDouble() * 0.10D),
                    (player.getRandom().nextDouble() - 0.5D) * 0.22D
            );

            target.invulnerableTime = 0;
            target.hurt(player.damageSources().playerAttack(player), damage);
            target.setDeltaMovement(impulse.add(randomNudge));
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
            validIds.add(entityId);
        }

        barrageState.entityIds.clear();
        barrageState.entityIds.addAll(validIds);
        barrageState.hitsRemaining--;
        if (barrageState.hitsRemaining <= 0 || barrageState.entityIds.isEmpty()) {
            state.barrageState = null;
        }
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
