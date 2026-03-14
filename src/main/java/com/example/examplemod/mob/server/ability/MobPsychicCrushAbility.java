package com.example.examplemod.mob.server.ability;

import com.example.examplemod.mob.capability.IMobPlayerData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class MobPsychicCrushAbility {

    private MobPsychicCrushAbility() {}

    public static boolean execute(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        List<LivingEntity> targets = MobAbilityRouter.resolveGrabbedTargets(player, state);
        boolean grabbedFollowUp = !targets.isEmpty();
        if (targets.isEmpty()) {
            targets = acquireCloseTargets(player, data);
        }
        if (targets.isEmpty()) {
            return false;
        }

        double scale = MobAbilityRouter.getPowerScale(data);
        float damage = grabbedFollowUp ? (5.0F + (float) (5.0D * scale)) : (3.0F + (float) (4.0D * scale));
        int maxTargets = Math.min(targets.size(), grabbedFollowUp ? getGrabbedTargetLimit(data) : getDirectTargetLimit(data));

        for (int i = 0; i < maxTargets; i++) {
            LivingEntity target = targets.get(i);
            if (!MobTelekineticGrabAbility.isValidGrabTarget(player, target)) {
                continue;
            }

            Vec3 towardPlayer = player.position().subtract(target.position());
            Vec3 compression = towardPlayer.lengthSqr() > 0.0001D
                    ? towardPlayer.normalize().scale(0.10D + (0.08D * scale))
                    : Vec3.ZERO;
            Vec3 nextVelocity = new Vec3(
                    compression.x,
                    -0.06D - (0.06D * scale),
                    compression.z
            );

            target.invulnerableTime = 0;
            target.hurt(player.damageSources().playerAttack(player), damage);
            target.setDeltaMovement(nextVelocity);
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, grabbedFollowUp ? 1 : 0, false, false, true));
        }

        return true;
    }

    private static List<LivingEntity> acquireCloseTargets(ServerPlayer player, IMobPlayerData data) {
        double scale = MobAbilityRouter.getPowerScale(data);
        double radius = 3.5D + (scale * 2.0D);
        AABB box = player.getBoundingBox().inflate(radius, 2.5D, radius);
        List<LivingEntity> targets = player.serverLevel().getEntitiesOfClass(
                LivingEntity.class,
                box,
                target -> MobTelekineticGrabAbility.isValidGrabTarget(player, target)
        );

        targets.sort(Comparator.comparingDouble(player::distanceToSqr));
        return new ArrayList<>(targets);
    }

    private static int getGrabbedTargetLimit(IMobPlayerData data) {
        int percent = MobAbilityRouter.getEffectivePercent(data);
        if (percent >= 100) {
            return 3;
        }
        if (percent >= 60) {
            return 2;
        }
        return 1;
    }

    private static int getDirectTargetLimit(IMobPlayerData data) {
        int percent = MobAbilityRouter.getEffectivePercent(data);
        return percent >= 80 ? 2 : 1;
    }
}
