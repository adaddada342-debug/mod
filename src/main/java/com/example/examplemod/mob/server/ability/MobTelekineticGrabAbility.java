package com.example.examplemod.mob.server.ability;

import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.fx.MobCinematicEvent;
import com.example.examplemod.mob.server.MobPsychicFieldService;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import com.example.examplemod.mob.server.debris.MobDebrisController;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

public final class MobTelekineticGrabAbility {

    private MobTelekineticGrabAbility() {}

    public static boolean execute(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        if (state.grabState != null && !state.grabState.targets.isEmpty()) {
            int heldCount = state.grabState.targets.size();
            if (player.getXRot() > 35.0F) {
                slamHeldTargets(player, data, state);
                state.setActionFeedback(heldCount == 1
                        ? "Target driven down by concentrated force."
                        : heldCount + " targets hammered down by concentrated force.");
            } else {
                throwHeldTargets(player, data, state);
                state.setActionFeedback(heldCount == 1
                        ? "Target hurled along your sightline."
                        : heldCount + " targets cast outward by your grip.");
            }
            return true;
        }

        List<LivingEntity> targets = acquireTargets(player, data);
        if (targets.isEmpty()) {
            return false;
        }

        double holdDistance = 3.8D + (MobAbilityRouter.getPowerScale(data) * 2.2D);
        MobAbilityRouter.GrabState grabState = new MobAbilityRouter.GrabState(holdDistance);
        for (LivingEntity target : targets) {
            grabState.targets.add(new MobAbilityRouter.GrabbedTarget(target.getId(), target.getUUID(), target.isNoGravity()));
            target.setNoGravity(true);
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
        }
        state.grabState = grabState;
        tick(player, data, state);
        state.setActionFeedback(targets.size() == 1
                ? "Target pinned in your grip. Press G again to hurl it, or look down to slam it."
                : targets.size() + " targets locked into your grip. Press G again to hurl or slam them.");
        MobAudioSyncController.playCue(player, MobAudioCue.TELEKINETIC_GRAB);
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.GRAB_CATCH, 0.50F + (targets.size() * 0.10F));
        return true;
    }

    public static void tick(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        tickSlamImpacts(player, state);
        if (state.grabState == null) {
            return;
        }

        state.grabState.ageTicks++;
        double scale = MobAbilityRouter.getPowerScale(data);
        float settle = state.grabState.ageTicks < 4 ? (0.58F + (state.grabState.ageTicks * 0.12F)) : 1.0F;
        Vec3 baseAnchor = player.getEyePosition()
                .add(player.getLookAngle().normalize().scale(state.grabState.holdDistance * settle))
                .add(0.0D, 0.12D + ((1.0F - settle) * 0.35F), 0.0D);
        int count = state.grabState.targets.size();
        Iterator<MobAbilityRouter.GrabbedTarget> iterator = state.grabState.targets.iterator();
        int index = 0;

        while (iterator.hasNext()) {
            MobAbilityRouter.GrabbedTarget targetState = iterator.next();
            Entity entity = MobAbilityRouter.resolveTrackedEntity(player, targetState);
            if (!(entity instanceof LivingEntity target) || !isValidGrabTarget(player, target)) {
                restoreTarget(entity, targetState.originalNoGravity, Vec3.ZERO);
                iterator.remove();
                continue;
            }

            double ringRadius = count > 1 ? 0.90D + (0.18D * Math.max(0, count - 2)) : 0.0D;
            double angle = count > 1 ? ((Math.PI * 2.0D * index) / count) + (player.tickCount * 0.045D) : 0.0D;
            double tierHeight = count <= 2 ? (index * 0.18D) : ((index % 2 == 0 ? 0.16D : 0.52D) + ((index / 2) * 0.10D));
            Vec3 offset = new Vec3(
                    Math.cos(angle) * ringRadius,
                    0.18D + tierHeight,
                    Math.sin(angle) * ringRadius
            );
            Vec3 desired = baseAnchor.add(offset);
            Vec3 targetCenter = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
            Vec3 pull = desired.subtract(targetCenter);
            Vec3 current = target.getDeltaMovement();
            double response = state.grabState.ageTicks < 4 ? 0.34D + (0.12D * scale) : 0.22D + (0.10D * scale);
            Vec3 next = current.scale(state.grabState.ageTicks < 4 ? 0.22D : 0.35D).add(pull.scale(response));

            target.setNoGravity(true);
            target.setDeltaMovement(clampVelocity(next, 0.95D + (0.30D * scale), 0.65D + (0.20D * scale)));
            target.setYRot(player.getYRot() + 180.0F);
            target.setYBodyRot(target.getYRot());
            target.setXRot(Mth.clamp((-player.getXRot() * 0.35F) - 6.0F, -32.0F, 24.0F));
            target.fallDistance = 0.0F;
            target.hurtMarked = true;
            index++;
        }

        if (state.grabState.targets.isEmpty()) {
            state.grabState = null;
        }
    }

    public static void cleanup(ServerPlayer player, MobAbilityRouter.OwnerState state) {
        if (state.grabState != null) {
            for (MobAbilityRouter.GrabbedTarget targetState : new ArrayList<>(state.grabState.targets)) {
                restoreTarget(MobAbilityRouter.resolveTrackedEntity(player, targetState), targetState.originalNoGravity, Vec3.ZERO);
            }
            state.grabState = null;
        }
        state.slammedTargets.clear();
    }

    public static void cleanup(MobAbilityRouter.OwnerState state) {
        if (state.grabState != null) {
            for (MobAbilityRouter.GrabbedTarget targetState : new ArrayList<>(state.grabState.targets)) {
                restoreTarget(MobAbilityRouter.resolveTrackedEntity(targetState), targetState.originalNoGravity, Vec3.ZERO);
            }
            state.grabState = null;
        }
        state.slammedTargets.clear();
    }

    public static boolean isValidGrabTarget(ServerPlayer owner, LivingEntity target) {
        if (target == null || !target.isAlive() || target == owner) {
            return false;
        }
        if (target instanceof Player player && (player.isSpectator() || player.isCreative())) {
            return false;
        }
        return !target.isRemoved();
    }

    private static List<LivingEntity> acquireTargets(ServerPlayer player, IMobPlayerData data) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        double range = 4.5D + (MobAbilityRouter.getPowerScale(data) * 4.0D);
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(2.0D, 2.5D, 2.0D);
        int maxTargets = Math.min(MobPsychicFieldService.MAX_LIFTED_ENTITIES, getMaxTargets(data));

        List<LivingEntity> targets = player.serverLevel().getEntitiesOfClass(
                LivingEntity.class,
                box,
                target -> isValidGrabTarget(player, target) && eye.distanceToSqr(target.getEyePosition()) <= ((range + 2.0D) * (range + 2.0D))
        );

        targets.sort(Comparator
                .comparingDouble((LivingEntity target) -> -look.dot(target.getEyePosition().subtract(eye).normalize()))
                .thenComparingDouble(target -> eye.distanceToSqr(target.getEyePosition())));

        if (targets.size() > maxTargets) {
            return new ArrayList<>(targets.subList(0, maxTargets));
        }
        return targets;
    }

    private static int getMaxTargets(IMobPlayerData data) {
        int percent = MobAbilityRouter.getEffectivePercent(data);
        if (percent >= 100) {
            return 5;
        }
        if (percent >= 80) {
            return 4;
        }
        if (percent >= 60) {
            return 3;
        }
        if (percent >= 40) {
            return 2;
        }
        return 1;
    }

    private static void throwHeldTargets(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        double scale = MobAbilityRouter.getPowerScale(data);
        Vec3 launch = player.getLookAngle().normalize().scale(0.95D + (0.90D * scale)).add(0.0D, 0.25D + (0.18D * scale), 0.0D);
        for (MobAbilityRouter.GrabbedTarget targetState : new ArrayList<>(state.grabState.targets)) {
            restoreTarget(MobAbilityRouter.resolveTrackedEntity(player, targetState), targetState.originalNoGravity, launch);
        }
        state.grabState = null;
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.GRAB_THROW, 0.65F + (float) (scale * 0.35D));
    }

    private static void slamHeldTargets(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state) {
        double scale = MobAbilityRouter.getPowerScale(data);
        Vec3 slam = new Vec3(player.getLookAngle().x * 0.20D, -1.05D - (0.45D * scale), player.getLookAngle().z * 0.20D);
        float damage = 4.0F + (float) (4.0D * scale);
        long expire = player.level().getGameTime() + 20L;
        for (MobAbilityRouter.GrabbedTarget targetState : new ArrayList<>(state.grabState.targets)) {
            Entity entity = MobAbilityRouter.resolveTrackedEntity(player, targetState);
            if (entity instanceof LivingEntity living && isValidGrabTarget(player, living)) {
                living.invulnerableTime = 0;
                living.hurt(player.damageSources().playerAttack(player), damage);
                state.slammedTargets.add(new MobAbilityRouter.SlammedTarget(living.getId(), living.getUUID(), expire));
            }
            restoreTarget(entity, targetState.originalNoGravity, slam);
        }
        state.grabState = null;
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.GRAB_SLAM, 0.72F + (float) (scale * 0.30D));
    }

    private static void tickSlamImpacts(ServerPlayer player, MobAbilityRouter.OwnerState state) {
        Iterator<MobAbilityRouter.SlammedTarget> iterator = state.slammedTargets.iterator();
        while (iterator.hasNext()) {
            MobAbilityRouter.SlammedTarget slammed = iterator.next();
            Entity entity = player.serverLevel().getEntity(slammed.entityId);
            if (!(entity instanceof LivingEntity living) || !living.isAlive() || !slammed.entityUuid.equals(living.getUUID())) {
                iterator.remove();
                continue;
            }
            if (player.level().getGameTime() > slammed.expireGameTime) {
                iterator.remove();
                continue;
            }
            if (!living.onGround() && !living.verticalCollision) {
                continue;
            }

            Vec3 impactPos = living.position().add(0.0D, 0.10D, 0.0D);
            BlockState fragment = resolveImpactState(living);
            MobDebrisController.spawnImpactFragments(
                    player,
                    impactPos,
                    new Vec3(0.0D, 1.0D, 0.0D),
                    fragment,
                    fragment,
                    fragment,
                    2,
                    0.22D,
                    0.14D,
                    0.0F,
                    16
            );
            ModNetworking.sendImpactFxToTracking(player.serverLevel(), impactPos, 0.72F, 4, 1);
            ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.GRAB_SLAM_IMPACT, 0.72F);
            iterator.remove();
        }
    }

    static void restoreTarget(Entity entity, boolean originalNoGravity, Vec3 velocity) {
        if (!(entity instanceof LivingEntity target) || target.isRemoved()) {
            return;
        }
        target.setNoGravity(originalNoGravity);
        target.setDeltaMovement(velocity);
        target.fallDistance = 0.0F;
        target.hurtMarked = true;
    }

    private static BlockState resolveImpactState(LivingEntity target) {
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

    private static Vec3 clampVelocity(Vec3 velocity, double maxHorizontal, double maxVertical) {
        double horizontal = Math.sqrt((velocity.x * velocity.x) + (velocity.z * velocity.z));
        double x = velocity.x;
        double z = velocity.z;
        if (horizontal > maxHorizontal && horizontal > 0.0001D) {
            double scale = maxHorizontal / horizontal;
            x *= scale;
            z *= scale;
        }

        double y = Math.max(-maxVertical, Math.min(maxVertical, velocity.y));
        return new Vec3(x, y, z);
    }
}