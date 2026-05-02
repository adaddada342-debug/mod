package com.example.examplemod.mob.server.ability;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.ability.MobAbilityType;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.server.MobStateAccess;
import com.example.examplemod.mob.server.MobSurvivalProgressionService;
import net.minecraft.network.chat.Component;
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
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class MobAbilityRouter {

    private static final Map<UUID, OwnerState> OWNER_STATES = new HashMap<>();

    private MobAbilityRouter() {}

    public static void handleRequest(ServerPlayer player, MobAbilityType abilityType, int chargeTicks) {
        MobStateAccess.get(player).ifPresent(data -> handleRequest(player, data, abilityType, chargeTicks));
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
        MobPsychicCrushAbility.tick(player, data, state);
        MobRepulsionWaveAbility.tick(player, data, state);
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
        state.crushState = null;
        state.repulsionState = null;
        state.implosionState = null;
        state.barrageState = null;
        state.slammedTargets.clear();
    }

    public static void cleanupForOwner(UUID ownerUuid) {
        OwnerState state = OWNER_STATES.remove(ownerUuid);
        if (state == null) {
            return;
        }

        MobTelekineticGrabAbility.cleanup(state);
        state.crushState = null;
        state.repulsionState = null;
        state.implosionState = null;
        state.barrageState = null;
        state.slammedTargets.clear();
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

    private static void handleRequest(ServerPlayer player, IMobPlayerData data, MobAbilityType abilityType, int chargeTicks) {
        if (!data.isMobActive()) {
            sendActionbar(player, "Psychic pressure is dormant. Danger, damage, and power use will raise your %.");
            return;
        }

        int effectivePercent = getEffectivePercent(data);
        if (!abilityType.isUnlockedAt(effectivePercent)) {
            sendActionbar(player, abilityType.getDisplayName() + " unlocks at " + abilityType.getRequiredPercent() + "%." );
            return;
        }

        OwnerState state = OWNER_STATES.computeIfAbsent(player.getUUID(), ignored -> new OwnerState());
        state.clearActionFeedback();

        boolean hadHeldMass = abilityType == MobAbilityType.TERRAIN_UPLIFT && MobTerrainUpliftAbility.hasHeldMass(player);
        int cooldown = state.getCooldown(abilityType);
        boolean bypassCooldown = abilityType == MobAbilityType.TERRAIN_UPLIFT && hadHeldMass;
        if (!bypassCooldown && cooldown > 0) {
            sendActionbar(player, abilityType.getDisplayName() + " is recovering for " + formatCooldown(cooldown) + ".");
            return;
        }

        boolean executed = switch (abilityType) {
            case TELEKINETIC_GRAB -> MobTelekineticGrabAbility.execute(player, data, state);
            case PSYCHIC_CRUSH -> MobPsychicCrushAbility.execute(player, data, state);
            case TERRAIN_UPLIFT -> MobTerrainUpliftAbility.execute(player, data, state, chargeTicks);
            case REPULSION_WAVE -> MobRepulsionWaveAbility.execute(player, data, state);
            case PSYCHIC_IMPLOSION -> MobPsychicImplosionAbility.execute(player, data, state);
            case PSYCHIC_BARRAGE -> MobPsychicBarrageAbility.execute(player, data, state);
        };

        String actionFeedback = state.consumeActionFeedback();
        if (!executed) {
            sendActionbar(player, actionFeedback != null ? actionFeedback : getFailureMessage(abilityType, state));
            if (state.isEmpty()) {
                OWNER_STATES.remove(player.getUUID());
            }
            return;
        }

        int cooldownTicks = abilityType == MobAbilityType.TERRAIN_UPLIFT
                ? MobTerrainUpliftAbility.getCooldownTicks(data, bypassCooldown)
                : getCooldownTicks(abilityType, data);
        state.setCooldown(abilityType, cooldownTicks);
        MobSurvivalProgressionService.onAbilityUsed(player, data, abilityType);

        if (actionFeedback != null) {
            sendActionbar(player, actionFeedback);
        }

        Determinant.LOGGER.debug("Mob ability {} executed by {}", abilityType.name(), player.getScoreboardName());
    }

    private static void sendActionbar(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }

    private static String formatCooldown(int ticks) {
        if (ticks <= 20) {
            return ticks + " ticks";
        }
        return String.format(Locale.ROOT, "%.1fs", ticks / 20.0D);
    }

    private static String getFailureMessage(MobAbilityType abilityType, OwnerState state) {
        return switch (abilityType) {
            case TELEKINETIC_GRAB -> state.grabState != null && !state.grabState.targets.isEmpty()
                    ? "Your current grip is already committed. Throw or slam what you hold first."
                    : "No valid target in front of you to seize.";
            case PSYCHIC_CRUSH -> state.crushState != null
                    ? "Psychic pressure is already folding inward."
                    : "Nothing close enough is under enough pressure to crush.";
            case TERRAIN_UPLIFT -> "No coherent terrain answered that pull.";
            case REPULSION_WAVE -> state.repulsionState != null
                    ? "Pressure is already coiling for release."
                    : "Nothing nearby is resisting you enough to repel.";
            case PSYCHIC_IMPLOSION -> state.implosionState != null
                    ? "Psychic Implosion is already active."
                    : "Space will not collapse there yet.";
            case PSYCHIC_BARRAGE -> state.barrageState != null
                    ? "Psychic Barrage is already underway."
                    : "No target is lined up for a barrage.";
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
        final List<SlammedTarget> slammedTargets = new ArrayList<>();
        private String actionFeedback;
        GrabState grabState;
        CrushState crushState;
        RepulsionState repulsionState;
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

        void setActionFeedback(String actionFeedback) {
            this.actionFeedback = actionFeedback;
        }

        private String consumeActionFeedback() {
            String message = actionFeedback;
            actionFeedback = null;
            return message;
        }

        private void clearActionFeedback() {
            actionFeedback = null;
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
            return cooldowns.isEmpty() && noGrabTargets && slammedTargets.isEmpty()
                    && crushState == null && repulsionState == null && implosionState == null && barrageState == null;
        }
    }

    static final class GrabState {
        final List<GrabbedTarget> targets = new ArrayList<>();
        final double holdDistance;
        int ageTicks;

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

    static final class SlammedTarget {
        final int entityId;
        final UUID entityUuid;
        final long expireGameTime;

        SlammedTarget(int entityId, UUID entityUuid, long expireGameTime) {
            this.entityId = entityId;
            this.entityUuid = entityUuid;
            this.expireGameTime = expireGameTime;
        }
    }

    static final class CrushState {
        final List<Integer> entityIds = new ArrayList<>();
        final boolean grabbedFollowUp;
        final double scale;
        final float damage;
        long releaseGameTime;

        CrushState(boolean grabbedFollowUp, double scale, float damage) {
            this.grabbedFollowUp = grabbedFollowUp;
            this.scale = scale;
            this.damage = damage;
        }
    }

    static final class RepulsionState {
        final double scale;
        long releaseGameTime;

        RepulsionState(double scale) {
            this.scale = scale;
        }
    }

    static final class ImplosionState {
        final Vec3 center;
        final double radius;
        final long warmupEndGameTime;
        final long expireGameTime;
        long nextPulseGameTime;
        boolean climaxTriggered;

        ImplosionState(Vec3 center, double radius, long warmupEndGameTime, long expireGameTime) {
            this.center = center;
            this.radius = radius;
            this.warmupEndGameTime = warmupEndGameTime;
            this.expireGameTime = expireGameTime;
            this.nextPulseGameTime = 0L;
        }
    }

    static final class BarrageState {
        final List<Integer> entityIds = new ArrayList<>();
        final int totalHits;
        int hitsRemaining;
        long nextHitGameTime;

        BarrageState(int hitsRemaining) {
            this.totalHits = hitsRemaining;
            this.hitsRemaining = hitsRemaining;
        }
    }
}