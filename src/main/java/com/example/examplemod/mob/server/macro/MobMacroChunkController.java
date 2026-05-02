package com.example.examplemod.mob.server.macro;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.entity.MobMacroChunkEntity;
import com.example.examplemod.mob.entity.MobMacroWorldPattern;
import com.example.examplemod.mob.fx.MobCinematicEvent;
import com.example.examplemod.mob.server.MobExtractionPressureService;
import com.example.examplemod.mob.server.MobPsychicFieldService;
import com.example.examplemod.mob.server.MobStateAccess;
import com.example.examplemod.mob.server.MobPsychicTuning;
import com.example.examplemod.mob.server.MobPsychicTuning.FieldZones;
import com.example.examplemod.mob.server.ability.MobAbilityRouter;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import com.example.examplemod.mob.server.debris.MobDebrisController;
import com.example.examplemod.mob.server.transform.MobQuestionPhase;
import com.example.examplemod.mob.server.transform.MobTransformationController;
import com.example.examplemod.network.ModNetworking;
import com.example.examplemod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class MobMacroChunkController {

    private static final int MAX_ACTIVE_MACRO_CHUNKS = 64;
    private static final int MAX_CANDIDATE_BLOCKS = 6144;
    private static final boolean DEBUG_DIAGNOSTICS = true;
    private static final long HUNDRED_OPENING_DURATION_TICKS = 20L * 7L;
    private static final long HUNDRED_LAUNCH_LOCK_TICKS = 20L * 4L;
    private static final long QUESTION_OPENING_DURATION_TICKS = 20L * 9L;
    private static final long QUESTION_LAUNCH_LOCK_TICKS = 20L * 2L;
    private static final Map<UUID, OwnerState> OWNER_STATES = new HashMap<>();

    private MobMacroChunkController() {}

    public record ActivationResult(boolean success, String message) {
        public static ActivationResult success(String message) {
            return new ActivationResult(true, message);
        }

        public static ActivationResult failure(String message) {
            return new ActivationResult(false, message);
        }
    }

    private record AutonomousSampleAttempt(MassSample sample, ChunkProfile profile, String failureReason) {
        private static AutonomousSampleAttempt success(MassSample sample, ChunkProfile profile) {
            return new AutonomousSampleAttempt(sample, profile, null);
        }

        private static AutonomousSampleAttempt failure(String failureReason) {
            return new AutonomousSampleAttempt(null, null, failureReason);
        }

        private boolean success() {
            return sample != null && profile != null;
        }
    }

    public static void tickOwner(ServerPlayer player, IMobPlayerData data) {
        OwnerState state = OWNER_STATES.get(player.getUUID());
        boolean keepAutonomous = data.getMode() == MobPowerMode.QUESTION
                || data.getMode() == MobPowerMode.HUNDRED
                || shouldPassivePresence(data);
        if (state == null) {
            if (!keepAutonomous) {
                return;
            }
            state = OWNER_STATES.computeIfAbsent(player.getUUID(), ignored -> new OwnerState());
        }

        reconcileState(state);
        discardInvalidAutonomous(state, keepAutonomous);

        MobQuestionPhase phase = MobTransformationController.getQuestionPhase(player);
        handleModeTransition(player, data, state, phase);
        if (data.getMode() == MobPowerMode.HUNDRED) {
            tickHundredHelix(player, data, state, phase);
        } else if (data.getMode() == MobPowerMode.QUESTION) {
            tickQuestionCatastrophe(player, data, state, phase);
        } else if (shouldPassivePresence(data)) {
            tickPassivePresence(player, data, state, phase);
        }

        tickStormInteractions(player, data, state, phase);
        emitRuntimeDiagnostics(player, data, state, phase);
        if (state.chunks.isEmpty()) {
            OWNER_STATES.remove(player.getUUID());
        }
    }

    public static ActivationResult activate(ServerPlayer player, IMobPlayerData data, int chargeTicks) {
        OwnerState state = OWNER_STATES.computeIfAbsent(player.getUUID(), ignored -> new OwnerState());
        reconcileState(state);

        MobMacroChunkEntity held = findHeldChunk(state, false);
        if (held != null) {
            return launchControlledChunk(player, data, held)
                    ? ActivationResult.success("Landmass hurled. Tear out another section when you are ready.")
                    : ActivationResult.failure("The suspended terrain slips before it can launch.");
        }

        if (state.controlledCount() >= getControlledChunkCap(data)) {
            return ActivationResult.failure("Your psychic grip is saturated. Launch the terrain you already hold first.");
        }
        if (state.chunks.size() >= getTotalChunkCap(data)) {
            return ActivationResult.failure("Too much terrain is already under pressure. Release some mass before tearing out more.");
        }

        return liftControlledChunk(player, data, state, chargeTicks, MobTransformationController.getQuestionPhase(player));
    }

    public static boolean hasHeldChunk(ServerPlayer player) {
        OwnerState state = OWNER_STATES.get(player.getUUID());
        if (state == null) {
            return false;
        }
        reconcileState(state);
        return findHeldChunk(state, false) != null;
    }

    public static int getAutonomousChunkCount(ServerPlayer player) {
        OwnerState state = OWNER_STATES.get(player.getUUID());
        if (state == null) {
            return 0;
        }
        reconcileState(state);
        return autonomousCount(state);
    }

    public static void cleanupForOwner(ServerPlayer player) {
        cleanupForOwner(player.getUUID());
    }

    public static void cleanupForOwner(UUID ownerUuid) {
        OwnerState state = OWNER_STATES.remove(ownerUuid);
        if (state == null) {
            return;
        }
        for (MobMacroChunkEntity chunk : new ArrayList<>(state.chunks)) {
            if (chunk != null && !chunk.isRemoved()) {
                chunk.discard();
            }
        }
        state.chunks.clear();
    }

    public static void clearAll() {
        for (UUID owner : new ArrayList<>(OWNER_STATES.keySet())) {
            cleanupForOwner(owner);
        }
    }

    public static void onChunkRemoved(MobMacroChunkEntity chunk) {
        UUID ownerUuid = chunk.getOwnerUuid();
        if (ownerUuid == null) {
            return;
        }
        OwnerState state = OWNER_STATES.get(ownerUuid);
        if (state == null) {
            return;
        }
        state.chunks.remove(chunk);
        if (state.chunks.isEmpty()) {
            OWNER_STATES.remove(ownerUuid);
        }
    }

    public static void handleImpactCascade(ServerPlayer player,
                                           MobMacroChunkEntity chunk,
                                           Vec3 origin,
                                           Vec3 impactMotion) {
        int fragmentCount = getImpactFragmentCount(chunk);
        if (fragmentCount > 0) {
            MobDebrisController.spawnImpactFragments(
                    player,
                    origin,
                    impactMotion,
                    chunk.getPrimaryBlockState(),
                    chunk.getSecondaryBlockState(),
                    chunk.getAccentBlockState(),
                    fragmentCount,
                    Math.max(0.9D, chunk.getLogicalMaxSpan() * 0.18D),
                    0.24D + (chunk.getImpactStrength() * 0.18D),
                    Math.max(1.0F, chunk.getImpactStrength() * 1.35F),
                    20 * 4
            );
        }

        applyTerrainAftermath(player, origin, chunk);
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.TERRAIN_IMPACT,
                Math.min(1.18F, 0.50F + (chunk.getImpactStrength() * 0.14F) + ((float) Math.cbrt(chunk.getMassBlockCount()) * 0.05F)));
    }

    private static void handleModeTransition(ServerPlayer player,
                                             IMobPlayerData data,
                                             OwnerState state,
                                             MobQuestionPhase phase) {
        MobPowerMode mode = data.getMode();
        if (mode != state.lastMode) {
            if (mode == MobPowerMode.HUNDRED) {
                startHundredOpeningWave(player, data, state);
            } else if (mode == MobPowerMode.QUESTION) {
                startQuestionOpeningWave(player, data, state, phase);
            } else {
                clearOpeningWindows(state);
            }
            state.lastMode = mode;
        }

        if (mode == MobPowerMode.QUESTION) {
            if (phase != state.lastQuestionPhase) {
                if (phase == MobQuestionPhase.EXTRACTION_SURGE || phase == MobQuestionPhase.CATASTROPHIC_CONTROL) {
                    triggerQuestionSurgeWave(player, data, state, phase);
                }
                state.lastQuestionPhase = phase;
            }
        } else {
            state.lastQuestionPhase = MobQuestionPhase.PRESSURE;
        }

        if (mode != MobPowerMode.HUNDRED) {
            state.hundredOpeningEndGameTime = 0L;
            state.hundredLaunchLockEndGameTime = 0L;
        }
        if (mode != MobPowerMode.QUESTION) {
            state.questionOpeningEndGameTime = 0L;
            state.questionLaunchLockEndGameTime = 0L;
        }
    }

    private static void clearOpeningWindows(OwnerState state) {
        state.hundredOpeningEndGameTime = 0L;
        state.hundredLaunchLockEndGameTime = 0L;
        state.questionOpeningEndGameTime = 0L;
        state.questionLaunchLockEndGameTime = 0L;
    }

    private static void startHundredOpeningWave(ServerPlayer player, IMobPlayerData data, OwnerState state) {
        long gameTime = player.level().getGameTime();
        state.hundredEntryGameTime = gameTime;
        state.hundredEntryRemovedBlocks = 0L;
        state.hundredOpeningEndGameTime = gameTime + HUNDRED_OPENING_DURATION_TICKS;
        state.hundredLaunchLockEndGameTime = gameTime + HUNDRED_LAUNCH_LOCK_TICKS;
        state.nextHundredSpawnGameTime = gameTime;
        state.nextHundredLaunchGameTime = state.hundredLaunchLockEndGameTime;

        int targetActive = getHundredOpeningTarget(data);
        int seeded = seedHundredOpeningWave(player, data, state, targetActive);
        emitWaveDiagnostics(player, state, "100%_ENTRY", seeded, targetActive);
    }

    private static void startQuestionOpeningWave(ServerPlayer player,
                                                 IMobPlayerData data,
                                                 OwnerState state,
                                                 MobQuestionPhase phase) {
        long gameTime = player.level().getGameTime();
        state.questionEntryGameTime = gameTime;
        state.questionEntryRemovedBlocks = 0L;
        state.questionOpeningEndGameTime = gameTime + QUESTION_OPENING_DURATION_TICKS;
        state.questionLaunchLockEndGameTime = gameTime + QUESTION_LAUNCH_LOCK_TICKS;
        state.nextQuestionSpawnGameTime = gameTime;
        state.nextQuestionLaunchGameTime = state.questionLaunchLockEndGameTime;

        int targetActive = getQuestionOpeningTarget(data);
        int seeded = seedQuestionOpeningWave(player, data, state, targetActive);
        emitWaveDiagnostics(player, state, "???_ENTRY_" + phase.name(), seeded, targetActive);
    }

    private static void triggerQuestionSurgeWave(ServerPlayer player,
                                                 IMobPlayerData data,
                                                 OwnerState state,
                                                 MobQuestionPhase phase) {
        int targetActive = Math.min(MAX_ACTIVE_MACRO_CHUNKS,
                Math.max(getQuestionDesiredActive(data, phase, false), autonomousCount(state) + (phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 10 : 6)));
        int seeded = seedQuestionPhaseWave(player, data, state, phase, targetActive);
        if (seeded > 0) {
            emitWaveDiagnostics(player, state, "???_" + phase.name(), seeded, targetActive);
        }
    }

    private static int seedHundredOpeningWave(ServerPlayer player, IMobPlayerData data, OwnerState state, int targetActive) {
        int seeded = 0;
        int attempts = Math.max(14, (targetActive - autonomousCount(state)) * 3);
        for (int i = 0; i < attempts && autonomousCount(state) < targetActive; i++) {
            if (liftStormChunk(player, data, state, MobPsychicTuning.CATASTROPHIC_CHARGE_TICKS,
                    MobQuestionPhase.PRESSURE, buildHundredOpeningProfile(data, state), true)) {
                seeded++;
            }
        }
        return seeded;
    }

    private static int seedQuestionOpeningWave(ServerPlayer player, IMobPlayerData data, OwnerState state, int targetActive) {
        int seeded = 0;
        int attempts = Math.max(16, (targetActive - autonomousCount(state)) * 3);
        for (int i = 0; i < attempts && autonomousCount(state) < targetActive; i++) {
            if (liftStormChunk(player, data, state, MobPsychicTuning.CATASTROPHIC_CHARGE_TICKS,
                    MobQuestionPhase.PRESSURE, buildQuestionOpeningProfile(data), true)) {
                seeded++;
            }
        }
        return seeded;
    }

    private static int seedQuestionPhaseWave(ServerPlayer player,
                                             IMobPlayerData data,
                                             OwnerState state,
                                             MobQuestionPhase phase,
                                             int targetActive) {
        int seeded = 0;
        int attempts = Math.max(10, (targetActive - autonomousCount(state)) * 2);
        for (int i = 0; i < attempts && autonomousCount(state) < targetActive; i++) {
            if (liftStormChunk(player, data, state, getQuestionChargeTicks(data, phase),
                    phase, buildQuestionCatastropheProfile(data, phase), false)) {
                seeded++;
            }
        }
        return seeded;
    }

    private static boolean liftStormChunk(ServerPlayer player,
                                          IMobPlayerData data,
                                          OwnerState state,
                                          int chargeTicks,
                                          MobQuestionPhase phase,
                                          ChunkProfile profile,
                                          boolean opening) {
        MassSample excavationSample = collectStormExcavationSample(player, data, state, profile, opening, phase);
        if (excavationSample != null) {
            boolean spawned = spawnSampledChunk(player, state, excavationSample, profile, true);
            logAutonomousSpawn(player, profile.worldPattern, spawned,
                    spawned
                            ? String.format("excavated blocks=%d span=%d", excavationSample.blockCount,
                            Math.max(excavationSample.sizeX, Math.max(excavationSample.sizeY, excavationSample.sizeZ)))
                            : "excavated terrain tear-out failed");
            return spawned;
        }
        return liftChunkWithProfile(player, data, state, chargeTicks, phase, profile, true);
    }

    private static MassSample collectStormExcavationSample(ServerPlayer player,
                                                           IMobPlayerData data,
                                                           OwnerState state,
                                                           ChunkProfile profile,
                                                           boolean opening,
                                                           MobQuestionPhase phase) {
        ServerLevel level = player.serverLevel();
        BlockPos columnCenter = resolveStormExcavationColumn(player, data, state, profile, opening, phase);
        if (columnCenter == null) {
            return null;
        }

        int patchRadius = data.getMode() == MobPowerMode.HUNDRED
                ? (opening ? 18 : 14)
                : phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 18 : opening ? 15 : 12;
        int basinTargetY = player.blockPosition().getY() - (data.getMode() == MobPowerMode.HUNDRED ? (opening ? 6 : 4) : opening ? 8 : 6);
        int maxDepth = data.getMode() == MobPowerMode.HUNDRED
                ? (opening ? 20 : 14)
                : phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 24 : opening ? 20 : 16;

        LinkedHashMap<BlockPos, BlockState> selected = new LinkedHashMap<>();
        int columnsUsed = 0;
        for (BlockPos column : collectExcavationColumns(columnCenter, patchRadius)) {
            if (selected.size() >= profile.maxBlocks) {
                break;
            }
            if (!level.hasChunkAt(column)) {
                continue;
            }
            int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ()) - 1;
            if (topY <= basinTargetY + 1) {
                continue;
            }

            int roughness = data.getMode() == MobPowerMode.QUESTION ? 3 : 2;
            int targetTop = basinTargetY + Mth.floor((float) (Math.sin((column.getX() * 0.13D) + (column.getZ() * 0.09D)) * roughness));
            int minY = Math.max(level.getMinBuildHeight() + 1, targetTop);
            int depthBudget = Math.min(topY - minY + 1, maxDepth + player.getRandom().nextInt(data.getMode() == MobPowerMode.QUESTION ? 7 : 5));
            int removedInColumn = 0;
            for (int y = topY; y >= minY && removedInColumn < depthBudget && selected.size() < profile.maxBlocks; y--) {
                BlockPos pos = new BlockPos(column.getX(), y, column.getZ());
                BlockState blockState = level.getBlockState(pos);
                if (!isStormExcavationBlock(level, pos, blockState, player)) {
                    if (removedInColumn > 0 && !blockState.isAir()) {
                        break;
                    }
                    continue;
                }
                selected.putIfAbsent(pos.immutable(), blockState);
                if (selected.containsKey(pos)) {
                    removedInColumn++;
                }
            }
            if (removedInColumn > 0) {
                columnsUsed++;
            }
        }

        int minimumBlocks = Math.max(96, Math.min(profile.maxBlocks, opening ? profile.minBlocks : Math.max(72, profile.minBlocks / 2)));
        if (selected.size() < minimumBlocks || columnsUsed < Math.max(8, patchRadius - 3)) {
            return null;
        }
        return buildMassSample(player, selected);
    }

    private static BlockPos resolveStormExcavationColumn(ServerPlayer player,
                                                         IMobPlayerData data,
                                                         OwnerState state,
                                                         ChunkProfile profile,
                                                         boolean opening,
                                                         MobQuestionPhase phase) {
        ServerLevel level = player.serverLevel();
        double baseAngle = data.getMode() == MobPowerMode.HUNDRED
                ? (state.autonomousSpawnIndex * 0.52D) + (player.getRandom().nextDouble() * 0.24D)
                : player.getRandom().nextDouble() * (Math.PI * 2.0D);
        double minRadius = data.getMode() == MobPowerMode.HUNDRED
                ? (opening ? 26.0D : 18.0D)
                : phase == MobQuestionPhase.AFTERMATH ? 22.0D : 16.0D;
        double maxRadius = data.getMode() == MobPowerMode.HUNDRED
                ? Math.min(profile.sampleMaxRadius, opening ? 112.0D : 144.0D)
                : Math.min(profile.sampleMaxRadius, phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 118.0D : opening ? 96.0D : 82.0D);
        double radiusMix = data.getMode() == MobPowerMode.HUNDRED
                ? player.getRandom().nextDouble()
                : Math.pow(player.getRandom().nextDouble(), 0.72D);
        for (double angleOffset : new double[]{0.0D, 0.45D, -0.45D, 0.90D, -0.90D}) {
            double angle = baseAngle + angleOffset;
            double radius = Mth.lerp(radiusMix, minRadius, maxRadius);
            int x = Mth.floor(player.getX() + (Math.cos(angle) * radius));
            int z = Mth.floor(player.getZ() + (Math.sin(angle) * radius));
            BlockPos probe = new BlockPos(x, player.blockPosition().getY(), z);
            if (!level.hasChunkAt(probe)) {
                continue;
            }
            int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            if (topY <= level.getMinBuildHeight() + 1) {
                continue;
            }
            return new BlockPos(x, topY, z);
        }
        return null;
    }

    private static List<BlockPos> collectExcavationColumns(BlockPos center, int patchRadius) {
        List<BlockPos> columns = new ArrayList<>();
        int radiusSq = patchRadius * patchRadius;
        for (int dx = -patchRadius; dx <= patchRadius; dx++) {
            for (int dz = -patchRadius; dz <= patchRadius; dz++) {
                if ((dx * dx) + (dz * dz) > radiusSq) {
                    continue;
                }
                columns.add(new BlockPos(center.getX() + dx, center.getY(), center.getZ() + dz));
            }
        }
        columns.sort(Comparator.comparingDouble(pos -> horizontalDistanceSq(Vec3.atCenterOf(pos), Vec3.atCenterOf(center))));
        return columns;
    }

    private static boolean isStormExcavationBlock(ServerLevel level,
                                                  BlockPos pos,
                                                  BlockState state,
                                                  ServerPlayer player) {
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
        return player.position().distanceToSqr(Vec3.atCenterOf(pos)) >= 16.0D;
    }
    private static boolean isHundredOpeningActive(OwnerState state, long gameTime) {
        return gameTime < state.hundredOpeningEndGameTime;
    }

    private static boolean isQuestionOpeningActive(OwnerState state, long gameTime) {
        return gameTime < state.questionOpeningEndGameTime;
    }

    private static int getHundredOpeningTarget(IMobPlayerData data) {
        int base = 34 + Mth.floor((float) (MobAbilityRouter.getPowerScale(data) * 20.0D));
        return Math.min(MAX_ACTIVE_MACRO_CHUNKS,
                data.getQualityPreset().profile().scalePassiveCount(base, 26, MAX_ACTIVE_MACRO_CHUNKS));
    }

    private static int getHundredDesiredActive(IMobPlayerData data, boolean opening) {
        int base = opening
                ? 34 + Mth.floor((float) (MobAbilityRouter.getPowerScale(data) * 20.0D))
                : 24 + Mth.floor((float) (MobAbilityRouter.getPowerScale(data) * 14.0D));
        return Math.min(MAX_ACTIVE_MACRO_CHUNKS,
                data.getQualityPreset().profile().scalePassiveCount(base, 18, MAX_ACTIVE_MACRO_CHUNKS));
    }

    private static int getQuestionOpeningTarget(IMobPlayerData data) {
        int base = 48 + Mth.floor((float) (MobAbilityRouter.getPowerScale(data) * 24.0D));
        return Math.min(MAX_ACTIVE_MACRO_CHUNKS,
                data.getQualityPreset().profile().scalePassiveCount(base, 32, MAX_ACTIVE_MACRO_CHUNKS));
    }

    private static int getQuestionDesiredActive(IMobPlayerData data, MobQuestionPhase phase, boolean opening) {
        int base = switch (phase) {
            case PRESSURE -> 24;
            case EXTRACTION_SURGE -> 38 + Mth.floor((float) (MobAbilityRouter.getPowerScale(data) * 8.0D));
            case CATASTROPHIC_CONTROL -> 48 + Mth.floor((float) (MobAbilityRouter.getPowerScale(data) * 12.0D));
            case AFTERMATH -> 28 + Mth.floor((float) (MobAbilityRouter.getPowerScale(data) * 6.0D));
        };
        int scaled = Math.min(MAX_ACTIVE_MACRO_CHUNKS,
                data.getQualityPreset().profile().scalePassiveCount(base, 24, MAX_ACTIVE_MACRO_CHUNKS));
        return opening ? Math.max(scaled, getQuestionOpeningTarget(data)) : scaled;
    }

    private static void tickHundredHelix(ServerPlayer player, IMobPlayerData data, OwnerState state, MobQuestionPhase phase) {
        long gameTime = player.level().getGameTime();
        boolean opening = isHundredOpeningActive(state, gameTime);
        int desiredActive = getHundredDesiredActive(data, opening);

        if (gameTime >= state.nextHundredSpawnGameTime && autonomousCount(state) < desiredActive) {
            int attempts = opening ? Math.min(14, Math.max(4, desiredActive - autonomousCount(state))) : 4;
            int seeded = 0;
            for (int i = 0; i < attempts && autonomousCount(state) < desiredActive; i++) {
                boolean lifted = liftStormChunk(player, data, state, MobPsychicTuning.CATASTROPHIC_CHARGE_TICKS,
                        phase, opening ? buildHundredOpeningProfile(data, state) : buildHundredHelixProfile(data, state), opening);
                if (lifted) {
                    seeded++;
                    if (!opening && seeded >= 2) {
                        break;
                    }
                }
            }
            state.nextHundredSpawnGameTime = gameTime + (seeded > 0
                    ? (opening ? getHundredOpeningSpawnCadence(data) : getHundredSpawnCadence(data))
                    : 1L);
        }

        if (gameTime >= state.nextHundredLaunchGameTime
                && gameTime >= state.hundredLaunchLockEndGameTime
                && autonomousCount(state) >= Math.max(opening ? 24 : 18, desiredActive - (opening ? 2 : 5))) {
            MobMacroChunkEntity held = findStormLaunchCandidate(state, true);
            if (held != null) {
                boolean launched = launchHelixChunk(player, data, held);
                state.nextHundredLaunchGameTime = gameTime + (launched
                        ? (opening ? getHundredOpeningLaunchCadence(data) : getHundredLaunchCadence(data))
                        : 4L);
            }
        }
    }

    private static void tickQuestionCatastrophe(ServerPlayer player, IMobPlayerData data, OwnerState state, MobQuestionPhase phase) {
        long gameTime = player.level().getGameTime();
        boolean opening = isQuestionOpeningActive(state, gameTime);
        int desiredActive = getQuestionDesiredActive(data, phase, opening);

        if (gameTime >= state.nextQuestionSpawnGameTime && autonomousCount(state) < desiredActive) {
            int attempts = opening
                    ? Math.min(16, Math.max(5, desiredActive - autonomousCount(state)))
                    : (phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 6 : 4);
            int seeded = 0;
            for (int i = 0; i < attempts && autonomousCount(state) < desiredActive; i++) {
                boolean lifted = liftStormChunk(player, data, state, getQuestionChargeTicks(data, phase), phase,
                        opening ? buildQuestionOpeningProfile(data) : buildQuestionCatastropheProfile(data, phase), opening);
                if (lifted) {
                    seeded++;
                    if (!opening && phase != MobQuestionPhase.CATASTROPHIC_CONTROL && seeded >= 2) {
                        break;
                    }
                }
            }
            state.nextQuestionSpawnGameTime = gameTime + (seeded > 0
                    ? (opening ? getQuestionOpeningSpawnCadence(data) : getQuestionSpawnCadence(data, phase))
                    : 1L);
        }

        if (phase != MobQuestionPhase.PRESSURE
                && gameTime >= state.nextQuestionLaunchGameTime
                && gameTime >= state.questionLaunchLockEndGameTime) {
            int launches = switch (phase) {
                case EXTRACTION_SURGE -> opening ? 4 : 3;
                case CATASTROPHIC_CONTROL -> opening ? 6 : 5;
                case AFTERMATH -> 2;
                case PRESSURE -> 0;
            };
            boolean launchedAny = false;
            for (int i = 0; i < launches; i++) {
                MobMacroChunkEntity held = findStormLaunchCandidate(state, true);
                if (held == null) {
                    break;
                }
                LivingEntity target = phase == MobQuestionPhase.AFTERMATH ? null : acquireQuestionTarget(player, data);
                if (launchQuestionChunk(player, data, held, target, phase)) {
                    launchedAny = true;
                }
            }
            state.nextQuestionLaunchGameTime = gameTime + (launchedAny
                    ? (opening ? getQuestionOpeningLaunchCadence(data, phase) : getQuestionLaunchCadence(data, phase))
                    : 3L);
        }
    }
    private static void tickPassivePresence(ServerPlayer player, IMobPlayerData data, OwnerState state, MobQuestionPhase phase) {
        long gameTime = player.level().getGameTime();
        int desiredAutonomousBase = data.getPercent() >= 95 ? 2 : 1;
        int desiredAutonomous = Math.min(MAX_ACTIVE_MACRO_CHUNKS - Math.min(1, state.controlledCount()),
                data.getQualityPreset().profile().scalePassiveCount(desiredAutonomousBase, 0, 2));
        if (desiredAutonomous <= 0) {
            return;
        }

        if (gameTime >= state.nextPassiveSpawnGameTime && autonomousCount(state) < desiredAutonomous) {
            boolean lifted = liftChunk(player, data, true, state, getPassivePresenceChargeTicks(data), phase);
            state.nextPassiveSpawnGameTime = gameTime + (lifted ? getPassiveSpawnCadence(data) : 26L);
        }
    }

    private static void tickStormInteractions(ServerPlayer player, IMobPlayerData data, OwnerState state, MobQuestionPhase phase) {
        if (autonomousCount(state) < 2) {
            return;
        }

        long gameTime = player.level().getGameTime();
        long cadence = switch (data.getMode()) {
            case HUNDRED -> 12L;
            case QUESTION -> phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 5L : phase == MobQuestionPhase.EXTRACTION_SURGE ? 7L : 10L;
            case NORMAL -> 18L;
        };
        if (gameTime < state.nextStormCollisionGameTime) {
            return;
        }
        state.nextStormCollisionGameTime = gameTime + cadence;

        List<MobMacroChunkEntity> held = new ArrayList<>();
        for (MobMacroChunkEntity chunk : state.chunks) {
            if (chunk != null && !chunk.isRemoved() && chunk.isAutonomous() && chunk.isHeldState()) {
                held.add(chunk);
            }
        }
        held.sort(Comparator.comparingInt(MobMacroChunkEntity::getMassBlockCount).reversed());

        int checkedPairs = 0;
        for (int i = 0; i < held.size(); i++) {
            for (int j = i + 1; j < held.size(); j++) {
                MobMacroChunkEntity first = held.get(i);
                MobMacroChunkEntity second = held.get(j);
                double threshold = 6.0D + (first.getLogicalMaxSpan() * 0.75D) + (second.getLogicalMaxSpan() * 0.75D);
                if (first.position().distanceToSqr(second.position()) > (threshold * threshold)) {
                    continue;
                }

                Vec3 midpoint = first.position().add(second.position()).scale(0.5D);
                Vec3 burstDirection = second.position().subtract(first.position());
                if (burstDirection.lengthSqr() < 0.0001D) {
                    burstDirection = player.getLookAngle();
                }
                int fragments = data.getMode() == MobPowerMode.QUESTION
                        ? (phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 8 : 5)
                        : 4;
                MobDebrisController.spawnImpactFragments(
                        player,
                        midpoint,
                        burstDirection,
                        first.getPrimaryBlockState(),
                        second.getSecondaryBlockState(),
                        first.getAccentBlockState(),
                        fragments,
                        Math.max(2.0D, (first.getLogicalMaxSpan() + second.getLogicalMaxSpan()) * 0.30D),
                        data.getMode() == MobPowerMode.QUESTION ? 0.54D : 0.42D,
                        data.getMode() == MobPowerMode.QUESTION ? 2.2F : 1.4F,
                        20 * 6
                );
                ModNetworking.sendImpactFxToTracking(player.serverLevel(), midpoint, data.getMode() == MobPowerMode.QUESTION ? 2.4F : 1.7F, 8, 2);
                if (data.getMode() == MobPowerMode.QUESTION) {
                    ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.TERRAIN_IMPACT, 0.62F);
                }
                return;
            }
            checkedPairs += Math.max(0, held.size() - i - 1);
            if (checkedPairs >= 10) {
                return;
            }
        }
    }

    private static boolean liftChunk(ServerPlayer player,
                                     IMobPlayerData data,
                                     boolean autonomous,
                                     OwnerState state,
                                     int chargeTicks,
                                     MobQuestionPhase phase) {
        ChunkProfile profile = getAutonomousProfile(player, data, state, autonomous, chargeTicks, phase);
        return liftChunkWithProfile(player, data, state, chargeTicks, phase, profile, false);
    }

    private static boolean liftChunkWithProfile(ServerPlayer player,
                                                IMobPlayerData data,
                                                OwnerState state,
                                                int chargeTicks,
                                                MobQuestionPhase phase,
                                                ChunkProfile profile,
                                                boolean bypassPressure) {
        ChunkProfile resolvedProfile = profile;
        MassSample sample;

        if (profile.worldPattern != MobMacroWorldPattern.ORBIT) {
            AutonomousSampleAttempt attempt = collectAutonomousMassSampleWithFallback(player, data, profile);
            if (!attempt.success()) {
                logAutonomousSpawn(player, profile.worldPattern, false, attempt.failureReason());
                return false;
            }
            sample = attempt.sample();
            resolvedProfile = attempt.profile();
        } else {
            sample = collectMassSample(player, data, profile, true);
            if (sample == null) {
                logAutonomousSpawn(player, profile.worldPattern, false, "no coherent terrain sample");
                return false;
            }
        }

        double suitability = profile.worldPattern != MobMacroWorldPattern.ORBIT
                ? getAutonomousSuitability(data, player.position(), sample.origin, resolvedProfile)
                : 0.80D + (Math.min(1.0D, resolvedProfile.chargeFactor) * 0.20D);
        if (profile.worldPattern != MobMacroWorldPattern.ORBIT && suitability <= 0.0D) {
            logAutonomousSpawn(player, resolvedProfile.worldPattern, false, "sample landed outside the active world-event band");
            return false;
        }
        double cost = MobPsychicTuning.getMacroExtractionCost(data, true, sample.blockCount, chargeTicks, Math.max(0.0D, suitability));
        if (!bypassPressure && !MobExtractionPressureService.tryConsume(player, data, phase, cost)) {
            logAutonomousSpawn(player, resolvedProfile.worldPattern, false, String.format("pressure denied (cost=%.1f)", cost));
            return false;
        }

        boolean spawned = spawnSampledChunk(player, state, sample, resolvedProfile, true);
        String detail = spawned
                ? String.format("blocks=%d span=%d%s",
                sample.blockCount,
                Math.max(sample.sizeX, Math.max(sample.sizeY, sample.sizeZ)),
                bypassPressure ? " opening_wave" : "")
                : "entity spawn or terrain tear-out failed";
        logAutonomousSpawn(player, resolvedProfile.worldPattern, spawned, detail);
        return spawned;
    }
    private static ActivationResult liftControlledChunk(ServerPlayer player,
                                                        IMobPlayerData data,
                                                        OwnerState state,
                                                        int chargeTicks,
                                                        MobQuestionPhase phase) {
        ControlledLiftTier requestedTier = getRequestedControlledTier(chargeTicks);
        ChunkProfile requestedProfile = getControlledProfile(player, data, requestedTier, chargeTicks);
        Vec3 targetPoint = getControlledTargetPoint(player, data, requestedProfile);
        ControlledFailureTracker tracker = new ControlledFailureTracker();

        for (ControlledLiftTier tier : getControlledTierChain(chargeTicks)) {
            ChunkProfile profile = getControlledProfile(player, data, tier, chargeTicks);
            ControlledSampleAttempt attempt = collectControlledMassSample(player, data, targetPoint, profile);
            if (!attempt.success()) {
                tracker.record(attempt.failureReason());
                continue;
            }

            MassSample sample = attempt.sample();
            double suitability = Math.max(0.28D, MobPsychicTuning.getExtractionSuitability(data, player.position(), sample.origin));
            double cost = MobPsychicTuning.getMacroExtractionCost(data, false, sample.blockCount, chargeTicks, suitability);
            if (!MobExtractionPressureService.tryConsume(player, data, phase, cost)) {
                tracker.record(ControlledFailureReason.PRESSURE_THIN);
                continue;
            }

            if (!spawnSampledChunk(player, state, sample, profile, false)) {
                tracker.record(ControlledFailureReason.TERRAIN_SHIFTED);
                continue;
            }

            return ActivationResult.success(controlledSuccessMessage(requestedTier, tier));
        }

        int fragments = tryFractureFallback(player, chargeTicks);
        if (fragments > 0) {
            return ActivationResult.success(fractureFallbackMessage(fragments));
        }

        return ActivationResult.failure(tracker.bestOr(ControlledFailureReason.NO_SURFACE).message());
    }

    private static boolean spawnSampledChunk(ServerPlayer player,
                                             OwnerState state,
                                             MassSample sample,
                                             ChunkProfile profile,
                                             boolean autonomous) {
        if (!removeSampledBlocks(player.serverLevel(), sample.removedBlocks)) {
            return false;
        }

        MobMacroChunkEntity entity = ModEntities.MOB_MACRO_CHUNK.get().create(player.serverLevel());
        if (entity == null) {
            restoreRemovedBlocks(player.serverLevel(), sample.removedBlocks);
            return false;
        }

        entity.setOwnerUuid(player.getUUID());
        entity.configureMass(sample.primaryState, sample.secondaryState, sample.accentState,
                sample.sizeX, sample.sizeY, sample.sizeZ, sample.blockCount);
        entity.setAutonomous(autonomous);
        entity.setSpawnGameTime(player.level().getGameTime());
        entity.setTimeoutTicks(profile.timeoutTicks);
        entity.setPos(sample.origin.x, sample.origin.y, sample.origin.z);
        entity.beginRise(profile.holdDistance, profile.holdVerticalOffset, sample.suspensionAngle, profile.impactStrength,
                profile.worldPattern, profile.worldVerticalSpan, profile.worldVerticalRate, profile.worldDriftScale);

        if (!player.serverLevel().addFreshEntity(entity)) {
            restoreRemovedBlocks(player.serverLevel(), sample.removedBlocks);
            return false;
        }

        state.chunks.add(entity);
        if (!autonomous) {
            MobAudioSyncController.playCue(player, MobAudioCue.TELEKINETIC_GRAB);
            ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.TERRAIN_TEAR,
                    Math.min(1.10F, 0.38F + (profile.impactStrength * 0.10F) + (sample.blockCount / 180.0F)));
        } else if (profile.worldPattern != MobMacroWorldPattern.ORBIT) {
            recordTerrainRemoved(player, state, sample.blockCount);
            applyExtractionRupture(player, sample, profile);
        }
        return true;
    }

    private static boolean launchControlledChunk(ServerPlayer player, IMobPlayerData data, MobMacroChunkEntity held) {
        ChunkProfile profile = getControlledProfile(player, data, ControlledLiftTier.QUICK_SLAB, 0);
        Vec3 direction = player.getLookAngle().normalize();
        Vec3 velocity = direction.scale(profile.launchSpeed).add(0.0D, 0.18D + (profile.impactStrength * 0.08D), 0.0D);
        held.launch(velocity, profile.impactStrength);
        MobAudioSyncController.playCue(player, MobAudioCue.PSYCHIC_SHOCKWAVE);
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.TERRAIN_LAUNCH,
                Math.min(1.0F, 0.48F + (profile.impactStrength * 0.12F)));
        return true;
    }

    private static boolean launchHelixChunk(ServerPlayer player, IMobPlayerData data, MobMacroChunkEntity held) {
        ChunkProfile profile = getAutonomousProfile(player, data, null, true, MobPsychicTuning.CATASTROPHIC_CHARGE_TICKS, MobQuestionPhase.PRESSURE);
        Vec3 radial = held.position().subtract(player.position());
        Vec3 horizontal = new Vec3(radial.x, 0.0D, radial.z);
        if (horizontal.lengthSqr() < 0.0001D) {
            horizontal = new Vec3(player.getLookAngle().x, 0.0D, player.getLookAngle().z);
        }
        if (horizontal.lengthSqr() < 0.0001D) {
            horizontal = new Vec3(0.0D, 0.0D, 1.0D);
        }
        horizontal = horizontal.normalize();
        double side = held.getWorldPattern() == MobMacroWorldPattern.HELIX_LEFT ? 1.0D : -1.0D;
        Vec3 tangential = new Vec3(-horizontal.z * side, 0.0D, horizontal.x * side);
        Vec3 velocity = tangential.scale(profile.launchSpeed * 0.82D)
                .add(horizontal.scale(0.42D + (profile.impactStrength * 0.08D)))
                .add(0.0D, -0.04D + (profile.impactStrength * 0.06D), 0.0D);
        held.launch(velocity, profile.impactStrength + 0.55F);
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.TERRAIN_LAUNCH,
                Math.min(1.18F, 0.66F + ((profile.impactStrength + 0.55F) * 0.10F)));
        return true;
    }

    private static boolean launchQuestionChunk(ServerPlayer player, IMobPlayerData data,
                                               MobMacroChunkEntity held, LivingEntity target, MobQuestionPhase phase) {
        ChunkProfile profile = getAutonomousProfile(player, data, null, true, getQuestionChargeTicks(data, phase), phase);
        Vec3 direction;
        if (target != null && (phase == MobQuestionPhase.PRESSURE || player.getRandom().nextFloat() < 0.38F)) {
            direction = target.getEyePosition().subtract(held.position());
        } else {
            Vec3 radial = held.position().subtract(player.position());
            Vec3 horizontal = new Vec3(radial.x, 0.0D, radial.z);
            if (horizontal.lengthSqr() < 0.0001D) {
                horizontal = new Vec3(player.getLookAngle().x, 0.0D, player.getLookAngle().z);
            }
            if (horizontal.lengthSqr() < 0.0001D) {
                horizontal = new Vec3(0.0D, 0.0D, 1.0D);
            }
            horizontal = horizontal.normalize();
            double sign = ((held.getId() ^ player.getId()) & 1) == 0 ? 1.0D : -1.0D;
            Vec3 tangential = new Vec3(-horizontal.z * sign, 0.0D, horizontal.x * sign);
            Vec3 inward = horizontal.scale(phase == MobQuestionPhase.AFTERMATH ? -0.30D : 0.20D);
            direction = tangential.scale(0.85D + (player.getRandom().nextDouble() * 0.55D))
                    .add(inward)
                    .add(0.0D, player.getRandom().nextDouble() * 0.40D, 0.0D);
        }
        if (direction.lengthSqr() < 0.0001D) {
            direction = new Vec3(0.0D, 0.15D, 1.0D);
        }
        Vec3 velocity = direction.normalize().scale(profile.launchSpeed + 0.55D)
                .add(0.0D, phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 0.24D : 0.12D, 0.0D);
        held.launch(velocity, profile.impactStrength + (phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 0.85F : 0.45F));
        ModNetworking.sendMobCinematicEvent(player, MobCinematicEvent.TERRAIN_LAUNCH,
                Math.min(1.25F, 0.62F + ((profile.impactStrength + 0.55F) * 0.12F)));
        return true;
    }

    private static ControlledSampleAttempt collectControlledMassSample(ServerPlayer player,
                                                                       IMobPlayerData data,
                                                                       Vec3 targetPoint,
                                                                       ChunkProfile profile) {
        ServerLevel level = player.serverLevel();
        ControlledFailureTracker tracker = new ControlledFailureTracker();
        BlockPos anchor = findControlledAnchorPosition(level, player, data, targetPoint, profile, tracker);
        if (anchor == null) {
            return ControlledSampleAttempt.failure(tracker.bestOr(ControlledFailureReason.NO_SURFACE));
        }

        LinkedHashMap<BlockPos, BlockState> selected = new LinkedHashMap<>();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(anchor);

        while (!queue.isEmpty() && selected.size() < profile.maxBlocks) {
            BlockPos pos = queue.removeFirst();
            if (!visited.add(pos)) {
                continue;
            }
            if (!isWithinProfileVolume(anchor, pos, profile)) {
                continue;
            }
            if (MobPsychicTuning.isInsideProtectedZone(data, player.position(), Vec3.atCenterOf(pos))) {
                tracker.record(ControlledFailureReason.PROTECTED_RADIUS);
                continue;
            }

            BlockState state = level.getBlockState(pos);
            ControlledFailureReason blockFailure = validateControlledLiftBlock(level, pos, state, player);
            if (blockFailure != null) {
                tracker.record(blockFailure);
                continue;
            }

            selected.put(pos.immutable(), state);
            queue.add(pos.above());
            queue.add(pos.north());
            queue.add(pos.south());
            queue.add(pos.east());
            queue.add(pos.west());
            queue.add(pos.below());
        }

        if (selected.size() < profile.minBlocks) {
            tracker.record(selected.isEmpty() ? ControlledFailureReason.NO_SURFACE : ControlledFailureReason.TOO_THIN);
            return ControlledSampleAttempt.failure(tracker.bestOr(ControlledFailureReason.TOO_THIN));
        }

        int surfaceBlocks = countSurfaceBlocks(level, selected.keySet());
        if (surfaceBlocks < Math.min(selected.size(), profile.minimumSurfaceBlocks)) {
            return ControlledSampleAttempt.failure(ControlledFailureReason.TOO_ROOTED);
        }

        return ControlledSampleAttempt.success(buildMassSample(player, selected));
    }

    private static MassSample collectMassSample(ServerPlayer player, IMobPlayerData data,
                                                ChunkProfile profile, boolean autonomous) {
        ServerLevel level = player.serverLevel();
        Vec3 targetPoint = autonomous ? getAutonomousTargetPoint(player, data, profile) : getAimedTargetPoint(player, profile.range);
        BlockPos anchor = findAnchorPosition(level, player, data, targetPoint, autonomous, profile);
        if (anchor == null) {
            return null;
        }

        if (autonomous && profile.worldPattern != MobMacroWorldPattern.ORBIT) {
            MassSample connected = collectConnectedMassSample(player, data, anchor, profile);
            if (connected != null) {
                return connected;
            }
        }

        List<BlockPos> candidates = collectCandidates(anchor, profile);
        LinkedHashMap<BlockPos, BlockState> selected = new LinkedHashMap<>();
        for (BlockPos pos : candidates) {
            BlockState state = level.getBlockState(pos);
            if (!isSafeLiftBlock(level, pos, state, player)) {
                continue;
            }
            if (autonomous) {
                double suitability = getAutonomousSuitability(data, player.position(), Vec3.atCenterOf(pos), profile);
                if (suitability < profile.minimumSuitability) {
                    continue;
                }
            }
            selected.put(pos.immutable(), state);
            if (selected.size() >= profile.maxBlocks) {
                break;
            }
        }

        if (selected.size() < profile.minBlocks) {
            return null;
        }

        return buildMassSample(player, selected);
    }

    private static MassSample collectConnectedMassSample(ServerPlayer player,
                                                         IMobPlayerData data,
                                                         BlockPos anchor,
                                                         ChunkProfile profile) {
        ServerLevel level = player.serverLevel();
        LinkedHashMap<BlockPos, BlockState> selected = new LinkedHashMap<>();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(anchor);

        while (!queue.isEmpty() && selected.size() < profile.maxBlocks) {
            BlockPos pos = queue.removeFirst();
            if (!visited.add(pos)) {
                continue;
            }
            if (!isWithinProfileVolume(anchor, pos, profile)) {
                continue;
            }

            BlockState state = level.getBlockState(pos);
            if (!isSafeLiftBlock(level, pos, state, player)) {
                continue;
            }
            double suitability = getAutonomousSuitability(data, player.position(), Vec3.atCenterOf(pos), profile);
            if (suitability < profile.minimumSuitability) {
                continue;
            }

            selected.put(pos.immutable(), state);
            queue.add(pos.above());
            queue.add(pos.north());
            queue.add(pos.south());
            queue.add(pos.east());
            queue.add(pos.west());
            if (selected.size() < (profile.maxBlocks * 0.70D)) {
                queue.add(pos.below());
            }
        }

        if (selected.size() < profile.minBlocks) {
            return null;
        }
        int surfaceBlocks = countSurfaceBlocks(level, selected.keySet());
        if (surfaceBlocks < Math.min(selected.size(), profile.minimumSurfaceBlocks)) {
            return null;
        }
        return buildMassSample(player, selected);
    }

    private static AutonomousSampleAttempt collectAutonomousMassSampleWithFallback(ServerPlayer player,
                                                                                    IMobPlayerData data,
                                                                                    ChunkProfile profile) {
        AutonomousSampleAttempt lastFailure = AutonomousSampleAttempt.failure("no coherent loaded terrain sample");
        for (double scale : new double[]{1.0D, 0.78D, 0.60D, 0.45D}) {
            ChunkProfile candidate = scale >= 0.999D ? profile : scaleWorldEventProfile(profile, scale);
            AutonomousSampleAttempt attempt = collectAutonomousMassSampleAttempt(player, data, candidate);
            if (attempt.success()) {
                return attempt;
            }
            lastFailure = attempt;
        }
        return lastFailure;
    }

    private static AutonomousSampleAttempt collectAutonomousMassSampleAttempt(ServerPlayer player,
                                                                               IMobPlayerData data,
                                                                               ChunkProfile profile) {
        ServerLevel level = player.serverLevel();
        Vec3 targetPoint = getAutonomousTargetPoint(player, data, profile);
        BlockPos anchor = findAnchorPosition(level, player, data, targetPoint, true, profile);
        if (anchor == null) {
            return AutonomousSampleAttempt.failure("no valid anchor near sampled terrain");
        }

        MassSample connected = profile.worldPattern != MobMacroWorldPattern.ORBIT
                ? collectConnectedMassSample(player, data, anchor, profile)
                : null;
        if (connected != null) {
            return AutonomousSampleAttempt.success(connected, profile);
        }

        List<BlockPos> candidates = collectCandidates(anchor, profile);
        LinkedHashMap<BlockPos, BlockState> selected = new LinkedHashMap<>();
        for (BlockPos pos : candidates) {
            BlockState state = level.getBlockState(pos);
            if (!isSafeLiftBlock(level, pos, state, player)) {
                continue;
            }
            double suitability = getAutonomousSuitability(data, player.position(), Vec3.atCenterOf(pos), profile);
            if (suitability < profile.minimumSuitability) {
                continue;
            }
            selected.put(pos.immutable(), state);
            if (selected.size() >= profile.maxBlocks) {
                break;
            }
        }

        if (selected.size() < profile.minBlocks) {
            return AutonomousSampleAttempt.failure(String.format("sample too small (%d/%d)", selected.size(), profile.minBlocks));
        }

        return AutonomousSampleAttempt.success(buildMassSample(player, selected), profile);
    }

    private static ChunkProfile scaleWorldEventProfile(ChunkProfile profile, double scale) {
        int halfHorizontal = Math.max(2, (int) Math.round(profile.halfHorizontal * scale));
        int halfHeight = Math.max(1, (int) Math.round(profile.halfHeight * Math.max(0.60D, scale)));
        int minBlocks = Math.max(18, (int) Math.round(profile.minBlocks * Math.max(0.35D, scale * scale)));
        int maxBlocks = Math.max(minBlocks, (int) Math.round(profile.maxBlocks * Math.max(0.45D, scale)));
        int minimumSurfaceBlocks = Math.max(4, (int) Math.round(profile.minimumSurfaceBlocks * Math.max(0.50D, scale)));
        return new ChunkProfile(
                profile.range,
                halfHorizontal,
                halfHeight,
                maxBlocks,
                minBlocks,
                profile.holdDistance,
                profile.holdVerticalOffset,
                profile.impactStrength,
                profile.launchSpeed,
                profile.timeoutTicks,
                profile.preferredBand,
                profile.minimumSuitability,
                profile.chargeFactor,
                profile.anchorSearchRadius,
                profile.anchorSearchAbove,
                profile.anchorSearchBelow,
                minimumSurfaceBlocks,
                profile.controlledTier,
                profile.worldPattern,
                profile.worldVerticalSpan,
                profile.worldVerticalRate,
                profile.worldDriftScale,
                profile.sampleMinRadius,
                profile.sampleMaxRadius,
                profile.sampleHeightBias
        );
    }

    private static MassSample buildMassSample(ServerPlayer player, LinkedHashMap<BlockPos, BlockState> selected) {
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        double sumX = 0.0D;
        double sumY = 0.0D;
        double sumZ = 0.0D;
        Map<BlockState, Integer> counts = new HashMap<>();

        for (Map.Entry<BlockPos, BlockState> entry : selected.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState state = entry.getValue();
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
            sumX += pos.getX() + 0.5D;
            sumY += pos.getY() + 0.5D;
            sumZ += pos.getZ() + 0.5D;
            counts.merge(state, 1, Integer::sum);
        }

        List<Map.Entry<BlockState, Integer>> palette = new ArrayList<>(counts.entrySet());
        palette.sort(Map.Entry.<BlockState, Integer>comparingByValue().reversed());
        BlockState primary = palette.get(0).getKey();
        BlockState secondary = palette.size() > 1 ? palette.get(1).getKey() : primary;
        BlockState accent = palette.size() > 2 ? palette.get(2).getKey() : secondary;

        Vec3 origin = new Vec3(sumX / selected.size(), sumY / selected.size(), sumZ / selected.size());
        int sizeX = Math.max(1, (maxX - minX) + 1);
        int sizeY = Math.max(1, (maxY - minY) + 1);
        int sizeZ = Math.max(1, (maxZ - minZ) + 1);
        double suspensionAngle = player.getRandom().nextDouble() * (Math.PI * 2.0D);
        return new MassSample(origin, selected, primary, secondary, accent, sizeX, sizeY, sizeZ, selected.size(), suspensionAngle);
    }

    private static Vec3 getControlledTargetPoint(ServerPlayer player, IMobPlayerData data, ChunkProfile profile) {
        HitResult hit = player.pick(profile.range, 0.0F, false);
        Vec3 ownerCenter = player.position();
        Vec3 raw = hit.getLocation();
        Vec3 horizontal = new Vec3(raw.x - ownerCenter.x, 0.0D, raw.z - ownerCenter.z);
        Vec3 lookHorizontal = new Vec3(player.getLookAngle().x, 0.0D, player.getLookAngle().z);
        Vec3 direction = horizontal.lengthSqr() > 0.04D ? horizontal.normalize() : lookHorizontal;
        if (direction.lengthSqr() < 0.0001D) {
            direction = new Vec3(0.0D, 0.0D, 1.0D);
        }

        FieldZones zones = MobPsychicTuning.getFieldZones(data);
        double minRadius = zones.innerRadius() + 0.90D;
        double maxRadius = Math.max(minRadius + 0.75D, zones.outerRadius() - 0.60D);
        double defaultRadius = switch (profile.preferredBand) {
            case PRIMARY -> zones.bandCenter();
            case TRANSITION -> zones.extractionInnerRadius() + Math.max(1.0D, (zones.extractionOuterRadius() - zones.extractionInnerRadius()) * 0.30D);
            case OUTER -> Math.min(maxRadius, zones.extractionOuterRadius() + 0.75D);
        };
        double rawRadius = Math.sqrt(horizontalDistanceSq(ownerCenter, raw));
        double radius = hit.getType() == HitResult.Type.MISS
                ? defaultRadius
                : Mth.clamp(rawRadius, minRadius, maxRadius);

        Vec3 clamped = ownerCenter.add(direction.scale(radius));
        double y = raw.y;
        double maxVerticalDrift = 14.0D + profile.halfHeight;
        if (hit.getType() == HitResult.Type.MISS || Math.abs(y - player.getY()) > maxVerticalDrift) {
            y = player.getY() + Mth.clamp(player.getLookAngle().y * profile.range, -5.0D, 6.0D);
        }

        return new Vec3(clamped.x, y, clamped.z);
    }

    private static Vec3 getAimedTargetPoint(ServerPlayer player, double range) {
        HitResult hit = player.pick(range, 0.0F, false);
        return hit.getLocation();
    }

    private static Vec3 getAutonomousTargetPoint(ServerPlayer player, IMobPlayerData data, ChunkProfile profile) {
        if (profile.worldPattern != MobMacroWorldPattern.ORBIT) {
            return getWorldEventTargetPoint(player, data, profile);
        }

        FieldZones zones = MobPsychicTuning.getFieldZones(data);
        LivingEntity target = acquireQuestionTarget(player, data);
        if (target != null) {
            Vec3 offset = target.position().subtract(player.position());
            Vec3 horizontal = new Vec3(offset.x, 0.0D, offset.z);
            if (horizontal.lengthSqr() > 0.0001D) {
                double desiredRadius = sampleRadiusForBand(player, zones, profile.preferredBand);
                Vec3 direction = horizontal.normalize();
                return player.position().add(direction.scale(desiredRadius)).add(0.0D, target.getBbHeight() * 0.35D, 0.0D);
            }
        }

        double angle = player.getRandom().nextDouble() * (Math.PI * 2.0D);
        double radius = sampleRadiusForBand(player, zones, profile.preferredBand);
        return player.position().add(Math.cos(angle) * radius, 0.0D, Math.sin(angle) * radius);
    }

    private static double sampleRadiusForBand(ServerPlayer player, FieldZones zones, ExtractionBand band) {
        return switch (band) {
            case PRIMARY -> zones.bandCenter() + ((player.getRandom().nextDouble() - 0.5D) * Math.max(1.5D, (zones.extractionOuterRadius() - zones.extractionInnerRadius()) * 0.80D));
            case TRANSITION -> zones.extractionInnerRadius() + (player.getRandom().nextDouble() * Math.max(1.25D, zones.extractionOuterRadius() - zones.innerRadius()));
            case OUTER -> zones.extractionOuterRadius() + (player.getRandom().nextDouble() * Math.max(1.25D, zones.outerRadius() - zones.extractionOuterRadius()));
        };
    }

    private static Vec3 getWorldEventTargetPoint(ServerPlayer player, IMobPlayerData data, ChunkProfile profile) {
        LivingEntity target = acquireQuestionTarget(player, data);
        double angle;
        if (target != null && profile.worldPattern == MobMacroWorldPattern.CALAMITY && player.getRandom().nextFloat() < 0.35F) {
            Vec3 offset = target.position().subtract(player.position());
            angle = Math.atan2(offset.z, offset.x) + ((player.getRandom().nextDouble() - 0.5D) * 1.15D);
        } else {
            angle = player.getRandom().nextDouble() * (Math.PI * 2.0D);
        }

        double radialMix = profile.worldPattern == MobMacroWorldPattern.CALAMITY
                ? Math.pow(player.getRandom().nextDouble(), 0.60D)
                : (0.28D + (player.getRandom().nextDouble() * 0.72D));
        double desiredRadius = Mth.lerp(radialMix, profile.sampleMinRadius, profile.sampleMaxRadius);
        Vec3 loadedTarget = findLoadedWorldEventTargetPoint(player, angle, desiredRadius, profile);
        if (loadedTarget != null) {
            return loadedTarget;
        }

        for (double angleOffset : new double[]{0.45D, -0.45D, 0.90D, -0.90D}) {
            loadedTarget = findLoadedWorldEventTargetPoint(player, angle + angleOffset, desiredRadius, profile);
            if (loadedTarget != null) {
                return loadedTarget;
            }
        }

        double fallbackRadius = Math.max(12.0D, Math.min(profile.sampleMinRadius, desiredRadius));
        return player.position().add(Math.cos(angle) * fallbackRadius, profile.sampleHeightBias, Math.sin(angle) * fallbackRadius);
    }

    private static Vec3 findLoadedWorldEventTargetPoint(ServerPlayer player,
                                                        double angle,
                                                        double desiredRadius,
                                                        ChunkProfile profile) {
        ServerLevel level = player.serverLevel();
        double minRadius = Math.max(12.0D, Math.min(profile.sampleMinRadius, desiredRadius));
        for (double radius = desiredRadius; radius >= minRadius; radius -= 8.0D) {
            int x = Mth.floor(player.getX() + (Math.cos(angle) * radius));
            int z = Mth.floor(player.getZ() + (Math.sin(angle) * radius));
            BlockPos column = new BlockPos(x, player.blockPosition().getY(), z);
            if (!level.hasChunkAt(column)) {
                continue;
            }
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            if (y < level.getMinBuildHeight() + 1 || y > level.getMaxBuildHeight() - 2) {
                continue;
            }
            return new Vec3(x + 0.5D, y + profile.sampleHeightBias, z + 0.5D);
        }
        return null;
    }

    private static double getAutonomousSuitability(IMobPlayerData data, Vec3 ownerCenter, Vec3 sampleCenter, ChunkProfile profile) {
        if (profile.worldPattern == MobMacroWorldPattern.ORBIT) {
            return MobPsychicTuning.getExtractionSuitability(data, ownerCenter, sampleCenter);
        }
        double distance = Math.sqrt(horizontalDistanceSq(ownerCenter, sampleCenter));
        if (distance < profile.sampleMinRadius || distance > profile.sampleMaxRadius) {
            return 0.0D;
        }
        double progress = (distance - profile.sampleMinRadius) / Math.max(0.001D, profile.sampleMaxRadius - profile.sampleMinRadius);
        double centerWeight = 1.0D - Math.abs(0.5D - progress) / 0.5D;
        return 0.64D + (Math.max(0.0D, centerWeight) * 0.26D);
    }

    private static BlockPos findControlledAnchorPosition(ServerLevel level,
                                                         ServerPlayer player,
                                                         IMobPlayerData data,
                                                         Vec3 targetPoint,
                                                         ChunkProfile profile,
                                                         ControlledFailureTracker tracker) {
        BlockPos center = BlockPos.containing(targetPoint);
        BlockPos bestPos = null;
        double bestScore = Double.MAX_VALUE;

        for (int horizontal = 0; horizontal <= profile.anchorSearchRadius; horizontal++) {
            for (int dy = profile.anchorSearchAbove; dy >= -profile.anchorSearchBelow; dy--) {
                for (int dx = -horizontal; dx <= horizontal; dx++) {
                    for (int dz = -horizontal; dz <= horizontal; dz++) {
                        BlockPos pos = center.offset(dx, dy, dz);
                        ControlledFailureReason failure = validateControlledAnchor(level, pos, player, data);
                        if (failure != null) {
                            tracker.record(failure);
                            continue;
                        }

                        int openFaces = countOpenFaces(level, pos);
                        double score = distanceBiasSq(center, pos)
                                - (openFaces * 0.55D)
                                - (isOpenSpace(level, pos.above()) ? 0.60D : 0.0D)
                                + (Math.abs(pos.getY() - center.getY()) * 0.15D);
                        if (score < bestScore) {
                            bestScore = score;
                            bestPos = pos.immutable();
                        }
                    }
                }
            }
        }

        return bestPos;
    }

    private static BlockPos findAnchorPosition(ServerLevel level,
                                               ServerPlayer player,
                                               IMobPlayerData data,
                                               Vec3 targetPoint,
                                               boolean autonomous,
                                               ChunkProfile profile) {
        BlockPos center = BlockPos.containing(targetPoint);
        BlockPos bestPos = null;
        double bestScore = Double.MAX_VALUE;
        int horizontalLimit = profile.anchorSearchRadius > 0 ? profile.anchorSearchRadius : profile.worldPattern != MobMacroWorldPattern.ORBIT ? 6 : 3;
        int searchAbove = profile.anchorSearchAbove > 0 ? profile.anchorSearchAbove : profile.worldPattern != MobMacroWorldPattern.ORBIT ? 10 : 4;
        int searchBelow = profile.anchorSearchBelow > 0 ? profile.anchorSearchBelow : profile.worldPattern != MobMacroWorldPattern.ORBIT ? 12 : 5;

        for (int horizontal = 0; horizontal <= horizontalLimit; horizontal++) {
            for (int dy = searchAbove; dy >= -searchBelow; dy--) {
                for (int dx = -horizontal; dx <= horizontal; dx++) {
                    for (int dz = -horizontal; dz <= horizontal; dz++) {
                        BlockPos pos = center.offset(dx, dy, dz);
                        BlockState state = level.getBlockState(pos);
                        if (!isSafeLiftBlock(level, pos, state, player)) {
                            continue;
                        }
                        if (autonomous) {
                            double suitability = getAutonomousSuitability(data, player.position(), Vec3.atCenterOf(pos), profile);
                            if (suitability < profile.minimumSuitability) {
                                continue;
                            }
                        }
                        int openFaces = countOpenFaces(level, pos);
                        double score = distanceBiasSq(center, pos)
                                - (openFaces * (profile.worldPattern != MobMacroWorldPattern.ORBIT ? 0.48D : 0.28D))
                                - (isOpenSpace(level, pos.above()) ? 0.60D : 0.0D)
                                + (Math.abs(pos.getY() - center.getY()) * 0.10D);
                        if (profile.worldPattern == MobMacroWorldPattern.CALAMITY) {
                            score += Math.abs(pos.getY() - center.getY()) * 0.04D;
                        }
                        if (score < bestScore) {
                            bestScore = score;
                            bestPos = pos.immutable();
                        }
                    }
                }
            }
        }
        return bestPos;
    }

    private static List<BlockPos> collectCandidates(BlockPos anchor, ChunkProfile profile) {
        List<BlockPos> candidates = new ArrayList<>();
        double xDiv = Math.max(1.0D, profile.halfHorizontal + 0.35D);
        double yDiv = Math.max(1.0D, profile.halfHeight + 0.35D);
        double zDiv = xDiv;

        for (int y = -profile.halfHeight; y <= profile.halfHeight; y++) {
            for (int x = -profile.halfHorizontal; x <= profile.halfHorizontal; x++) {
                for (int z = -profile.halfHorizontal; z <= profile.halfHorizontal; z++) {
                    double normalized = ((x * x) / (xDiv * xDiv)) + ((y * y) / (yDiv * yDiv)) + ((z * z) / (zDiv * zDiv));
                    if (normalized > 1.18D) {
                        continue;
                    }
                    candidates.add(anchor.offset(x, y, z));
                }
            }
        }

        candidates.sort(Comparator.comparingDouble(pos -> distanceBiasSq(anchor, pos)));
        return candidates;
    }

    private static boolean isWithinProfileVolume(BlockPos anchor, BlockPos pos, ChunkProfile profile) {
        double dx = pos.getX() - anchor.getX();
        double dy = pos.getY() - anchor.getY();
        double dz = pos.getZ() - anchor.getZ();
        double xDiv = Math.max(1.0D, profile.halfHorizontal + 0.35D);
        double yDiv = Math.max(1.0D, profile.halfHeight + 0.35D);
        double normalized = ((dx * dx) / (xDiv * xDiv)) + ((dy * dy) / (yDiv * yDiv)) + ((dz * dz) / (xDiv * xDiv));
        return normalized <= 1.18D;
    }

    private static double distanceBiasSq(BlockPos center, BlockPos pos) {
        double dx = pos.getX() - center.getX();
        double dy = (pos.getY() - center.getY()) * 1.15D;
        double dz = pos.getZ() - center.getZ();
        return (dx * dx) + (dy * dy) + (dz * dz);
    }

    private static boolean removeSampledBlocks(ServerLevel level, LinkedHashMap<BlockPos, BlockState> removedBlocks) {
        List<Map.Entry<BlockPos, BlockState>> removed = new ArrayList<>();
        for (Map.Entry<BlockPos, BlockState> entry : removedBlocks.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState expected = entry.getValue();
            BlockState current = level.getBlockState(pos);
            if (!sameBlockState(current, expected)) {
                restoreRemovedBlocks(level, removed);
                return false;
            }
            if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3)) {
                restoreRemovedBlocks(level, removed);
                return false;
            }
            removed.add(entry);
        }
        return true;
    }

    private static boolean sameBlockState(BlockState current, BlockState expected) {
        return current == expected || current.equals(expected);
    }

    private static void restoreRemovedBlocks(ServerLevel level, List<Map.Entry<BlockPos, BlockState>> removedBlocks) {
        for (Map.Entry<BlockPos, BlockState> entry : removedBlocks) {
            level.setBlock(entry.getKey(), entry.getValue(), 3);
        }
    }

    private static void restoreRemovedBlocks(ServerLevel level, LinkedHashMap<BlockPos, BlockState> removedBlocks) {
        restoreRemovedBlocks(level, new ArrayList<>(removedBlocks.entrySet()));
    }

    private static boolean isSafeLiftBlock(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player) {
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
        return player.position().distanceToSqr(Vec3.atCenterOf(pos)) >= 6.25D;
    }

    private static ControlledFailureReason validateControlledAnchor(ServerLevel level,
                                                                    BlockPos pos,
                                                                    ServerPlayer player,
                                                                    IMobPlayerData data) {
        if (MobPsychicTuning.isInsideProtectedZone(data, player.position(), Vec3.atCenterOf(pos))) {
            return ControlledFailureReason.PROTECTED_RADIUS;
        }

        BlockState state = level.getBlockState(pos);
        ControlledFailureReason blockFailure = validateControlledLiftBlock(level, pos, state, player);
        if (blockFailure != null) {
            return blockFailure;
        }
        if (countOpenFaces(level, pos) < 1) {
            return ControlledFailureReason.TOO_ROOTED;
        }
        return null;
    }

    private static ControlledFailureReason validateControlledLiftBlock(ServerLevel level,
                                                                       BlockPos pos,
                                                                       BlockState state,
                                                                       ServerPlayer player) {
        if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE || state.getCollisionShape(level, pos).isEmpty()) {
            return ControlledFailureReason.NO_SURFACE;
        }
        if (state.hasBlockEntity()) {
            return ControlledFailureReason.NO_SURFACE;
        }
        if (!state.getFluidState().isEmpty() || !level.getFluidState(pos.above()).isEmpty()) {
            return ControlledFailureReason.WATERLOGGED;
        }
        if (state.getDestroySpeed(level, pos) < 0.0F) {
            return ControlledFailureReason.TOO_ROOTED;
        }
        if (player.position().distanceToSqr(Vec3.atCenterOf(pos)) < 6.25D) {
            return ControlledFailureReason.PROTECTED_RADIUS;
        }
        return null;
    }

    private static int countSurfaceBlocks(ServerLevel level, Set<BlockPos> selected) {
        int exposed = 0;
        for (BlockPos pos : selected) {
            if (countOpenFaces(level, pos) > 0) {
                exposed++;
            }
        }
        return exposed;
    }

    private static int countOpenFaces(ServerLevel level, BlockPos pos) {
        int openFaces = 0;
        for (BlockPos neighbor : new BlockPos[]{
                pos.above(),
                pos.below(),
                pos.north(),
                pos.south(),
                pos.east(),
                pos.west()
        }) {
            if (isOpenSpace(level, neighbor)) {
                openFaces++;
            }
        }
        return openFaces;
    }

    private static boolean isOpenSpace(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || !state.getFluidState().isEmpty() || state.getCollisionShape(level, pos).isEmpty() || state.getRenderShape() == RenderShape.INVISIBLE;
    }

    private static double horizontalDistanceSq(Vec3 first, Vec3 second) {
        double dx = first.x - second.x;
        double dz = first.z - second.z;
        return (dx * dx) + (dz * dz);
    }

    private static int tryFractureFallback(ServerPlayer player, int chargeTicks) {
        int requested = switch (MobPsychicTuning.getChargeStage(chargeTicks)) {
            case 3 -> 4;
            case 2 -> 3;
            case 1 -> 2;
            default -> 1;
        };
        return MobDebrisController.upliftTerrain(player, requested);
    }

    private static String controlledSuccessMessage(ControlledLiftTier requestedTier, ControlledLiftTier actualTier) {
        boolean downgraded = requestedTier != actualTier;
        return switch (actualTier) {
            case MAJOR_LANDMASS -> "Reality tears wide. Press G again to launch the major landmass.";
            case LARGE_CLUSTER -> downgraded
                    ? "The terrain will not hold a full landmass, but a large cluster tears free. Press G again to launch it."
                    : "A large terrain cluster hangs in your grip. Press G again to launch it.";
            case HEAVY_SLAB -> downgraded
                    ? "The bigger pull breaks down into a heavy slab instead. Press G again to launch it."
                    : "Terrain tears free in a heavy slab. Press G again to launch it.";
            case QUICK_SLAB -> downgraded
                    ? "The ground resists a full tear, but a smaller coherent slab rises instead. Press G again to launch it."
                    : "A coherent slab rises into your grip. Press G again to launch it.";
        };
    }

    private static String fractureFallbackMessage(int fragments) {
        return fragments > 1
                ? "The mass will not tear cleanly. Loose fragments rip free and begin orbiting you instead."
                : "The lift fractures into loose debris instead of a coherent chunk.";
    }

    private static ControlledLiftTier getRequestedControlledTier(int chargeTicks) {
        return switch (MobPsychicTuning.getChargeStage(chargeTicks)) {
            case 3 -> ControlledLiftTier.MAJOR_LANDMASS;
            case 2 -> ControlledLiftTier.LARGE_CLUSTER;
            case 1 -> ControlledLiftTier.HEAVY_SLAB;
            default -> ControlledLiftTier.QUICK_SLAB;
        };
    }

    private static List<ControlledLiftTier> getControlledTierChain(int chargeTicks) {
        return switch (getRequestedControlledTier(chargeTicks)) {
            case MAJOR_LANDMASS -> List.of(
                    ControlledLiftTier.MAJOR_LANDMASS,
                    ControlledLiftTier.LARGE_CLUSTER,
                    ControlledLiftTier.HEAVY_SLAB,
                    ControlledLiftTier.QUICK_SLAB
            );
            case LARGE_CLUSTER -> List.of(
                    ControlledLiftTier.LARGE_CLUSTER,
                    ControlledLiftTier.HEAVY_SLAB,
                    ControlledLiftTier.QUICK_SLAB
            );
            case HEAVY_SLAB -> List.of(
                    ControlledLiftTier.HEAVY_SLAB,
                    ControlledLiftTier.QUICK_SLAB
            );
            case QUICK_SLAB -> List.of(ControlledLiftTier.QUICK_SLAB);
        };
    }

    private static double getControlledChargeFactor(IMobPlayerData data, int chargeTicks) {
        double normalized = MobPsychicTuning.clampChargeTicks(chargeTicks) / (double) MobPsychicTuning.MAX_TERRAIN_CHARGE_TICKS;
        double curved = Math.pow(normalized, 1.10D);
        return Mth.clamp(curved * data.getQualityPreset().profile().chargeScale(), 0.0D, 1.05D);
    }

    private static LivingEntity acquireQuestionTarget(ServerPlayer player, IMobPlayerData data) {
        double radius = Math.max(18.0D, MobPsychicFieldService.getFieldRadius(data));
        List<LivingEntity> targets = player.serverLevel().getEntitiesOfClass(
                LivingEntity.class,
                player.getBoundingBox().inflate(radius, 8.0D, radius),
                target -> target != player && target.isAlive() && !(target instanceof Player other && (other.isSpectator() || other.isCreative()))
        );
        targets.sort(Comparator.comparingDouble(target -> target.distanceToSqr(player)));
        return targets.isEmpty() ? null : targets.get(0);
    }

    private static void reconcileState(OwnerState state) {
        state.chunks.removeIf(chunk -> chunk == null || chunk.isRemoved());
    }

    private static void discardInvalidAutonomous(OwnerState state, boolean keepAutonomous) {
        if (keepAutonomous) {
            return;
        }
        for (MobMacroChunkEntity chunk : new ArrayList<>(state.chunks)) {
            if (chunk != null && !chunk.isRemoved() && chunk.isAutonomous()) {
                Determinant.LOGGER.info("[MobMacro] autonomous discard requested pattern={} reason=owner-no-longer-supports-autonomous", chunk.getWorldPattern().name());
                chunk.discard();
            }
        }
    }

    private static MobMacroChunkEntity findHeldChunk(OwnerState state, boolean autonomousOnly) {
        for (MobMacroChunkEntity chunk : state.chunks) {
            if (chunk == null || chunk.isRemoved()) {
                continue;
            }
            if (autonomousOnly && !chunk.isAutonomous()) {
                continue;
            }
            if (!autonomousOnly && chunk.isAutonomous()) {
                continue;
            }
            if (chunk.isHeldState()) {
                return chunk;
            }
        }
        return null;
    }

    private static MobMacroChunkEntity findStormLaunchCandidate(OwnerState state, boolean autonomousOnly) {
        MobMacroChunkEntity best = null;
        int bestScore = Integer.MIN_VALUE;
        for (MobMacroChunkEntity chunk : state.chunks) {
            if (chunk == null || chunk.isRemoved() || !chunk.isHeldState()) {
                continue;
            }
            if (autonomousOnly && !chunk.isAutonomous()) {
                continue;
            }
            int score = chunk.tickCount + chunk.getMassBlockCount();
            if (chunk.getWorldPattern() == MobMacroWorldPattern.CALAMITY) {
                score += 40;
            }
            if (score > bestScore) {
                bestScore = score;
                best = chunk;
            }
        }
        return best;
    }

    private static int autonomousCount(OwnerState state) {
        int count = 0;
        for (MobMacroChunkEntity chunk : state.chunks) {
            if (chunk != null && !chunk.isRemoved() && chunk.isAutonomous()) {
                count++;
            }
        }
        return count;
    }

    private static boolean shouldPassivePresence(IMobPlayerData data) {
        return data.getPercent() >= 80;
    }

    private static int getControlledChunkCap(IMobPlayerData data) {
        int percent = MobAbilityRouter.getEffectivePercent(data);
        if (percent >= 100) {
            return 3;
        }
        if (percent >= 60) {
            return 2;
        }
        return 1;
    }

    private static int getTotalChunkCap(IMobPlayerData data) {
        int percent = MobAbilityRouter.getEffectivePercent(data);
        if (percent >= 100) {
            return 4;
        }
        if (percent >= 60) {
            return 3;
        }
        return 2;
    }

    private static long getHundredSpawnCadence(IMobPlayerData data) {
        return data.getQualityPreset().profile().scaleCadence(2L, 1L);
    }

    private static long getHundredOpeningSpawnCadence(IMobPlayerData data) {
        return data.getQualityPreset().profile().scaleCadence(1L, 1L);
    }

    private static long getHundredLaunchCadence(IMobPlayerData data) {
        return data.getQualityPreset().profile().scaleCadence(18L, 6L);
    }

    private static long getHundredOpeningLaunchCadence(IMobPlayerData data) {
        return data.getQualityPreset().profile().scaleCadence(10L, 3L);
    }

    private static long getQuestionSpawnCadence(IMobPlayerData data, MobQuestionPhase phase) {
        long base = switch (phase) {
            case PRESSURE -> 4L;
            case EXTRACTION_SURGE -> 2L;
            case CATASTROPHIC_CONTROL -> 1L;
            case AFTERMATH -> 3L;
        };
        return data.getQualityPreset().profile().scaleCadence(base, 1L);
    }

    private static long getQuestionOpeningSpawnCadence(IMobPlayerData data) {
        return data.getQualityPreset().profile().scaleCadence(1L, 1L);
    }

    private static long getQuestionLaunchCadence(IMobPlayerData data, MobQuestionPhase phase) {
        long base = switch (phase) {
            case PRESSURE -> 10L;
            case EXTRACTION_SURGE -> 4L;
            case CATASTROPHIC_CONTROL -> 2L;
            case AFTERMATH -> 6L;
        };
        return data.getQualityPreset().profile().scaleCadence(base, 1L);
    }

    private static long getQuestionOpeningLaunchCadence(IMobPlayerData data, MobQuestionPhase phase) {
        long base = switch (phase) {
            case PRESSURE -> 6L;
            case EXTRACTION_SURGE -> 3L;
            case CATASTROPHIC_CONTROL -> 2L;
            case AFTERMATH -> 4L;
        };
        return data.getQualityPreset().profile().scaleCadence(base, 1L);
    }

    private static long getPassiveSpawnCadence(IMobPlayerData data) {
        return data.getQualityPreset().profile().scaleCadence(28L, 8L);
    }
    private static int getQuestionChargeTicks(IMobPlayerData data, MobQuestionPhase phase) {
        return switch (phase) {
            case PRESSURE -> MobPsychicTuning.HEAVY_CHARGE_TICKS;
            case EXTRACTION_SURGE -> MobPsychicTuning.CATASTROPHIC_CHARGE_TICKS;
            case CATASTROPHIC_CONTROL -> MobPsychicTuning.CATASTROPHIC_CHARGE_TICKS;
            case AFTERMATH -> MobPsychicTuning.HEAVY_CHARGE_TICKS;
        };
    }

    private static int getPassivePresenceChargeTicks(IMobPlayerData data) {
        return data.getPercent() >= 95 ? MobPsychicTuning.HEAVY_CHARGE_TICKS : MobPsychicTuning.MEDIUM_CHARGE_TICKS;
    }

    private static int getImpactFragmentCount(MobMacroChunkEntity chunk) {
        double fragmentScale = Math.cbrt(chunk.getMassBlockCount());
        int fragments = 1 + Mth.floor((float) ((fragmentScale * 0.60D) + (chunk.getImpactStrength() * 1.35D)));
        if (chunk.isAutonomous()) {
            fragments += chunk.isStormPattern() ? 5 : 2;
        }
        int cap = chunk.isStormPattern() ? 18 : chunk.isAutonomous() ? 12 : 8;
        return Mth.clamp(fragments, 1, cap);
    }

    private static void applyTerrainAftermath(ServerPlayer player, Vec3 origin, MobMacroChunkEntity chunk) {
        ServerLevel level = player.serverLevel();
        BlockPos center = BlockPos.containing(origin);
        double eventScale = chunk.isStormPattern() ? (chunk.getWorldPattern() == MobMacroWorldPattern.CALAMITY ? 1.85D : 1.45D) : 1.0D;
        int radius = Mth.clamp(1 + Mth.floor((float) (((chunk.getLogicalMaxSpan() * 0.30D) + (chunk.getImpactStrength() * 0.65D)) * eventScale)), 1, chunk.isStormPattern() ? 9 : 5);
        int maxBroken = Mth.clamp(
                2 + Mth.floor((float) (((Math.cbrt(chunk.getMassBlockCount()) * 1.15D) + (chunk.getImpactStrength() * 2.10D)) * eventScale)) + (chunk.isAutonomous() ? 4 : 0),
                0,
                chunk.isStormPattern() ? 64 : 26
        );

        List<BlockPos> candidates = new ArrayList<>();
        double radiusSq = (radius + 0.35D) * (radius + 0.35D);
        for (int y = -2; y <= 3; y++) {
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = center.offset(x, y, z);
                    if (Vec3.atCenterOf(pos).distanceToSqr(origin) > radiusSq) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (!canBreakAftermathBlock(level, pos, state, chunk.isStormPattern())) {
                        continue;
                    }
                    candidates.add(pos.immutable());
                }
            }
        }

        candidates.sort(Comparator.comparingDouble(pos -> Vec3.atCenterOf(pos).distanceToSqr(origin)));
        int broken = 0;
        for (BlockPos pos : candidates) {
            if (broken >= maxBroken) {
                break;
            }
            if (level.destroyBlock(pos, false)) {
                broken++;
            }
        }
    }

    private static boolean canBreakAftermathBlock(ServerLevel level, BlockPos pos, BlockState state, boolean stormScale) {
        if (state.isAir()) {
            return false;
        }
        if (state.hasBlockEntity()) {
            return false;
        }
        if (!state.getFluidState().isEmpty()) {
            return false;
        }
        float destroySpeed = state.getDestroySpeed(level, pos);
        if (destroySpeed < 0.0F || destroySpeed > (stormScale ? 4.5F : 2.5F)) {
            return false;
        }
        if (state.getRenderShape() == RenderShape.INVISIBLE) {
            return false;
        }
        if (state.getCollisionShape(level, pos).isEmpty()) {
            return false;
        }

        for (BlockPos neighbor : new BlockPos[]{
                pos.above(),
                pos.north(),
                pos.south(),
                pos.east(),
                pos.west()
        }) {
            if (level.getBlockState(neighbor).isAir()) {
                return true;
            }
        }
        return false;
    }

    private static void applyExtractionRupture(ServerPlayer player, MassSample sample, ChunkProfile profile) {
        float intensity = Math.min(2.6F, 0.90F + (profile.impactStrength * 0.18F) + ((float) Math.cbrt(sample.blockCount) * 0.08F));
        ModNetworking.sendImpactFxToTracking(player.serverLevel(), sample.origin, intensity, 6, 1);
        int fragments = Mth.clamp(1 + Mth.floor((float) ((Math.cbrt(sample.blockCount) * 0.35D) + (profile.impactStrength * 0.24D))), 1, 6);
        MobDebrisController.spawnImpactFragments(
                player,
                sample.origin,
                new Vec3(0.0D, 0.35D, 0.0D),
                sample.primaryState,
                sample.secondaryState,
                sample.accentState,
                fragments,
                Math.max(1.4D, sample.sizeX * 0.22D),
                0.22D,
                1.2F,
                20 * 5
        );
    }

    private static ChunkProfile getAutonomousProfile(ServerPlayer player,
                                                     IMobPlayerData data,
                                                     OwnerState state,
                                                     boolean autonomous,
                                                     int chargeTicks,
                                                     MobQuestionPhase phase) {
        if (!autonomous) {
            return buildPassiveAutonomousProfile(player, data, chargeTicks, phase);
        }
        if (data.getMode() == MobPowerMode.HUNDRED) {
            return buildHundredHelixProfile(data, state);
        }
        if (data.getMode() == MobPowerMode.QUESTION) {
            return buildQuestionCatastropheProfile(data, phase);
        }
        return buildPassiveAutonomousProfile(player, data, chargeTicks, phase);
    }

    private static ChunkProfile buildPassiveAutonomousProfile(ServerPlayer player,
                                                              IMobPlayerData data,
                                                              int chargeTicks,
                                                              MobQuestionPhase phase) {
        var quality = data.getQualityPreset().profile();
        double scale = MobAbilityRouter.getPowerScale(data);
        double chargeFactor = MobPsychicTuning.getChargeFactor(data, chargeTicks);
        double nonlinear = Math.pow(scale, 1.85D);
        int halfHorizontal = 1 + Mth.floor((float) (1.0D + (nonlinear * 4.8D) + (chargeFactor * 6.0D) + (Math.pow(scale, 3.0D) * 2.8D)));
        int halfHeight = 1 + Mth.floor((float) (1.0D + (Math.pow(scale, 1.55D) * 2.4D) + (chargeFactor * 3.4D)));
        double massScale = Math.max(0.60D, quality.macroMassScale());
        halfHorizontal = Math.max(1, (int) Math.round(halfHorizontal * Math.sqrt(massScale)));
        halfHeight = Math.max(1, (int) Math.round(halfHeight * Math.sqrt(massScale)));
        halfHorizontal += 1;
        halfHeight += 1;

        int baseMaxBlocks = Math.min(MAX_CANDIDATE_BLOCKS,
                (2 * halfHorizontal + 1) * (2 * halfHorizontal + 1) * (2 * halfHeight + 1));
        int maxBlocks = quality.scaleMacroMass(baseMaxBlocks, 16, MAX_CANDIDATE_BLOCKS);
        int minBlocks = Math.max(4, Math.min(maxBlocks, Mth.floor(maxBlocks * 0.12F)));
        double range = 5.5D + (Math.pow(scale, 0.80D) * 18.0D) + (chargeFactor * 7.0D) + 6.0D;
        double holdDistance = 3.4D + (Math.pow(scale, 0.75D) * 4.0D) + (chargeFactor * 1.4D);
        double holdVerticalOffset = 0.8D + (Math.pow(scale, 0.65D) * 1.8D) + (chargeFactor * 0.65D) + 0.6D;
        float impactStrength = (float) (0.9D + (scale * 1.6D) + (chargeFactor * 1.10D) + 0.35D);
        double launchSpeed = 0.70D + (scale * 1.35D) + (chargeFactor * 0.40D) + 0.20D;
        int timeoutTicks = 20 * 26;
        ExtractionBand preferredBand = phase == MobQuestionPhase.AFTERMATH ? ExtractionBand.OUTER : ExtractionBand.PRIMARY;
        double minimumSuitability = preferredBand == ExtractionBand.OUTER ? 0.22D : 0.45D;
        return new ChunkProfile(range, halfHorizontal, halfHeight, maxBlocks, minBlocks,
                holdDistance, holdVerticalOffset, impactStrength, launchSpeed, timeoutTicks,
                preferredBand, minimumSuitability, chargeFactor,
                3, 4, 5, Math.max(3, minBlocks / 4), null,
                MobMacroWorldPattern.ORBIT, 0.0D, 0.0D, 0.0D,
                0.0D, 0.0D, 0.0D);
    }

    private static ChunkProfile buildHundredHelixProfile(IMobPlayerData data, OwnerState state) {
        var quality = data.getQualityPreset().profile();
        double scale = MobAbilityRouter.getPowerScale(data);
        double massScale = Math.max(1.0D, quality.macroMassScale());
        double multiplier = Math.sqrt(massScale);
        int halfHorizontal = Math.max(7, (int) Math.round((9.0D + (scale * 5.8D)) * multiplier));
        int halfHeight = Math.max(3, (int) Math.round((4.0D + (scale * 3.0D)) * multiplier));
        int baseMaxBlocks = Math.min(MAX_CANDIDATE_BLOCKS,
                (2 * halfHorizontal + 1) * (2 * halfHorizontal + 1) * (2 * halfHeight + 1));
        int targetBase = 780 + Mth.floor((float) (scale * 1080.0D));
        int maxBlocks = Math.min(baseMaxBlocks, quality.scaleMacroMass(targetBase, 220, MAX_CANDIDATE_BLOCKS));
        int minBlocks = Math.max(140, Math.min(maxBlocks, Mth.floor(maxBlocks * 0.24F)));
        MobMacroWorldPattern pattern = (state != null && (state.autonomousSpawnIndex++ & 1) == 0)
                ? MobMacroWorldPattern.HELIX_LEFT
                : MobMacroWorldPattern.HELIX_RIGHT;
        return new ChunkProfile(
                0.0D,
                halfHorizontal,
                halfHeight,
                maxBlocks,
                minBlocks,
                110.0D + (scale * 56.0D),
                14.0D + (scale * 6.0D),
                (float) (3.8D + (scale * 3.0D)),
                1.22D + (scale * 0.78D),
                20 * 80,
                ExtractionBand.OUTER,
                0.0D,
                1.0D,
                8,
                12,
                15,
                Math.max(18, minBlocks / 6),
                null,
                pattern,
                180.0D + (scale * 160.0D),
                0.28D + (scale * 0.14D),
                12.0D + (scale * 6.0D),
                44.0D + (scale * 22.0D),
                220.0D + (scale * 120.0D),
                0.0D
        );
    }

    private static ChunkProfile buildHundredOpeningProfile(IMobPlayerData data, OwnerState state) {
        var quality = data.getQualityPreset().profile();
        double scale = MobAbilityRouter.getPowerScale(data);
        double massScale = Math.max(1.05D, quality.macroMassScale());
        double multiplier = Math.sqrt(massScale);
        int halfHorizontal = Math.max(9, (int) Math.round((11.0D + (scale * 7.0D)) * multiplier));
        int halfHeight = Math.max(4, (int) Math.round((4.5D + (scale * 3.8D)) * multiplier));
        int baseMaxBlocks = Math.min(MAX_CANDIDATE_BLOCKS,
                (2 * halfHorizontal + 1) * (2 * halfHorizontal + 1) * (2 * halfHeight + 1));
        int targetBase = 1500 + Mth.floor((float) (scale * 2200.0D));
        int maxBlocks = Math.min(baseMaxBlocks, quality.scaleMacroMass(targetBase, 420, MAX_CANDIDATE_BLOCKS));
        int minBlocks = Math.max(220, Math.min(maxBlocks, Mth.floor(maxBlocks * 0.26F)));
        MobMacroWorldPattern pattern = (state != null && (state.autonomousSpawnIndex++ & 1) == 0)
                ? MobMacroWorldPattern.HELIX_LEFT
                : MobMacroWorldPattern.HELIX_RIGHT;
        return new ChunkProfile(
                0.0D,
                halfHorizontal,
                halfHeight,
                maxBlocks,
                minBlocks,
                140.0D + (scale * 70.0D),
                18.0D + (scale * 8.0D),
                (float) (5.4D + (scale * 3.6D)),
                1.38D + (scale * 0.82D),
                20 * 95,
                ExtractionBand.OUTER,
                0.0D,
                1.0D,
                10,
                14,
                18,
                Math.max(24, minBlocks / 6),
                null,
                pattern,
                240.0D + (scale * 180.0D),
                0.40D + (scale * 0.18D),
                18.0D + (scale * 8.0D),
                52.0D + (scale * 24.0D),
                260.0D + (scale * 140.0D),
                0.0D
        );
    }

    private static ChunkProfile buildQuestionCatastropheProfile(IMobPlayerData data, MobQuestionPhase phase) {
        var quality = data.getQualityPreset().profile();
        double scale = MobAbilityRouter.getPowerScale(data);
        double massScale = Math.max(1.0D, quality.macroMassScale());
        double multiplier = Math.sqrt(massScale);
        double phaseScale = switch (phase) {
            case PRESSURE -> 1.0D;
            case EXTRACTION_SURGE -> 1.45D;
            case CATASTROPHIC_CONTROL -> 1.95D;
            case AFTERMATH -> 1.20D;
        };
        int halfHorizontal = Math.max(7, (int) Math.round((8.0D + (scale * 5.8D) + phaseScale) * multiplier));
        int halfHeight = Math.max(4, (int) Math.round((4.0D + (scale * 4.2D) + phaseScale) * multiplier));
        int baseMaxBlocks = Math.min(MAX_CANDIDATE_BLOCKS,
                (2 * halfHorizontal + 1) * (2 * halfHorizontal + 1) * (2 * halfHeight + 1));
        int targetBase = switch (phase) {
            case PRESSURE -> 520;
            case EXTRACTION_SURGE -> 1200;
            case CATASTROPHIC_CONTROL -> 2200;
            case AFTERMATH -> 900;
        };
        int maxBlocks = Math.min(baseMaxBlocks,
                quality.scaleMacroMass(targetBase + Mth.floor((float) (scale * 880.0D)), 180, MAX_CANDIDATE_BLOCKS));
        int minBlocks = Math.max(120, Math.min(maxBlocks, Mth.floor(maxBlocks * 0.22F)));
        double holdDistance = switch (phase) {
            case PRESSURE -> 38.0D + (scale * 16.0D);
            case EXTRACTION_SURGE -> 62.0D + (scale * 24.0D);
            case CATASTROPHIC_CONTROL -> 92.0D + (scale * 34.0D);
            case AFTERMATH -> 52.0D + (scale * 20.0D);
        };
        double holdVerticalOffset = switch (phase) {
            case PRESSURE -> 14.0D;
            case EXTRACTION_SURGE -> 20.0D;
            case CATASTROPHIC_CONTROL -> 28.0D;
            case AFTERMATH -> 18.0D;
        };
        float impactStrength = switch (phase) {
            case PRESSURE -> (float) (3.0D + (scale * 1.4D));
            case EXTRACTION_SURGE -> (float) (4.8D + (scale * 2.2D));
            case CATASTROPHIC_CONTROL -> (float) (6.5D + (scale * 2.8D));
            case AFTERMATH -> (float) (4.0D + (scale * 1.8D));
        };
        double launchSpeed = 1.45D + (scale * 0.95D);
        int timeoutTicks = switch (phase) {
            case PRESSURE -> 20 * 60;
            case EXTRACTION_SURGE -> 20 * 72;
            case CATASTROPHIC_CONTROL -> 20 * 96;
            case AFTERMATH -> 20 * 54;
        };
        double verticalSpan = switch (phase) {
            case PRESSURE -> 80.0D;
            case EXTRACTION_SURGE -> 140.0D;
            case CATASTROPHIC_CONTROL -> 220.0D;
            case AFTERMATH -> 110.0D;
        } + (scale * 28.0D);
        double verticalRate = switch (phase) {
            case PRESSURE -> 0.08D;
            case EXTRACTION_SURGE -> 0.14D;
            case CATASTROPHIC_CONTROL -> 0.18D;
            case AFTERMATH -> 0.06D;
        };
        double driftScale = switch (phase) {
            case PRESSURE -> 20.0D;
            case EXTRACTION_SURGE -> 32.0D;
            case CATASTROPHIC_CONTROL -> 52.0D;
            case AFTERMATH -> 26.0D;
        } + (scale * 3.5D);
        double sampleMinRadius = switch (phase) {
            case PRESSURE -> 28.0D;
            case EXTRACTION_SURGE -> 34.0D;
            case CATASTROPHIC_CONTROL -> 40.0D;
            case AFTERMATH -> 30.0D;
        };
        double sampleMaxRadius = switch (phase) {
            case PRESSURE -> 120.0D;
            case EXTRACTION_SURGE -> 190.0D;
            case CATASTROPHIC_CONTROL -> 260.0D;
            case AFTERMATH -> 150.0D;
        } + (scale * 24.0D);
        return new ChunkProfile(
                0.0D,
                halfHorizontal,
                halfHeight,
                maxBlocks,
                minBlocks,
                holdDistance,
                holdVerticalOffset,
                impactStrength,
                launchSpeed,
                timeoutTicks,
                phase == MobQuestionPhase.AFTERMATH ? ExtractionBand.OUTER : ExtractionBand.PRIMARY,
                0.0D,
                1.0D,
                phase == MobQuestionPhase.CATASTROPHIC_CONTROL ? 8 : 7,
                14,
                16,
                Math.max(14, minBlocks / 7),
                null,
                MobMacroWorldPattern.CALAMITY,
                verticalSpan,
                verticalRate,
                driftScale,
                sampleMinRadius,
                sampleMaxRadius,
                0.0D
        );
    }

    private static ChunkProfile buildQuestionOpeningProfile(IMobPlayerData data) {
        var quality = data.getQualityPreset().profile();
        double scale = MobAbilityRouter.getPowerScale(data);
        double massScale = Math.max(1.05D, quality.macroMassScale());
        double multiplier = Math.sqrt(massScale);
        int halfHorizontal = Math.max(9, (int) Math.round((10.0D + (scale * 6.8D)) * multiplier));
        int halfHeight = Math.max(5, (int) Math.round((5.0D + (scale * 4.2D)) * multiplier));
        int baseMaxBlocks = Math.min(MAX_CANDIDATE_BLOCKS,
                (2 * halfHorizontal + 1) * (2 * halfHorizontal + 1) * (2 * halfHeight + 1));
        int targetBase = 1800 + Mth.floor((float) (scale * 2600.0D));
        int maxBlocks = Math.min(baseMaxBlocks, quality.scaleMacroMass(targetBase, 360, MAX_CANDIDATE_BLOCKS));
        int minBlocks = Math.max(180, Math.min(maxBlocks, Mth.floor(maxBlocks * 0.20F)));
        return new ChunkProfile(
                0.0D,
                halfHorizontal,
                halfHeight,
                maxBlocks,
                minBlocks,
                64.0D + (scale * 30.0D),
                18.0D + (scale * 10.0D),
                (float) (6.0D + (scale * 3.0D)),
                1.75D + (scale * 1.0D),
                20 * 96,
                ExtractionBand.PRIMARY,
                0.0D,
                1.0D,
                9,
                16,
                18,
                Math.max(16, minBlocks / 7),
                null,
                MobMacroWorldPattern.CALAMITY,
                180.0D + (scale * 120.0D),
                0.12D + (scale * 0.08D),
                54.0D + (scale * 18.0D),
                20.0D,
                160.0D + (scale * 100.0D),
                0.0D
        );
    }
    private static ChunkProfile getControlledProfile(ServerPlayer player,
                                                     IMobPlayerData data,
                                                     ControlledLiftTier tier,
                                                     int chargeTicks) {
        var quality = data.getQualityPreset().profile();
        double scale = MobAbilityRouter.getPowerScale(data);
        double chargeFactor = getControlledChargeFactor(data, chargeTicks);
        double massScale = Math.max(0.65D, quality.macroMassScale());
        double massMultiplier = Math.sqrt(massScale);

        int halfHorizontalBase = switch (tier) {
            case QUICK_SLAB -> 2;
            case HEAVY_SLAB -> 3;
            case LARGE_CLUSTER -> 4;
            case MAJOR_LANDMASS -> 5;
        };
        int halfHeightBase = switch (tier) {
            case QUICK_SLAB -> 1;
            case HEAVY_SLAB -> 1;
            case LARGE_CLUSTER -> 2;
            case MAJOR_LANDMASS -> 3;
        };
        int halfHorizontal = Math.max(1, (int) Math.round((halfHorizontalBase + (scale * 1.6D) + (chargeFactor * 1.8D)) * massMultiplier));
        int halfHeight = Math.max(1, (int) Math.round((halfHeightBase + (scale * 0.9D) + (chargeFactor * 1.2D)) * massMultiplier));

        int baseMaxBlocks = switch (tier) {
            case QUICK_SLAB -> 18;
            case HEAVY_SLAB -> 48;
            case LARGE_CLUSTER -> 110;
            case MAJOR_LANDMASS -> 220;
        };
        int minBlocksBase = switch (tier) {
            case QUICK_SLAB -> 6;
            case HEAVY_SLAB -> 16;
            case LARGE_CLUSTER -> 40;
            case MAJOR_LANDMASS -> 84;
        };
        int scaledBase = (int) Math.round(baseMaxBlocks * (0.85D + (scale * 0.45D) + (chargeFactor * 0.35D)));
        int maxBlocks = quality.scaleMacroMass(scaledBase, minBlocksBase, MAX_CANDIDATE_BLOCKS);
        int minBlocks = Math.min(maxBlocks, Math.max(4, (int) Math.round(minBlocksBase * Math.max(0.75D, Math.sqrt(massScale)))));

        double range = 6.0D + (Math.pow(scale, 0.80D) * 12.0D) + (chargeFactor * 4.5D) + (tier.ordinal() * 1.2D);
        double holdDistance = 3.5D + (Math.pow(scale, 0.75D) * 3.8D) + (chargeFactor * 0.9D) + (tier.ordinal() * 0.30D);
        double holdVerticalOffset = 0.9D + (Math.pow(scale, 0.65D) * 1.8D) + (chargeFactor * 0.45D) + (tier.ordinal() * 0.22D);
        float impactStrength = (float) (1.0D + (scale * 1.4D) + (chargeFactor * 0.75D) + (tier.ordinal() * 0.28D));
        double launchSpeed = 0.80D + (scale * 1.15D) + (chargeFactor * 0.25D) + (tier.ordinal() * 0.10D);

        int anchorSearchRadius = switch (tier) {
            case QUICK_SLAB -> 2;
            case HEAVY_SLAB -> 3;
            case LARGE_CLUSTER -> 4;
            case MAJOR_LANDMASS -> 5;
        };
        int anchorSearchAbove = switch (tier) {
            case QUICK_SLAB -> 4;
            case HEAVY_SLAB -> 5;
            case LARGE_CLUSTER -> 6;
            case MAJOR_LANDMASS -> 7;
        };
        int anchorSearchBelow = switch (tier) {
            case QUICK_SLAB -> 5;
            case HEAVY_SLAB -> 6;
            case LARGE_CLUSTER -> 7;
            case MAJOR_LANDMASS -> 8;
        };
        int minimumSurfaceBlocks = switch (tier) {
            case QUICK_SLAB -> 2;
            case HEAVY_SLAB -> 4;
            case LARGE_CLUSTER -> 8;
            case MAJOR_LANDMASS -> 14;
        };
        ExtractionBand preferredBand = switch (tier) {
            case QUICK_SLAB -> ExtractionBand.TRANSITION;
            case HEAVY_SLAB, LARGE_CLUSTER -> ExtractionBand.PRIMARY;
            case MAJOR_LANDMASS -> ExtractionBand.OUTER;
        };

        return new ChunkProfile(range, halfHorizontal, halfHeight, maxBlocks, minBlocks,
                holdDistance, holdVerticalOffset, impactStrength, launchSpeed, 20 * 18,
                preferredBand, 0.0D, chargeFactor,
                anchorSearchRadius, anchorSearchAbove, anchorSearchBelow, minimumSurfaceBlocks, tier,
                MobMacroWorldPattern.ORBIT, 0.0D, 0.0D, 0.0D,
                0.0D, 0.0D, 0.0D);
    }

    private record ChunkProfile(double range,
                                int halfHorizontal,
                                int halfHeight,
                                int maxBlocks,
                                int minBlocks,
                                double holdDistance,
                                double holdVerticalOffset,
                                float impactStrength,
                                double launchSpeed,
                                int timeoutTicks,
                                ExtractionBand preferredBand,
                                double minimumSuitability,
                                double chargeFactor,
                                int anchorSearchRadius,
                                int anchorSearchAbove,
                                int anchorSearchBelow,
                                int minimumSurfaceBlocks,
                                ControlledLiftTier controlledTier,
                                MobMacroWorldPattern worldPattern,
                                double worldVerticalSpan,
                                double worldVerticalRate,
                                double worldDriftScale,
                                double sampleMinRadius,
                                double sampleMaxRadius,
                                double sampleHeightBias) {}

    private record MassSample(Vec3 origin,
                              LinkedHashMap<BlockPos, BlockState> removedBlocks,
                              BlockState primaryState,
                              BlockState secondaryState,
                              BlockState accentState,
                              int sizeX,
                              int sizeY,
                              int sizeZ,
                              int blockCount,
                              double suspensionAngle) {}

    private record ControlledSampleAttempt(MassSample sample, ControlledFailureReason failureReason) {
        private static ControlledSampleAttempt success(MassSample sample) {
            return new ControlledSampleAttempt(sample, null);
        }

        private static ControlledSampleAttempt failure(ControlledFailureReason failureReason) {
            return new ControlledSampleAttempt(null, failureReason);
        }

        private boolean success() {
            return sample != null;
        }
    }

    private enum ExtractionBand {
        PRIMARY,
        TRANSITION,
        OUTER
    }

    private enum ControlledLiftTier {
        QUICK_SLAB,
        HEAVY_SLAB,
        LARGE_CLUSTER,
        MAJOR_LANDMASS
    }

    private enum ControlledFailureReason {
        GRIP_SATURATED("Your psychic grip is saturated. Launch the terrain you already hold first.", 90),
        PRESSURE_THIN("Your psychic pressure is stretched thin. Let the field recover for a moment.", 80),
        PROTECTED_RADIUS("Too close to your body. Aim farther out before tearing terrain free.", 70),
        WATERLOGGED("That terrain is too waterlogged to grip cleanly.", 60),
        TOO_ROOTED("That terrain is too buried to tear out intact.", 50),
        TOO_THIN("That surface is too thin to hold together.", 40),
        TERRAIN_SHIFTED("The terrain shifted before the lock completed.", 30),
        NO_SURFACE("No coherent surface is in your sightline.", 20);

        private final String message;
        private final int priority;

        ControlledFailureReason(String message, int priority) {
            this.message = message;
            this.priority = priority;
        }

        private String message() {
            return message;
        }
    }

    private static final class ControlledFailureTracker {
        private ControlledFailureReason bestReason;

        private void record(ControlledFailureReason reason) {
            if (reason == null) {
                return;
            }
            if (bestReason == null || reason.priority > bestReason.priority) {
                bestReason = reason;
            }
        }

        private ControlledFailureReason bestOr(ControlledFailureReason fallback) {
            return bestReason != null ? bestReason : fallback;
        }
    }

    private static int getAverageAutonomousBlockCount(OwnerState state) {
        int total = 0;
        int count = 0;
        for (MobMacroChunkEntity chunk : state.chunks) {
            if (chunk != null && !chunk.isRemoved() && chunk.isAutonomous()) {
                total += chunk.getMassBlockCount();
                count++;
            }
        }
        return count == 0 ? 0 : Math.round((float) total / (float) count);
    }

    private static void recordTerrainRemoved(ServerPlayer player, OwnerState state, int blockCount) {
        long gameTime = player.level().getGameTime();
        MobStateAccess.get(player).ifPresent(data -> {
            if (data.getMode() == MobPowerMode.HUNDRED
                    && state.hundredEntryGameTime > 0L
                    && (gameTime - state.hundredEntryGameTime) <= (20L * 5L)) {
                state.hundredEntryRemovedBlocks += blockCount;
            } else if (data.getMode() == MobPowerMode.QUESTION
                    && state.questionEntryGameTime > 0L
                    && (gameTime - state.questionEntryGameTime) <= (20L * 10L)) {
                state.questionEntryRemovedBlocks += blockCount;
            }
        });
    }

    private static String getRemovalWindowDiagnostics(ServerPlayer player, OwnerState state) {
        return MobStateAccess.get(player)
                .map(data -> {
                    if (data.getMode() == MobPowerMode.HUNDRED) {
                        return String.format(" removed_5s=%d", state.hundredEntryRemovedBlocks);
                    }
                    if (data.getMode() == MobPowerMode.QUESTION) {
                        return String.format(" removed_10s=%d", state.questionEntryRemovedBlocks);
                    }
                    return "";
                })
                .orElse("");
    }

    private static void emitWaveDiagnostics(ServerPlayer player,
                                            OwnerState state,
                                            String label,
                                            int seeded,
                                            int targetActive) {
        if (!DEBUG_DIAGNOSTICS) {
            return;
        }
        int active = autonomousCount(state);
        int averageBlocks = getAverageAutonomousBlockCount(state);
        String message = String.format("%s seeded=%d target=%d active_autonomous=%d avg_blocks=%d%s",
                label, seeded, targetActive, active, averageBlocks, getRemovalWindowDiagnostics(player, state));
        player.displayClientMessage(Component.literal("[MobDbg] " + message), true);
        Determinant.LOGGER.info("[MobMacro] {} {}", player.getScoreboardName(), message);
    }

    private static void emitRuntimeDiagnostics(ServerPlayer player, IMobPlayerData data, OwnerState state, MobQuestionPhase phase) {
        if (!DEBUG_DIAGNOSTICS) {
            return;
        }
        long gameTime = player.level().getGameTime();
        if (gameTime < state.nextDiagnosticGameTime) {
            return;
        }
        state.nextDiagnosticGameTime = gameTime + 20L;
        int autonomous = autonomousCount(state);
        int averageBlocks = getAverageAutonomousBlockCount(state);
        String pattern = getRuntimePatternLabel(data, phase);
        String message = String.format("pattern=%s active_autonomous=%d avg_blocks=%d opening=%s%s",
                pattern, autonomous, averageBlocks, getOpeningLabel(data, state, gameTime), getRemovalWindowDiagnostics(player, state));
        player.displayClientMessage(Component.literal("[MobDbg] " + message), true);
        Determinant.LOGGER.info("[MobMacro] {} runtime {}", player.getScoreboardName(), message);
    }

    private static String getOpeningLabel(IMobPlayerData data, OwnerState state, long gameTime) {
        if (data.getMode() == MobPowerMode.HUNDRED) {
            return Boolean.toString(isHundredOpeningActive(state, gameTime));
        }
        if (data.getMode() == MobPowerMode.QUESTION) {
            return Boolean.toString(isQuestionOpeningActive(state, gameTime));
        }
        return "false";
    }
    private static String getRuntimePatternLabel(IMobPlayerData data, MobQuestionPhase phase) {
        if (data.getMode() == MobPowerMode.HUNDRED) {
            return "HELIX";
        }
        if (data.getMode() == MobPowerMode.QUESTION) {
            return "CALAMITY_" + phase.name();
        }
        return "ORBIT";
    }

    private static void logAutonomousSpawn(ServerPlayer player, MobMacroWorldPattern pattern, boolean success, String detail) {
        String status = success ? "success" : "failure";
        if (success) {
            Determinant.LOGGER.info("[MobMacro] {} autonomous spawn {} pattern={} {}",
                    player.getScoreboardName(), status, pattern.name(), detail);
        } else {
            Determinant.LOGGER.warn("[MobMacro] {} autonomous spawn {} pattern={} {}",
                    player.getScoreboardName(), status, pattern.name(), detail);
        }
    }

    private static final class OwnerState {
        private final Set<MobMacroChunkEntity> chunks = new LinkedHashSet<>();
        private long nextHundredSpawnGameTime;
        private long nextHundredLaunchGameTime;
        private long nextQuestionSpawnGameTime;
        private long nextQuestionLaunchGameTime;
        private long nextPassiveSpawnGameTime;
        private long nextStormCollisionGameTime;
        private long nextDiagnosticGameTime;
        private long hundredEntryGameTime;
        private long questionEntryGameTime;
        private long hundredEntryRemovedBlocks;
        private long questionEntryRemovedBlocks;
        private long hundredOpeningEndGameTime;
        private long hundredLaunchLockEndGameTime;
        private long questionOpeningEndGameTime;
        private long questionLaunchLockEndGameTime;
        private int autonomousSpawnIndex;
        private MobPowerMode lastMode = MobPowerMode.NORMAL;
        private MobQuestionPhase lastQuestionPhase = MobQuestionPhase.PRESSURE;

        private int controlledCount() {
            int count = 0;
            for (MobMacroChunkEntity chunk : chunks) {
                if (chunk != null && !chunk.isRemoved() && !chunk.isAutonomous()) {
                    count++;
                }
            }
            return count;
        }
    }
}