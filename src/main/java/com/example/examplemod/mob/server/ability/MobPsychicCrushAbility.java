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

public final class MobPsychicCrushAbility {

    private MobPsychicCrushAbility() {}

    public static boolean execute(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        if (state.crushState != null) {
            state.setActionFeedback("Psychic pressure is already folding inward.");
            return false;
        }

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
        MobAbilityRouter.CrushState crushState = new MobAbilityRouter.CrushState(grabbedFollowUp, scale, damage);
        for (int i = 0; i < maxTargets; i++) {
            crushState.entityIds.add(targets.get(i).getId());
        }
        crushState.releaseGameTime = player.level().getGameTime() + (grabbedFollowUp ? 4L : 5L);
        state.crushState = crushState;
        state.setActionFeedback(grabbedFollowUp
                ? "Psychic pressure cinches around the seized target."
                : "Pressure knots inward around the target.");
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.CRUSH_WINDUP, grabbedFollowUp ? 0.78F : 0.62F);
        return true;
    }

    public static void tick(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        MobAbilityRouter.CrushState crushState = state.crushState;
        if (crushState == null) {
            return;
        }

        long gameTime = player.level().getGameTime();
        List<Integer> validIds = new ArrayList<>();
        for (Integer entityId : crushState.entityIds) {
            var entity = player.serverLevel().getEntity(entityId);
            if (!(entity instanceof LivingEntity target) || !MobTelekineticGrabAbility.isValidGrabTarget(player, target)) {
                continue;
            }

            Vec3 inward = player.position().subtract(target.position());
            Vec3 pull = inward.lengthSqr() > 0.0001D
                    ? inward.normalize().scale(crushState.grabbedFollowUp ? 0.12D : 0.08D)
                    : Vec3.ZERO;
            Vec3 next = target.getDeltaMovement().scale(0.20D).add(pull).add(0.0D, -0.02D, 0.0D);
            target.setDeltaMovement(next);
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
            validIds.add(entityId);
        }
        crushState.entityIds.clear();
        crushState.entityIds.addAll(validIds);

        if (crushState.entityIds.isEmpty()) {
            state.crushState = null;
            return;
        }
        if (gameTime < crushState.releaseGameTime) {
            return;
        }

        int crushed = 0;
        for (Integer entityId : crushState.entityIds) {
            var entity = player.serverLevel().getEntity(entityId);
            if (!(entity instanceof LivingEntity target) || !MobTelekineticGrabAbility.isValidGrabTarget(player, target)) {
                continue;
            }

            Vec3 towardPlayer = player.position().subtract(target.position());
            Vec3 compression = towardPlayer.lengthSqr() > 0.0001D
                    ? towardPlayer.normalize().scale(0.10D + (0.08D * crushState.scale))
                    : Vec3.ZERO;
            Vec3 nextVelocity = new Vec3(
                    compression.x,
                    -0.06D - (0.08D * crushState.scale),
                    compression.z
            );

            target.invulnerableTime = 0;
            target.hurt(player.damageSources().playerAttack(player), crushState.damage);
            target.setDeltaMovement(nextVelocity);
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 28, crushState.grabbedFollowUp ? 2 : 1, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 24, crushState.grabbedFollowUp ? 1 : 0, false, false, true));
            spawnCrushFragments(player, target, crushState.scale, crushState.grabbedFollowUp);
            crushed++;
        }

        if (crushed > 0) {
            ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.CRUSH_SNAP, crushState.grabbedFollowUp ? 0.88F : 0.70F);
            ModNetworking.sendImpactFxToTracking(player.serverLevel(), player.position().add(0.0D, player.getBbHeight() * 0.5D, 0.0D), crushState.grabbedFollowUp ? 0.52F : 0.36F, 3, 1);
            String feedback = crushState.grabbedFollowUp
                    ? (crushed == 1
                        ? "A seized target folds under concentrated psychic pressure."
                        : crushed + " seized targets crumple under concentrated psychic pressure.")
                    : (crushed == 1
                        ? "Psychic pressure compresses the target in place."
                        : "Psychic pressure compresses nearby bodies.");
            player.displayClientMessage(Component.literal(feedback), true);
        }

        state.crushState = null;
    }

    private static void spawnCrushFragments(ServerPlayer player, LivingEntity target, double scale, boolean seized) {
        BlockState fragment = resolveFragmentState(target);
        Vec3 direction = player.position().subtract(target.position());
        if (direction.lengthSqr() < 0.0001D) {
            direction = new Vec3(0.0D, -1.0D, 0.0D);
        }
        MobDebrisController.spawnImpactFragments(
                player,
                target.position().add(0.0D, target.getBbHeight() * 0.45D, 0.0D),
                direction.normalize(),
                fragment,
                fragment,
                fragment,
                seized ? 3 : 2,
                0.20D,
                0.12D + (0.04D * scale),
                0.0F,
                14
        );
    }

    private static BlockState resolveFragmentState(LivingEntity target) {
        BlockState below = target.level().getBlockState(target.blockPosition().below());
        if (!below.isAir()) {
            return below;
        }
        BlockState at = target.level().getBlockState(target.blockPosition());
        if (!at.isAir()) {
            return at;
        }
        return Blocks.STONE.defaultBlockState();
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