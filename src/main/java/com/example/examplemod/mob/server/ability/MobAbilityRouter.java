package com.example.examplemod.mob.server.ability;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.ability.MobAbilityType;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.server.MobStateAccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class MobAbilityRouter {

    private static final Map<UUID, OwnerState> OWNER_STATES = new HashMap<>();

    private MobAbilityRouter() {}

    public static void handleRequest(ServerPlayer player, MobAbilityType abilityType) {
        MobStateAccess.get(player).ifPresent(data -> handleRequest(player, data, abilityType));
    }

    public static void tick(ServerPlayer player, IMobPlayerData data) {
        if (!data.isMobActive()) {
            cleanupForOwner(player);
            return;
        }

        OwnerState state = OWNER_STATES.get(player.getUUID());
        if (state == null) {
            return;
        }

        state.tickCooldowns();
        MobTelekineticGrabAbility.tick(player, data, state);
        MobPsychicImplosionAbility.tick(player, data, state);
        MobPsychicBarrageAbility.tick(player, data, state);

        if (state.isEmpty()) {
            OWNER_STATES.remove(player.getUUID());
        }
    }

    public static void cleanupForOwner(ServerPlayer player) {
        OwnerState state = OWNER_STATES.remove(player.getUUID());
        if (state == null) {
            return;
        }

        MobTelekineticGrabAbility.cleanup(player, state);
        state.implosionState = null;
        state.barrageState = null;
    }

    public static void cleanupForOwner(UUID ownerUuid) {
        OwnerState state = OWNER_STATES.remove(ownerUuid);
        if (state == null) {
            return;
        }

        MobTelekineticGrabAbility.cleanup(state);
        state.implosionState = null;
        state.barrageState = null;
    }

    public static void clearAll() {
        List<UUID> owners = new ArrayList<>(OWNER_STATES.keySet());
        for (UUID owner : owners) {
            cleanupForOwner(owner);
        }
    }

    public static int getEffectivePercent(IMobPlayerData data) {
        return data.getMode() == MobPowerMode.QUESTION ? 100 : data.getPercent();
    }

    public static double getPowerScale(IMobPlayerData data) {
        return Math.max(0.0D, Math.min(1.0D, getEffectivePercent(data) / 100.0D));
    }

    static List<LivingEntity> resolveGrabbedTargets(ServerPlayer player, OwnerState state) {
        List<LivingEntity> targets = new ArrayList<>();
        if (state.grabState == null) {
            return targets;
        }

        Iterator<GrabbedTarget> iterator = state.grabState.targets.iterator();
        while (iterator.hasNext()) {
            GrabbedTarget targetState = iterator.next();
            Entity entity = resolveTrackedEntity(player, targetState);
            if (entity instanceof LivingEntity living && MobTelekineticGrabAbility.isValidGrabTarget(player, living)) {
                targets.add(living);
            } else {
                MobTelekineticGrabAbility.restoreTarget(entity, targetState.originalNoGravity, Vec3.ZERO);
                iterator.remove();
            }
        }

        if (state.grabState.targets.isEmpty()) {
            state.grabState = null;
        }
        return targets;
    }

    static Entity resolveTrackedEntity(ServerPlayer player, GrabbedTarget targetState) {
        Entity local = player.serverLevel().getEntity(targetState.entityId);
        if (matchesTrackedEntity(local, targetState)) {
            return local;
        }
        return resolveTrackedEntity(targetState);
    }

    static Entity resolveTrackedEntity(GrabbedTarget targetState) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return null;
        }

        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(targetState.entityUuid);
            if (matchesTrackedEntity(entity, targetState)) {
                return entity;
            }
        }
        return null;
    }

    private static boolean matchesTrackedEntity(Entity entity, GrabbedTarget targetState) {
        return entity != null && !entity.isRemoved() && targetState.entityUuid.equals(entity.getUUID());
    }

    private static void handleRequest(ServerPlayer player, IMobPlayerData data, MobAbilityType abilityType) {
        if (!data.isMobActive()) {
            return;
        }
        if (!isUnlocked(data, abilityType)) {
            return;
        }

        OwnerState state = OWNER_STATES.computeIfAbsent(player.getUUID(), ignored -> new OwnerState());
        boolean bypassCooldown = abilityType == MobAbilityType.TERRAIN_UPLIFT && MobTerrainUpliftAbility.hasHeldMass(player);
        if (!bypassCooldown && state.getCooldown(abilityType) > 0) {
            return;
        }

        boolean executed = switch (abilityType) {
            case TELEKINETIC_GRAB -> MobTelekineticGrabAbility.execute(player, data, state);
            case PSYCHIC_CRUSH -> MobPsychicCrushAbility.execute(player, data, state);
            case TERRAIN_UPLIFT -> MobTerrainUpliftAbility.execute(player, data, state);
            case REPULSION_WAVE -> MobRepulsionWaveAbility.execute(player, data, state);
            case PSYCHIC_IMPLOSION -> MobPsychicImplosionAbility.execute(player, data, state);
            case PSYCHIC_BARRAGE -> MobPsychicBarrageAbility.execute(player, data, state);
        };

        if (!executed) {
            if (state.isEmpty()) {
                OWNER_STATES.remove(player.getUUID());
            }
            return;
        }

        int cooldownTicks = abilityType == MobAbilityType.TERRAIN_UPLIFT
                ? MobTerrainUpliftAbility.getCooldownTicks(data, bypassCooldown)
                : getCooldownTicks(abilityType, data);
        state.setCooldown(abilityType, cooldownTicks);
        Determinant.LOGGER.debug("Mob ability {} executed by {}", abilityType.name(), player.getScoreboardName());
    }

    private static boolean isUnlocked(IMobPlayerData data, MobAbilityType abilityType) {
        int percent = getEffectivePercent(data);
        return switch (abilityType) {
            case TELEKINETIC_GRAB -> percent >= 20;
            case PSYCHIC_CRUSH -> percent >= 20;
            case TERRAIN_UPLIFT -> true;
            case REPULSION_WAVE -> percent >= 20;
            case PSYCHIC_IMPLOSION -> percent >= 60;
            case PSYCHIC_BARRAGE -> percent >= 40;
        };
    }

    private static int getCooldownTicks(MobAbilityType abilityType, IMobPlayerData data) {
        int percent = getEffectivePercent(data);
        return switch (abilityType) {
            case TELEKINETIC_GRAB -> 10;
            case PSYCHIC_CRUSH -> percent >= 80 ? 12 : 18;
            case TERRAIN_UPLIFT -> MobTerrainUpliftAbility.getCooldownTicks(data, false);
            case REPULSION_WAVE -> percent >= 80 ? 18 : 24;
            case PSYCHIC_IMPLOSION -> percent >= 80 ? 60 : 80;
            case PSYCHIC_BARRAGE -> percent >= 80 ? 28 : 38;
        };
    }

    static final class OwnerState {
        private final EnumMap<MobAbilityType, Integer> cooldowns = new EnumMap<>(MobAbilityType.class);
        GrabState grabState;
        ImplosionState implosionState;
        BarrageState barrageState;

        private int getCooldown(MobAbilityType abilityType) {
            return cooldowns.getOrDefault(abilityType, 0);
        }

        private void setCooldown(MobAbilityType abilityType, int ticks) {
            if (ticks > 0) {
                cooldowns.put(abilityType, ticks);
            }
        }

        private void tickCooldowns() {
            Iterator<Map.Entry<MobAbilityType, Integer>> iterator = cooldowns.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<MobAbilityType, Integer> entry = iterator.next();
                int next = entry.getValue() - 1;
                if (next <= 0) {
                    iterator.remove();
                } else {
                    entry.setValue(next);
                }
            }
        }

        private boolean isEmpty() {
            boolean noGrabTargets = grabState == null || grabState.targets.isEmpty();
            return cooldowns.isEmpty() && noGrabTargets && implosionState == null && barrageState == null;
        }
    }

    static final class GrabState {
        final List<GrabbedTarget> targets = new ArrayList<>();
        final double holdDistance;

        GrabState(double holdDistance) {
            this.holdDistance = holdDistance;
        }
    }

    static final class GrabbedTarget {
        final int entityId;
        final UUID entityUuid;
        final boolean originalNoGravity;

        GrabbedTarget(int entityId, UUID entityUuid, boolean originalNoGravity) {
            this.entityId = entityId;
            this.entityUuid = entityUuid;
            this.originalNoGravity = originalNoGravity;
        }
    }

    static final class ImplosionState {
        final Vec3 center;
        final double radius;
        final long expireGameTime;
        long nextPulseGameTime;

        ImplosionState(Vec3 center, double radius, long expireGameTime) {
            this.center = center;
            this.radius = radius;
            this.expireGameTime = expireGameTime;
            this.nextPulseGameTime = 0L;
        }
    }

    static final class BarrageState {
        final List<Integer> entityIds = new ArrayList<>();
        int hitsRemaining;
        long nextHitGameTime;

        BarrageState(int hitsRemaining) {
            this.hitsRemaining = hitsRemaining;
        }
    }
}

