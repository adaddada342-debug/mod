package com.example.examplemod.mob.server.macro;

import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.entity.MobMacroChunkEntity;
import com.example.examplemod.mob.server.MobPsychicFieldService;
import com.example.examplemod.mob.server.MobPsychicTuning;
import com.example.examplemod.mob.server.ability.MobAbilityRouter;
import com.example.examplemod.mob.server.audio.MobAudioSyncController;
import com.example.examplemod.mob.server.debris.MobDebrisController;
import com.example.examplemod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class MobMacroChunkController {

    private static final int MAX_ACTIVE_MACRO_CHUNKS = 4;
    private static final int MAX_CANDIDATE_BLOCKS = 1400;

    private static final Map<UUID, OwnerState> OWNER_STATES = new HashMap<>();

    private MobMacroChunkController() {}

    public static void tickOwner(ServerPlayer player, IMobPlayerData data) {
        OwnerState state = OWNER_STATES.get(player.getUUID());
        if (state == null) {
            if (data.getMode() != MobPowerMode.QUESTION) {
                return;
            }
            state = OWNER_STATES.computeIfAbsent(player.getUUID(), ignored -> new OwnerState());
        }

        reconcileState(state);
        discardInvalidAutonomous(state, data.getMode() == MobPowerMode.QUESTION);

        if (data.getMode() == MobPowerMode.QUESTION) {
            tickQuestionCatastrophe(player, data, state);
        }

        if (state.chunks.isEmpty()) {
            OWNER_STATES.remove(player.getUUID());
        }
    }

    public static boolean activate(ServerPlayer player, IMobPlayerData data) {
        OwnerState state = OWNER_STATES.computeIfAbsent(player.getUUID(), ignored -> new OwnerState());
        reconcileState(state);

        MobMacroChunkEntity held = findHeldChunk(state, false);
        if (held != null) {
            return launchControlledChunk(player, data, held);
        }

        if (state.controlledCount() >= getControlledChunkCap(data) || state.chunks.size() >= getTotalChunkCap(data)) {
            return false;
        }

        return liftChunk(player, data, false, state);
    }

    public static boolean hasHeldChunk(ServerPlayer player) {
        OwnerState state = OWNER_STATES.get(player.getUUID());
        if (state == null) {
            return false;
        }
        reconcileState(state);
        return findHeldChunk(state, false) != null;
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
    }

    private static void tickQuestionCatastrophe(ServerPlayer player, IMobPlayerData data, OwnerState state) {
        long gameTime = player.level().getGameTime();
        int desiredActiveBase = 1 + Mth.floor(MobAbilityRouter.getPowerScale(data) * 3.0D);
        int desiredActive = Math.min(MAX_ACTIVE_MACRO_CHUNKS,
                data.getQualityPreset().profile().scaleCount(desiredActiveBase, 1, MAX_ACTIVE_MACRO_CHUNKS));

        if (gameTime >= state.nextQuestionSpawnGameTime && state.chunks.size() < desiredActive) {
            boolean lifted = liftChunk(player, data, true, state);
            state.nextQuestionSpawnGameTime = gameTime + (lifted ? getQuestionSpawnCadence(data) : 16L);
        }

        if (gameTime >= state.nextQuestionLaunchGameTime) {
            MobMacroChunkEntity held = findHeldChunk(state, true);
            if (held != null) {
                LivingEntity target = acquireQuestionTarget(player, data);
                boolean launched = launchQuestionChunk(player, data, held, target);
                state.nextQuestionLaunchGameTime = gameTime + (launched ? getQuestionLaunchCadence(data) : 10L);
            }
        }
    }
    private static boolean liftChunk(ServerPlayer player, IMobPlayerData data, boolean autonomous, OwnerState state) {
        SampleProfile profile = getProfile(data, autonomous);
        MassSample sample = collectMassSample(player, data, profile, autonomous);
        if (sample == null) {
            return false;
        }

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
        entity.beginRise(profile.holdDistance, profile.holdVerticalOffset, sample.suspensionAngle, profile.impactStrength);

        if (!player.serverLevel().addFreshEntity(entity)) {
            restoreRemovedBlocks(player.serverLevel(), sample.removedBlocks);
            return false;
        }

        state.chunks.add(entity);
        if (!autonomous) {
            MobAudioSyncController.playCue(player, MobAudioCue.TELEKINETIC_GRAB);
        }
        return true;
    }

    private static boolean launchControlledChunk(ServerPlayer player, IMobPlayerData data, MobMacroChunkEntity held) {
        SampleProfile profile = getProfile(data, false);
        Vec3 direction = player.getLookAngle().normalize();
        Vec3 velocity = direction.scale(profile.launchSpeed).add(0.0D, 0.18D + (profile.impactStrength * 0.08D), 0.0D);
        held.launch(velocity, profile.impactStrength);
        MobAudioSyncController.playCue(player, MobAudioCue.PSYCHIC_SHOCKWAVE);
        return true;
    }

    private static boolean launchQuestionChunk(ServerPlayer player, IMobPlayerData data,
                                               MobMacroChunkEntity held, LivingEntity target) {
        SampleProfile profile = getProfile(data, true);
        Vec3 direction;
        if (target != null) {
            direction = target.getEyePosition().subtract(held.position()).normalize();
        } else {
            Vec3 fallback = player.getLookAngle();
            if (fallback.lengthSqr() < 0.0001D) {
                fallback = new Vec3(0.0D, 0.15D, 1.0D);
            }
            direction = fallback.normalize();
        }
        Vec3 velocity = direction.scale(profile.launchSpeed + 0.35D).add(0.0D, 0.10D, 0.0D);
        held.launch(velocity, profile.impactStrength + 0.35F);
        return true;
    }

    private static MassSample collectMassSample(ServerPlayer player, IMobPlayerData data,
                                                SampleProfile profile, boolean autonomous) {
        ServerLevel level = player.serverLevel();
        Vec3 targetPoint = autonomous ? getAutonomousTargetPoint(player, data, profile.range) : getAimedTargetPoint(player, profile.range);
        BlockPos anchor = findAnchorPosition(level, player, targetPoint, autonomous);
        if (anchor == null) {
            return null;
        }

        List<BlockPos> candidates = collectCandidates(anchor, profile);
        LinkedHashMap<BlockPos, BlockState> selected = new LinkedHashMap<>();
        for (BlockPos pos : candidates) {
            if (autonomous && isWithinAutonomousProtectedRadius(player, pos)) {
                continue;
            }

            BlockState state = level.getBlockState(pos);
            if (!isSafeLiftBlock(level, pos, state, player)) {
                continue;
            }
            selected.put(pos.immutable(), state);
            if (selected.size() >= profile.maxBlocks) {
                break;
            }
        }

        if (selected.size() < profile.minBlocks) {
            return null;
        }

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

    private static Vec3 getAimedTargetPoint(ServerPlayer player, double range) {
        HitResult hit = player.pick(range, 0.0F, false);
        return hit.getLocation();
    }

    private static Vec3 getAutonomousTargetPoint(ServerPlayer player, IMobPlayerData data, double range) {
        LivingEntity target = acquireQuestionTarget(player, data);
        if (target != null) {
            return target.position();
        }
        double angle = player.getRandom().nextDouble() * (Math.PI * 2.0D);
        double minRadius = MobPsychicTuning.QUESTION_TERRAIN_PROTECTED_RADIUS + 1.0D;
        double radius = minRadius + player.getRandom().nextDouble() * Math.max(2.0D, range * 0.45D);
        return player.position().add(Math.cos(angle) * radius, 0.0D, Math.sin(angle) * radius);
    }

    private static BlockPos findAnchorPosition(ServerLevel level, ServerPlayer player, Vec3 targetPoint, boolean autonomous) {
        BlockPos center = BlockPos.containing(targetPoint);
        for (int horizontal = 0; horizontal <= 2; horizontal++) {
            for (int dy = 3; dy >= -4; dy--) {
                for (int dx = -horizontal; dx <= horizontal; dx++) {
                    for (int dz = -horizontal; dz <= horizontal; dz++) {
                        BlockPos pos = center.offset(dx, dy, dz);
                        if (autonomous && isWithinAutonomousProtectedRadius(player, pos)) {
                            continue;
                        }
                        BlockState state = level.getBlockState(pos);
                        if (isSafeLiftBlock(level, pos, state, player)) {
                            return pos;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static List<BlockPos> collectCandidates(BlockPos anchor, SampleProfile profile) {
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

    private static boolean isWithinAutonomousProtectedRadius(ServerPlayer player, BlockPos pos) {
        Vec3 center = Vec3.atCenterOf(pos);
        double dx = center.x - player.getX();
        double dz = center.z - player.getZ();
        return ((dx * dx) + (dz * dz)) < MobPsychicTuning.QUESTION_TERRAIN_PROTECTED_RADIUS_SQ;
    }

    private static void reconcileState(OwnerState state) {
        state.chunks.removeIf(chunk -> chunk == null || chunk.isRemoved());
    }

    private static void discardInvalidAutonomous(OwnerState state, boolean questionMode) {
        if (questionMode) {
            return;
        }
        for (MobMacroChunkEntity chunk : new ArrayList<>(state.chunks)) {
            if (chunk != null && !chunk.isRemoved() && chunk.isAutonomous()) {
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
            return 3;
        }
        if (percent >= 60) {
            return 2;
        }
        return 1;
    }

    private static long getQuestionSpawnCadence(IMobPlayerData data) {
        long base = Math.max(8L, 22L - Math.round(MobAbilityRouter.getPowerScale(data) * 10.0D));
        return data.getQualityPreset().profile().scaleCadence(base, 6L);
    }

    private static long getQuestionLaunchCadence(IMobPlayerData data) {
        long base = Math.max(6L, 18L - Math.round(MobAbilityRouter.getPowerScale(data) * 8.0D));
        return data.getQualityPreset().profile().scaleCadence(base, 5L);
    }

    private static int getImpactFragmentCount(MobMacroChunkEntity chunk) {
        double fragmentScale = Math.cbrt(chunk.getMassBlockCount());
        int fragments = 1 + Mth.floor((float) ((fragmentScale * 0.60D) + (chunk.getImpactStrength() * 1.35D)));
        if (chunk.isAutonomous()) {
            fragments += 2;
        }
        int cap = chunk.isAutonomous() ? 12 : 8;
        return Mth.clamp(fragments, 1, cap);
    }

    private static void applyTerrainAftermath(ServerPlayer player, Vec3 origin, MobMacroChunkEntity chunk) {
        ServerLevel level = player.serverLevel();
        BlockPos center = BlockPos.containing(origin);
        int radius = Mth.clamp(1 + Mth.floor((float) ((chunk.getLogicalMaxSpan() * 0.30D) + (chunk.getImpactStrength() * 0.65D))), 1, 5);
        int maxBroken = Mth.clamp(
                2 + Mth.floor((float) ((Math.cbrt(chunk.getMassBlockCount()) * 1.15D) + (chunk.getImpactStrength() * 2.10D))) + (chunk.isAutonomous() ? 4 : 0),
                0,
                26
        );

        List<BlockPos> candidates = new ArrayList<>();
        double radiusSq = (radius + 0.35D) * (radius + 0.35D);
        for (int y = -1; y <= 2; y++) {
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = center.offset(x, y, z);
                    if (Vec3.atCenterOf(pos).distanceToSqr(origin) > radiusSq) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (!canBreakAftermathBlock(level, pos, state)) {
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

    private static boolean canBreakAftermathBlock(ServerLevel level, BlockPos pos, BlockState state) {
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
        if (destroySpeed < 0.0F || destroySpeed > 2.5F) {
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

    private static SampleProfile getProfile(IMobPlayerData data, boolean autonomous) {
        var quality = data.getQualityPreset().profile();
        double scale = MobAbilityRouter.getPowerScale(data);
        double nonlinear = Math.pow(scale, 1.85D);
        int halfHorizontal = 1 + Mth.floor((float) (1.0D + (nonlinear * 5.5D) + (Math.pow(scale, 3.0D) * 3.5D)));
        int halfHeight = 1 + Mth.floor((float) (1.0D + (Math.pow(scale, 1.55D) * 3.0D) + (Math.pow(scale, 2.5D) * 2.5D)));
        double massScale = Math.max(0.60D, quality.macroMassScale());
        halfHorizontal = Math.max(1, (int) Math.round(halfHorizontal * Math.sqrt(massScale)));
        halfHeight = Math.max(1, (int) Math.round(halfHeight * Math.sqrt(massScale)));
        if (autonomous) {
            halfHorizontal += 2;
            halfHeight += 1;
        }

        int baseMaxBlocks = Math.min(MAX_CANDIDATE_BLOCKS,
                (2 * halfHorizontal + 1) * (2 * halfHorizontal + 1) * (2 * halfHeight + 1));
        int maxBlocks = quality.scaleMacroMass(baseMaxBlocks, 16, MAX_CANDIDATE_BLOCKS);
        int minBlocks = Math.max(4, Math.min(maxBlocks, Mth.floor(maxBlocks * (autonomous ? 0.12F : 0.16F))));
        double range = 5.5D + (Math.pow(scale, 0.80D) * 18.0D) + (autonomous ? 6.0D : 0.0D);
        double holdDistance = 3.4D + (Math.pow(scale, 0.75D) * 4.0D);
        double holdVerticalOffset = 0.8D + (Math.pow(scale, 0.65D) * 1.8D) + (autonomous ? 0.6D : 0.0D);
        float impactStrength = (float) (0.9D + (scale * 1.6D) + (autonomous ? 0.35D : 0.0D));
        double launchSpeed = 0.70D + (scale * 1.35D) + (autonomous ? 0.20D : 0.0D);
        int timeoutTicks = autonomous ? 20 * 22 : 20 * 18;
        return new SampleProfile(range, halfHorizontal, halfHeight, maxBlocks, minBlocks,
                holdDistance, holdVerticalOffset, impactStrength, launchSpeed, timeoutTicks);
    }

    private record SampleProfile(double range,
                                 int halfHorizontal,
                                 int halfHeight,
                                 int maxBlocks,
                                 int minBlocks,
                                 double holdDistance,
                                 double holdVerticalOffset,
                                 float impactStrength,
                                 double launchSpeed,
                                 int timeoutTicks) {}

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

    private static final class OwnerState {
        private final Set<MobMacroChunkEntity> chunks = new LinkedHashSet<>();
        private long nextQuestionSpawnGameTime;
        private long nextQuestionLaunchGameTime;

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

