package com.example.examplemod.mob.server.debris;

import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.entity.MobDebrisEntity;
import com.example.examplemod.mob.entity.MobDebrisMode;
import com.example.examplemod.mob.server.MobExtractionPressureService;
import com.example.examplemod.mob.server.MobPsychicTuning;
import com.example.examplemod.mob.server.MobPsychicTuning.FieldZones;
import com.example.examplemod.mob.server.MobStateAccess;
import com.example.examplemod.mob.server.transform.MobQuestionPhase;
import com.example.examplemod.mob.server.transform.MobTransformationController;
import com.example.examplemod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class MobDebrisController {

    public static final int MAX_DEBRIS_ENTITIES = 80;
    public static final int MAX_ORBIT_DEBRIS = 40;
    public static final int MAX_LIFTED_ENTITIES = 20;
    private static final int PASSIVE_EXTRACTION_TIMEOUT = 20 * 30;
    private static final int QUESTION_STABLE_DEBRIS = 20;

    private static final Map<UUID, OwnerDebrisState> OWNER_STATES = new HashMap<>();

    private MobDebrisController() {}

    public static void tickOwner(ServerPlayer player, IMobPlayerData data) {
        OwnerDebrisState state = OWNER_STATES.computeIfAbsent(player.getUUID(), ignored -> new OwnerDebrisState());
        reconcileState(state);
        FieldZones zones = MobPsychicTuning.getFieldZones(data);
        MobQuestionPhase phase = MobTransformationController.getQuestionPhase(player);

        if (data.getMode() == MobPowerMode.QUESTION) {
            tickQuestionPresence(player, data, state, zones, phase);
            if (state.debris.isEmpty()) {
                OWNER_STATES.remove(player.getUUID());
            }
            return;
        }

        int targetOrbit = getTargetOrbitCount(data);
        if (targetOrbit <= 0) {
            cleanupForOwner(player);
            return;
        }

        if (state.orbitCount() != state.lastBalancedOrbitCount) {
            rebalanceOrbit(state);
        }

        int availableTotal = MAX_DEBRIS_ENTITIES - state.totalCount();
        int availableOrbit = Math.min(MAX_ORBIT_DEBRIS, targetOrbit) - state.orbitCount();
        if (availableTotal > 0 && availableOrbit > 0 && shouldAttemptExtraction(player, data, phase)) {
            ExtractionBand preferredBand = data.getPercent() >= 80 || data.getMode() == MobPowerMode.HUNDRED
                    ? ExtractionBand.PRIMARY
                    : data.getPercent() >= 40 ? ExtractionBand.TRANSITION : ExtractionBand.OUTER;
            int extractionBurst = data.getQualityPreset().profile().scalePassiveCount(data.getPercent() >= 80 ? 2 : 1, 1, 4);
            int requested = Math.min(extractionBurst, Math.min(availableTotal, availableOrbit));
            extractOrbitDebris(player, data, phase, state, requested, zones, preferredBand);
        }

        if (data.getMode() == MobPowerMode.HUNDRED) {
            suspendState(state);
        }

        if (state.orbitCount() != state.lastBalancedOrbitCount) {
            rebalanceOrbit(state);
        }
        if (state.debris.isEmpty()) {
            OWNER_STATES.remove(player.getUUID());
        }
    }

    public static int upliftTerrain(ServerPlayer player, int requested) {
        if (requested <= 0) {
            return 0;
        }

        OwnerDebrisState state = OWNER_STATES.computeIfAbsent(player.getUUID(), ignored -> new OwnerDebrisState());
        reconcileState(state);

        IMobPlayerData data = MobStateAccess.get(player).orElse(null);
        if (data == null) {
            return 0;
        }

        int spectacleRequested = data.getQualityPreset().profile().scaleCount(requested, 1, requested);
        int availableTotal = MAX_DEBRIS_ENTITIES - state.totalCount();
        int availableOrbit = MAX_ORBIT_DEBRIS - state.orbitCount();
        int allowed = Math.min(spectacleRequested, Math.min(availableTotal, availableOrbit));
        if (allowed <= 0) {
            return 0;
        }

        int extracted = extractOrbitDebris(
                player,
                data,
                MobTransformationController.getQuestionPhase(player),
                state,
                allowed,
                MobPsychicTuning.getFieldZones(data),
                ExtractionBand.PRIMARY
        );
        if (state.orbitCount() != state.lastBalancedOrbitCount) {
            rebalanceOrbit(state);
        }
        return extracted;
    }

    public static int getOwnedDebrisCount(ServerPlayer player) {
        OwnerDebrisState state = OWNER_STATES.get(player.getUUID());
        if (state == null) {
            return 0;
        }
        reconcileState(state);
        return state.totalCount();
    }

    public static int getOwnedOrbitingDebrisCount(ServerPlayer player) {
        OwnerDebrisState state = OWNER_STATES.get(player.getUUID());
        if (state == null) {
            return 0;
        }
        reconcileState(state);
        return state.orbitCount();
    }

    public static void cleanupForOwner(ServerPlayer player) {
        cleanupForOwner(player.getUUID());
    }

    public static void cleanupForOwner(UUID ownerUuid) {
        OwnerDebrisState state = OWNER_STATES.remove(ownerUuid);
        if (state == null) {
            return;
        }

        List<MobDebrisEntity> snapshot = new ArrayList<>(state.debris);
        for (MobDebrisEntity debris : snapshot) {
            if (debris != null && !debris.isRemoved()) {
                debris.discard();
            }
        }
        state.debris.clear();
        state.lastBalancedOrbitCount = 0;
    }

    public static void clearAll() {
        List<UUID> owners = new ArrayList<>(OWNER_STATES.keySet());
        for (UUID owner : owners) {
            cleanupForOwner(owner);
        }
    }

    public static void launchOwnedDebris(ServerPlayer player, Vec3 direction, double speed) {
        OwnerDebrisState state = OWNER_STATES.get(player.getUUID());
        if (state == null) {
            return;
        }

        Vec3 normalized = direction.lengthSqr() > 0.0001D ? direction.normalize() : player.getLookAngle().normalize();
        for (MobDebrisEntity debris : new ArrayList<>(state.debris)) {
            if (debris == null || debris.isRemoved()) {
                continue;
            }
            double verticalBoost = 0.10D + (player.getRandom().nextDouble() * 0.10D);
            debris.launch(normalized.scale(speed).add(0.0D, verticalBoost, 0.0D));
        }
        state.lastBalancedOrbitCount = -1;
    }

    public static int spawnImpactFragments(ServerPlayer player,
                                           Vec3 origin,
                                           Vec3 impactDirection,
                                           BlockState primaryState,
                                           BlockState secondaryState,
                                           BlockState accentState,
                                           int requested,
                                           double spread,
                                           double speedBase,
                                           float damageBase,
                                           int timeoutTicks) {
        if (requested <= 0) {
            return 0;
        }

        OwnerDebrisState state = OWNER_STATES.computeIfAbsent(player.getUUID(), ignored -> new OwnerDebrisState());
        reconcileState(state);

        int available = Math.max(0, MAX_DEBRIS_ENTITIES - state.totalCount());
        int allowed = Math.min(requested, available);
        if (allowed <= 0) {
            return 0;
        }

        ServerLevel level = player.serverLevel();
        Vec3 normalized = impactDirection.lengthSqr() > 0.0001D
                ? impactDirection.normalize()
                : player.getLookAngle().normalize();
        int spawned = 0;

        for (int i = 0; i < allowed; i++) {
            MobDebrisEntity debris = ModEntities.MOB_DEBRIS.get().create(level);
            if (debris == null) {
                continue;
            }

            BlockState stateForFragment = pickFragmentState(primaryState, secondaryState, accentState, i);
            double lateralAngle = (Math.PI * 2.0D * i) / Math.max(1, allowed);
            double randomLateral = 0.18D + (player.getRandom().nextDouble() * 0.20D);
            Vec3 lateral = new Vec3(Math.cos(lateralAngle) * randomLateral, 0.0D, Math.sin(lateralAngle) * randomLateral);
            Vec3 velocity = normalized.scale(speedBase + (i * 0.03D))
                    .add(lateral)
                    .add(0.0D, 0.18D + (player.getRandom().nextDouble() * 0.18D), 0.0D);
            Vec3 spawnPos = origin.add(
                    (player.getRandom().nextDouble() - 0.5D) * spread,
                    0.20D + (player.getRandom().nextDouble() * 0.40D),
                    (player.getRandom().nextDouble() - 0.5D) * spread
            );

            debris.setOwnerUuid(player.getUUID());
            debris.setStoredBlockState(stateForFragment);
            debris.setSpawnGameTime(level.getGameTime());
            debris.setTimeoutTicks(timeoutTicks);
            debris.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
            debris.configureImpactFragment(Math.max(0.0F, damageBase * (0.80F + (0.08F * i))), 1);
            debris.launch(velocity);

            if (!level.addFreshEntity(debris)) {
                continue;
            }

            state.debris.add(debris);
            spawned++;
        }

        return spawned;
    }

    public static void suspendOwnedDebris(ServerPlayer player) {
        OwnerDebrisState state = OWNER_STATES.get(player.getUUID());
        if (state == null) {
            return;
        }
        suspendState(state);
        state.lastBalancedOrbitCount = state.totalCount();
    }

    public static void resumeOwnedOrbit(ServerPlayer player) {
        OwnerDebrisState state = OWNER_STATES.get(player.getUUID());
        if (state == null) {
            return;
        }

        reconcileState(state);
        resumeOrbit(state);
        rebalanceOrbit(state);
    }

    public static void releaseOwnedDebris(ServerPlayer player) {
        OwnerDebrisState state = OWNER_STATES.get(player.getUUID());
        if (state == null) {
            return;
        }

        for (MobDebrisEntity debris : new ArrayList<>(state.debris)) {
            if (debris != null && !debris.isRemoved()) {
                debris.dropToFall();
            }
        }
        state.lastBalancedOrbitCount = -1;
    }

    public static void onDebrisRemoved(MobDebrisEntity debris) {
        UUID ownerUuid = debris.getOwnerUuid();
        if (ownerUuid == null) {
            return;
        }

        OwnerDebrisState state = OWNER_STATES.get(ownerUuid);
        if (state == null) {
            return;
        }

        state.debris.remove(debris);
        if (state.debris.isEmpty()) {
            OWNER_STATES.remove(ownerUuid);
        } else {
            state.lastBalancedOrbitCount = -1;
        }
    }

    private static void tickQuestionPresence(ServerPlayer player,
                                             IMobPlayerData data,
                                             OwnerDebrisState state,
                                             FieldZones zones,
                                             MobQuestionPhase phase) {
        int stableTargetBase = switch (phase) {
            case PRESSURE -> 10;
            case EXTRACTION_SURGE -> QUESTION_STABLE_DEBRIS + 6;
            case CATASTROPHIC_CONTROL -> QUESTION_STABLE_DEBRIS + 12;
            case AFTERMATH -> QUESTION_STABLE_DEBRIS - 4;
        };
        int stableTarget = data.getQualityPreset().profile().scaleOrbitCount(stableTargetBase, 8, MAX_DEBRIS_ENTITIES);
        int available = Math.min(stableTarget, MAX_DEBRIS_ENTITIES) - state.totalCount();
        if (available > 0 && shouldAttemptExtraction(player, data, phase)) {
            ExtractionBand preferredBand = phase == MobQuestionPhase.AFTERMATH ? ExtractionBand.OUTER : ExtractionBand.PRIMARY;
            int extractionBurstBase = switch (phase) {
                case PRESSURE -> 1;
                case EXTRACTION_SURGE -> 3;
                case CATASTROPHIC_CONTROL -> 2;
                case AFTERMATH -> 1;
            };
            int extractionBurst = data.getQualityPreset().profile().scalePassiveCount(extractionBurstBase, 1, 5);
            extractOrbitDebris(player, data, phase, state, Math.min(extractionBurst, available), zones, preferredBand);
        }

        if (phase == MobQuestionPhase.AFTERMATH) {
            resumeOrbit(state);
        } else {
            suspendState(state);
        }

        if (state.orbitCount() != state.lastBalancedOrbitCount) {
            rebalanceOrbit(state);
        }
    }

    private static int extractOrbitDebris(ServerPlayer player,
                                          IMobPlayerData data,
                                          MobQuestionPhase phase,
                                          OwnerDebrisState state,
                                          int requested,
                                          FieldZones zones,
                                          ExtractionBand preferredBand) {
        ServerLevel level = player.serverLevel();
        int extracted = 0;
        int attempts = 0;
        int maxAttempts = requested * 14;
        Vec3 ownerCenter = player.position();

        while (extracted < requested && attempts < maxAttempts) {
            attempts++;
            BlockPos pos = sampleCandidatePosition(player, zones, preferredBand);
            if (pos == null) {
                continue;
            }

            Vec3 sampleCenter = Vec3.atCenterOf(pos);
            double suitability = MobPsychicTuning.getExtractionSuitability(data, ownerCenter, sampleCenter);
            if (suitability <= 0.0D) {
                continue;
            }

            BlockState stateAtPos = level.getBlockState(pos);
            if (!isSafeLiftBlock(level, pos, stateAtPos, player, data)) {
                continue;
            }

            double cost = MobPsychicTuning.getDebrisExtractionCost(data, 1, suitability);
            if (!MobExtractionPressureService.tryConsume(player, data, phase, cost)) {
                break;
            }

            if (!level.destroyBlock(pos, false)) {
                continue;
            }

            MobDebrisEntity debris = ModEntities.MOB_DEBRIS.get().create(level);
            if (debris == null) {
                level.setBlock(pos, stateAtPos, 3);
                continue;
            }

            Vec3 spawnPos = sampleCenter.add(0.0D, 0.15D, 0.0D);
            debris.setOwnerUuid(player.getUUID());
            debris.setStoredBlockState(stateAtPos);
            debris.setSpawnGameTime(level.getGameTime());
            debris.setTimeoutTicks(PASSIVE_EXTRACTION_TIMEOUT);
            debris.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
            debris.setDebrisMode(MobDebrisMode.ORBIT);
            if (!level.addFreshEntity(debris)) {
                level.setBlock(pos, stateAtPos, 3);
                continue;
            }
            state.debris.add(debris);
            extracted++;
        }

        return extracted;
    }

    private static BlockPos sampleCandidatePosition(ServerPlayer player, FieldZones zones, ExtractionBand preferredBand) {
        ServerLevel level = player.serverLevel();
        double angle = player.getRandom().nextDouble() * (Math.PI * 2.0D);
        double radius = switch (preferredBand) {
            case PRIMARY -> zones.bandCenter() + ((player.getRandom().nextDouble() - 0.5D) * Math.max(1.5D, (zones.extractionOuterRadius() - zones.extractionInnerRadius()) * 0.85D));
            case TRANSITION -> zones.extractionInnerRadius() + (player.getRandom().nextDouble() * Math.max(1.25D, zones.extractionOuterRadius() - zones.innerRadius()));
            case OUTER -> zones.extractionOuterRadius() + (player.getRandom().nextDouble() * Math.max(1.25D, zones.outerRadius() - zones.extractionOuterRadius()));
        };
        radius = Mth.clamp(radius, zones.innerRadius() + 0.75D, zones.outerRadius());

        int x = Mth.floor(player.getX() + Math.cos(angle) * radius);
        int z = Mth.floor(player.getZ() + Math.sin(angle) * radius);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        if (y < level.getMinBuildHeight() + 1 || y > level.getMaxBuildHeight() - 2) {
            return null;
        }
        return new BlockPos(x, y, z);
    }

    private static boolean isSafeLiftBlock(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player, IMobPlayerData data) {
        if (state.isAir()) {
            return false;
        }
        if (state.hasBlockEntity()) {
            return false;
        }
        if (!state.getFluidState().isEmpty()) {
            return false;
        }
        if (state.getDestroySpeed(level, pos) < 0.0F) {
            return false;
        }
        if (state.getRenderShape() == RenderShape.INVISIBLE) {
            return false;
        }
        if (state.getCollisionShape(level, pos).isEmpty()) {
            return false;
        }
        if (!level.getBlockState(pos.above()).isAir() || !level.getFluidState(pos.above()).isEmpty()) {
            return false;
        }
        if (Math.abs(pos.getY() - player.blockPosition().getY()) > 10) {
            return false;
        }
        return !MobPsychicTuning.isInsideProtectedZone(data, player.position(), Vec3.atCenterOf(pos));
    }

    private static boolean shouldAttemptExtraction(ServerPlayer player, IMobPlayerData data, MobQuestionPhase phase) {
        long base = switch (data.getMode()) {
            case QUESTION -> switch (phase) {
                case PRESSURE -> 18L;
                case EXTRACTION_SURGE -> 8L;
                case CATASTROPHIC_CONTROL -> 10L;
                case AFTERMATH -> 16L;
            };
            case HUNDRED -> 9L;
            case NORMAL -> data.getPercent() >= 80 ? 12L : data.getPercent() >= 60 ? 14L : 18L;
        };
        long cadence = data.getQualityPreset().profile().scaleCadence(base, 5L);
        return Math.floorMod(player.tickCount + player.getId(), (int) cadence) == 0;
    }

    private static int getTargetOrbitCount(IMobPlayerData data) {
        int percent = data.getPercent();
        int base;
        if (percent >= 100) {
            base = 16;
        } else if (percent >= 80) {
            base = 12;
        } else if (percent >= 60) {
            base = 8;
        } else if (percent >= 40) {
            base = 5;
        } else if (percent >= 20) {
            base = 2;
        } else {
            base = 0;
        }
        return data.getQualityPreset().profile().scaleOrbitCount(base, 0, MAX_ORBIT_DEBRIS);
    }

    private static BlockState pickFragmentState(BlockState primaryState,
                                                BlockState secondaryState,
                                                BlockState accentState,
                                                int index) {
        if (!accentState.isAir() && index % 5 == 0) {
            return accentState;
        }
        if (!secondaryState.isAir() && index % 3 == 0) {
            return secondaryState;
        }
        return primaryState;
    }

    private static void reconcileState(OwnerDebrisState state) {
        Iterator<MobDebrisEntity> iterator = state.debris.iterator();
        while (iterator.hasNext()) {
            MobDebrisEntity debris = iterator.next();
            if (debris == null || debris.isRemoved()) {
                iterator.remove();
            }
        }

        if (state.debris.isEmpty()) {
            state.lastBalancedOrbitCount = 0;
        }
    }

    private static void suspendState(OwnerDebrisState state) {
        for (MobDebrisEntity debris : new ArrayList<>(state.debris)) {
            if (debris != null && !debris.isRemoved()) {
                debris.suspendAtCurrentPosition();
            }
        }
    }

    private static void resumeOrbit(OwnerDebrisState state) {
        for (MobDebrisEntity debris : new ArrayList<>(state.debris)) {
            if (debris != null && !debris.isRemoved()) {
                debris.setDebrisMode(MobDebrisMode.ORBIT);
            }
        }
        state.lastBalancedOrbitCount = -1;
    }

    private static void rebalanceOrbit(OwnerDebrisState state) {
        List<MobDebrisEntity> orbiting = new ArrayList<>();
        for (MobDebrisEntity debris : state.debris) {
            if (debris != null && !debris.isRemoved() && debris.getDebrisMode() == MobDebrisMode.ORBIT) {
                orbiting.add(debris);
            }
        }

        int count = Math.min(orbiting.size(), MAX_ORBIT_DEBRIS);
        if (count == 0) {
            state.lastBalancedOrbitCount = 0;
            return;
        }

        for (int i = 0; i < count; i++) {
            MobDebrisEntity debris = orbiting.get(i);
            double phase = (Math.PI * 2.0D * i) / count;
            double radius = 2.6D + ((i % 4) * 0.40D) + (count * 0.03D);
            double height = 0.55D + ((i % 3) * 0.28D) - 0.20D;
            float speed = 0.030F + ((i % 5) * 0.002F);
            debris.configureOrbit(radius, speed, phase, height);
        }

        state.lastBalancedOrbitCount = count;
    }

    private enum ExtractionBand {
        PRIMARY,
        TRANSITION,
        OUTER
    }

    private static final class OwnerDebrisState {
        private final Set<MobDebrisEntity> debris = new LinkedHashSet<>();
        private int lastBalancedOrbitCount = -1;

        private int totalCount() {
            return debris.size();
        }

        private int orbitCount() {
            int count = 0;
            for (MobDebrisEntity debrisEntity : debris) {
                if (debrisEntity != null && !debrisEntity.isRemoved() && debrisEntity.getDebrisMode() == MobDebrisMode.ORBIT) {
                    count++;
                }
            }
            return count;
        }
    }
}