package com.example.examplemod.mob.server;

import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobPowerMode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MobPsychicFieldService {

    public static final int MAX_LIFTED_ENTITIES = 64;
    private static final int MAX_SLOWED_PROJECTILES = 120;
    private static final int MAX_DRIFT_ITEMS = 128;
    private static final int MAX_SLOWED_MOBS = 48;

    private MobPsychicFieldService() {}

    public static void tick(ServerPlayer player, IMobPlayerData data) {
        if (!shouldRunThisTick(player, data)) {
            return;
        }

        int radius = getFieldRadius(data);
        double verticalRange = Math.max(6.0D, radius * 0.60D);
        double radiusSq = radius * radius;
        AABB box = player.getBoundingBox().inflate(radius, verticalRange, radius);

        slowProjectiles(player, box, radiusSq, data);
        driftItems(player, box, radiusSq, data);
        liftMobs(player, box, radiusSq, data);
    }

    private static void slowProjectiles(ServerPlayer player, AABB box, double radiusSq, IMobPlayerData data) {
        double slowFactor = getProjectileSlowFactor(data);
        double curveStrength = getProjectileCurveStrength(data);
        Vec3 focus = getFieldCenter(player);
        int affected = 0;

        for (Projectile projectile : player.serverLevel().getEntitiesOfClass(
                Projectile.class,
                box,
                projectile -> projectile.isAlive() && projectile.getOwner() != player)) {
            if (affected >= MAX_SLOWED_PROJECTILES) {
                break;
            }
            Vec3 toCenter = focus.subtract(projectile.position());
            double distanceSq = toCenter.lengthSqr();
            if (distanceSq > radiusSq || distanceSq < 0.0001D) {
                continue;
            }

            Vec3 current = projectile.getDeltaMovement();
            if (current.lengthSqr() < 0.0009D) {
                continue;
            }

            Vec3 radial = toCenter.normalize();
            int sign = ((projectile.getId() ^ player.getId()) & 1) == 0 ? 1 : -1;
            Vec3 tangential = new Vec3(-radial.z * sign, 0.0D, radial.x * sign);
            Vec3 next;
            if (data.getMode() == MobPowerMode.QUESTION) {
                if (distanceSq < (radiusSq * 0.14D)) {
                    next = current.scale(-0.22D)
                            .subtract(radial.scale(1.40D))
                            .add(tangential.scale(0.28D))
                            .add(0.0D, 0.18D, 0.0D);
                } else if (distanceSq < (radiusSq * 0.32D)) {
                    next = current.scale(0.02D)
                            .subtract(radial.scale(0.95D))
                            .add(tangential.scale(0.18D))
                            .add(0.0D, 0.08D, 0.0D);
                } else {
                    Vec3 influence = radial.scale(curveStrength * 0.85D).add(tangential.scale(curveStrength * 0.42D));
                    next = current.scale(slowFactor).add(influence.x, 0.02D, influence.z);
                }
            } else {
                double inwardScale = data.getMode() == MobPowerMode.HUNDRED ? curveStrength * 0.35D : curveStrength * 0.25D;
                double tangentialScale = data.getMode() == MobPowerMode.HUNDRED ? curveStrength * 0.26D : curveStrength * 0.32D;
                Vec3 influence = radial.scale(inwardScale).add(tangential.scale(tangentialScale));
                next = current.scale(slowFactor).add(influence.x, 0.0D, influence.z);
            }

            double maxHorizontal = Math.max(0.18D, current.horizontalDistance()
                    * (data.getMode() == MobPowerMode.QUESTION ? 1.45D : data.getMode() == MobPowerMode.HUNDRED ? 0.52D : 0.82D));
            projectile.setDeltaMovement(clampHorizontal(next, maxHorizontal, data.getMode() == MobPowerMode.QUESTION ? 0.88D : 0.45D));
            projectile.hurtMarked = true;
            affected++;
        }
    }
    private static void driftItems(ServerPlayer player, AABB box, double radiusSq, IMobPlayerData data) {
        double strength = getFieldStrength(data);
        Vec3 focus = getFieldCenter(player);
        int affected = 0;

        for (ItemEntity item : player.serverLevel().getEntitiesOfClass(
                ItemEntity.class,
                box,
                item -> item.isAlive() && !item.hasPickUpDelay())) {
            if (affected >= MAX_DRIFT_ITEMS) {
                break;
            }
            if (focus.distanceToSqr(item.position()) > radiusSq) {
                continue;
            }

            Vec3 toCenter = focus.subtract(item.position());
            if (toCenter.lengthSqr() < 0.0001D) {
                continue;
            }

            Vec3 radial = toCenter.normalize();
            int sign = ((item.getId() ^ player.getId()) & 1) == 0 ? 1 : -1;
            Vec3 tangential = new Vec3(-radial.z * sign, 0.0D, radial.x * sign);
            double inward = data.getMode() == MobPowerMode.QUESTION
                    ? 0.040D + (0.070D * strength)
                    : data.getMode() == MobPowerMode.HUNDRED
                    ? 0.020D + (0.030D * strength)
                    : 0.012D + (0.028D * strength);
            double swirl = data.getMode() == MobPowerMode.QUESTION
                    ? 0.020D + (0.022D * strength)
                    : data.getMode() == MobPowerMode.HUNDRED
                    ? 0.014D + (0.020D * strength)
                    : 0.010D + (0.016D * strength);
            double lift = data.getMode() == MobPowerMode.QUESTION
                    ? 0.080D + (0.060D * strength)
                    : data.getMode() == MobPowerMode.HUNDRED
                    ? 0.028D + (0.030D * strength)
                    : 0.010D + (0.020D * strength);
            double damping = data.getMode() == MobPowerMode.QUESTION ? 0.68D : data.getMode() == MobPowerMode.HUNDRED ? 0.80D : 0.86D;

            Vec3 next = item.getDeltaMovement()
                    .scale(damping)
                    .add(radial.scale(inward))
                    .add(tangential.scale(swirl));
            next = new Vec3(next.x, Math.max(next.y * 0.52D, lift), next.z);

            item.setDeltaMovement(clampHorizontal(next,
                    data.getMode() == MobPowerMode.QUESTION ? 0.52D : 0.24D,
                    data.getMode() == MobPowerMode.QUESTION ? 0.42D : 0.18D));
            item.hurtMarked = true;
            affected++;
        }
    }
    private static void liftMobs(ServerPlayer player, AABB box, double radiusSq, IMobPlayerData data) {
        double strength = getFieldStrength(data);
        Vec3 focus = getFieldCenter(player);
        int affected = 0;
        int slowed = 0;
        int cadence = getCadence(data);

        for (Mob mob : player.serverLevel().getEntitiesOfClass(
                Mob.class,
                box,
                mob -> mob.isAlive() && !mob.isNoAi())) {
            if (affected >= MAX_LIFTED_ENTITIES) {
                break;
            }
            Vec3 toCenter = focus.subtract(mob.position());
            double distanceSq = toCenter.lengthSqr();
            if (distanceSq > radiusSq || distanceSq < 0.0001D) {
                continue;
            }

            Vec3 current = mob.getDeltaMovement();
            Vec3 radial = toCenter.normalize();
            int sign = ((mob.getId() ^ player.getId()) & 1) == 0 ? 1 : -1;
            Vec3 tangential = new Vec3(-radial.z * sign, 0.0D, radial.x * sign);
            Vec3 lateral = radial.scale(data.getMode() == MobPowerMode.QUESTION
                    ? 0.040D + (0.050D * strength)
                    : 0.010D + (0.018D * strength))
                    .add(tangential.scale(data.getMode() == MobPowerMode.QUESTION ? 0.020D + (0.012D * strength) : 0.004D));

            double lift = 0.045D + (0.050D * strength);
            if (data.getMode() == MobPowerMode.HUNDRED) {
                lift += 0.055D;
            }
            if (data.getMode() == MobPowerMode.QUESTION) {
                lift += 0.140D;
            }
            if (!mob.onGround() && current.y > lift + 0.040D) {
                continue;
            }

            double damping = data.getMode() == MobPowerMode.QUESTION ? 0.18D : data.getMode() == MobPowerMode.HUNDRED ? 0.48D : 0.70D;
            Vec3 next = new Vec3(
                    current.x * damping + lateral.x,
                    Math.max(current.y * (data.getMode() == MobPowerMode.QUESTION ? 0.24D : 0.60D), lift),
                    current.z * damping + lateral.z
            );

            mob.setDeltaMovement(clampHorizontal(next,
                    data.getMode() == MobPowerMode.QUESTION ? 0.56D : 0.22D,
                    data.getMode() == MobPowerMode.QUESTION ? 0.62D : 0.22D));
            mob.fallDistance = 0.0F;
            mob.hurtMarked = true;
            if (data.getMode() == MobPowerMode.QUESTION) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
            affected++;

            if (slowed >= MAX_SLOWED_MOBS) {
                continue;
            }
            if (data.getMode() != MobPowerMode.QUESTION && data.getPercent() < 40) {
                continue;
            }
            if (distanceSq > (radiusSq * (data.getMode() == MobPowerMode.QUESTION ? 0.82D : 0.50D))) {
                continue;
            }

            int duration = cadence + (data.getMode() == MobPowerMode.QUESTION ? 12 : 6);
            int slowness = data.getMode() == MobPowerMode.QUESTION ? 4 : (data.getMode() == MobPowerMode.HUNDRED || data.getPercent() >= 80 ? 1 : 0);
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, slowness, false, false, false));
            if (data.getMode() == MobPowerMode.QUESTION) {
                mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration + 16, 2, false, false, false));
                mob.addEffect(new MobEffectInstance(MobEffects.LEVITATION, duration, 0, false, false, false));
            }
            slowed++;
        }
    }
    private static boolean shouldRunThisTick(ServerPlayer player, IMobPlayerData data) {
        int cadence = getCadence(data);
        return Math.floorMod(player.tickCount + player.getId(), cadence) == 0;
    }

    private static Vec3 getFieldCenter(ServerPlayer player) {
        return player.position().add(0.0D, player.getBbHeight() * 0.55D, 0.0D);
    }

    private static int getCadence(IMobPlayerData data) {
        if (data.getMode() == MobPowerMode.QUESTION) {
            return 1;
        }
        if (data.getMode() == MobPowerMode.HUNDRED) {
            return 3;
        }

        int percent = data.getPercent();
        if (percent >= 80) {
            return 5;
        }
        if (percent >= 60) {
            return 6;
        }
        if (percent >= 40) {
            return 7;
        }
        if (percent >= 20) {
            return 8;
        }
        return 10;
    }

    public static int getFieldRadius(IMobPlayerData data) {
        if (data.getMode() == MobPowerMode.QUESTION) {
            return 120;
        }
        if (data.getMode() == MobPowerMode.HUNDRED) {
            return 58;
        }

        int percent = data.getPercent();
        if (percent >= 80) {
            return 32;
        }
        if (percent >= 60) {
            return 24;
        }
        if (percent >= 40) {
            return 18;
        }
        if (percent >= 20) {
            return 12;
        }
        return 8;
    }

    private static double getProjectileSlowFactor(IMobPlayerData data) {
        if (data.getMode() == MobPowerMode.QUESTION) {
            return 0.04D;
        }
        if (data.getMode() == MobPowerMode.HUNDRED) {
            return 0.55D;
        }
        return 0.84D - (0.24D * getFieldStrength(data));
    }

    private static double getProjectileCurveStrength(IMobPlayerData data) {
        if (data.getMode() == MobPowerMode.QUESTION) {
            return 0.18D;
        }
        if (data.getMode() == MobPowerMode.HUNDRED) {
            return 0.045D;
        }
        return 0.004D + (0.024D * getFieldStrength(data));
    }

    private static double getFieldStrength(IMobPlayerData data) {
        if (data.getMode() == MobPowerMode.QUESTION) {
            return 1.25D;
        }
        if (data.getMode() == MobPowerMode.HUNDRED) {
            return 0.98D;
        }
        return Math.max(0.0D, Math.min(1.0D, data.getPercent() / 100.0D));
    }
    private static Vec3 clampHorizontal(Vec3 velocity, double maxHorizontal, double maxVertical) {
        double horizontalLength = Math.sqrt((velocity.x * velocity.x) + (velocity.z * velocity.z));
        double x = velocity.x;
        double z = velocity.z;
        if (horizontalLength > maxHorizontal && horizontalLength > 0.0001D) {
            double scale = maxHorizontal / horizontalLength;
            x *= scale;
            z *= scale;
        }

        double y = Math.max(-maxVertical, Math.min(maxVertical, velocity.y));
        return new Vec3(x, y, z);
    }
}