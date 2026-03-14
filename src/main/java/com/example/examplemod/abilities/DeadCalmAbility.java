package com.example.examplemod.abilities;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.example.examplemod.abilities.AbilityStateKeys.*;

public final class DeadCalmAbility {

    private DeadCalmAbility() {}

    public static void start(ServerLevel level, ServerPlayer player, double radius, int durationTicks) {
        CompoundTag data = player.getPersistentData();

        // gather targets once
        AABB box = player.getBoundingBox().inflate(radius, 6, radius);
        List<LivingEntity> found = level.getEntitiesOfClass(
                LivingEntity.class,
                box,
                e -> e.isAlive() && e != player
        );

        // cap targets (lag safety)
        int cap = Math.min(18, found.size());
        List<UUID> uuids = new ArrayList<>(cap);
        for (int i = 0; i < cap; i++) uuids.add(found.get(i).getUUID());

        data.putBoolean(DEAD_CALM_ACTIVE, true);
        data.putInt(DEAD_CALM_STEP, 0);
        data.putLong(DEAD_CALM_END, level.getGameTime() + durationTicks);
        data.put(DEAD_CALM_TARGETS, writeUuidList(uuids));

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.6f, 1.8f);
    }

    /** @return true if still running */
    public static boolean tick(ServerLevel level, ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        if (!data.getBoolean(DEAD_CALM_ACTIVE)) return false;

        if (level.getGameTime() >= data.getLong(DEAD_CALM_END)) {
            stop(level, player);
            return false;
        }

        List<UUID> targets = readUuidList(data.get(DEAD_CALM_TARGETS));
        int step = data.getInt(DEAD_CALM_STEP);

        if (step >= targets.size()) {
            stop(level, player);
            return false;
        }

        // advance step now (even if target is invalid, we move on)
        UUID id = targets.get(step);
        data.putInt(DEAD_CALM_STEP, step + 1);

        LivingEntity target = findLivingByUUIDFast(level, id);
        if (target == null || !target.isAlive()) return true;

        // teleport behind target
        Vec3 back = target.position().subtract(target.getLookAngle().normalize().scale(1.2));
        AbilityUtil.forceTeleport(level, player, back.x, target.getY(), back.z);

        // hit
        DamageSource src = level.damageSources().playerAttack(player);
        target.hurt(src, 10.0f);

        target.push(0, 0.2, 0);

        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.5f, 1.6f);

        // subtle server-side hint particles (optional, safe)
        AbilityUtil.spawnDeadCalmHintParticles(level, player);

        return true;
    }

    private static void stop(ServerLevel level, ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        data.putBoolean(DEAD_CALM_ACTIVE, false);
        data.remove(DEAD_CALM_STEP);
        data.remove(DEAD_CALM_END);
        data.remove(DEAD_CALM_TARGETS);

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.35f, 2.0f);
    }

    private static LivingEntity findLivingByUUIDFast(ServerLevel level, UUID id) {
        Entity e = level.getEntity(id);
        return (e instanceof LivingEntity le) ? le : null;
    }

    private static ListTag writeUuidList(List<UUID> uuids) {
        ListTag list = new ListTag();
        for (UUID id : uuids) list.add(NbtUtils.createUUID(id));
        return list;
    }

    private static List<UUID> readUuidList(Tag tag) {
        List<UUID> out = new ArrayList<>();
        if (!(tag instanceof ListTag list)) return out;

        for (int i = 0; i < list.size(); i++) {
            try { out.add(NbtUtils.loadUUID(list.get(i))); }
            catch (Exception ignored) {}
        }
        return out;
    }
}
