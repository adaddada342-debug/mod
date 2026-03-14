package com.example.examplemod.mob.server;

import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobPowerMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class MobPresenceService {

    private static final int MAX_GROUND_SAMPLES = 4;

    private MobPresenceService() {}

    public static void tick(ServerPlayer player, IMobPlayerData data) {
        if (!shouldRunThisTick(player, data)) {
            return;
        }

        double strength = getPresenceStrength(data);
        if (strength <= 0.01D) {
            return;
        }

        emitGroundDisturbance(player, data, strength);
        emitAmbientStrain(player, data, strength);
    }

    private static void emitGroundDisturbance(ServerPlayer player, IMobPlayerData data, double strength) {
        ServerLevel level = player.serverLevel();
        int samples = getGroundSampleCount(data, strength);
        double radius = 1.4D + (strength * 4.8D) + (data.getMode() == MobPowerMode.QUESTION ? 1.2D : 0.0D);

        for (int i = 0; i < samples; i++) {
            BlockPos disturbed = findDisturbedSurface(player, radius);
            if (disturbed == null) {
                continue;
            }

            BlockState state = level.getBlockState(disturbed);
            if (!canDisturbState(level, disturbed, state)) {
                continue;
            }

            Vec3 center = Vec3.atCenterOf(disturbed).add(0.0D, 0.55D, 0.0D);
            int particleCount = data.getMode() == MobPowerMode.QUESTION ? 1 : 1 + Mth.floor((float) (strength * 2.0D));
            level.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, state),
                    center.x,
                    center.y,
                    center.z,
                    particleCount,
                    0.18D,
                    0.05D,
                    0.18D,
                    data.getMode() == MobPowerMode.QUESTION ? 0.010D : 0.025D
            );

            if (state.is(BlockTags.LEAVES) || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS)
                    || state.getDestroySpeed(level, disturbed) <= 0.8F) {
                level.sendParticles(ParticleTypes.CLOUD, center.x, center.y, center.z, 1, 0.08D, 0.04D, 0.08D, 0.0D);
            }
        }
    }

    private static void emitAmbientStrain(ServerPlayer player, IMobPlayerData data, double strength) {
        ServerLevel level = player.serverLevel();
        Vec3 center = player.position().add(0.0D, player.getBbHeight() * 0.55D, 0.0D);

        if (data.getMode() == MobPowerMode.QUESTION) {
            int count = 2 + Mth.floor((float) (strength * 2.0D));
            level.sendParticles(ParticleTypes.ASH, center.x, center.y, center.z, count, 0.65D, 0.35D, 0.65D, 0.0D);
            return;
        }

        if (data.getMode() == MobPowerMode.HUNDRED || data.getPercent() >= 80) {
            level.sendParticles(ParticleTypes.CLOUD, center.x, center.y, center.z, 2, 0.32D, 0.18D, 0.32D, 0.0D);
            level.sendParticles(ParticleTypes.ASH, center.x, center.y, center.z, 1, 0.45D, 0.22D, 0.45D, 0.0D);
            return;
        }

        if (data.getPercent() >= 40) {
            level.sendParticles(ParticleTypes.CLOUD, center.x, center.y, center.z, 1, 0.20D, 0.12D, 0.20D, 0.0D);
        }
    }

    private static BlockPos findDisturbedSurface(ServerPlayer player, double radius) {
        ServerLevel level = player.serverLevel();
        int offsetX = Mth.floor((player.getRandom().nextDouble() - 0.5D) * radius * 2.0D);
        int offsetZ = Mth.floor((player.getRandom().nextDouble() - 0.5D) * radius * 2.0D);
        BlockPos base = player.blockPosition().offset(offsetX, 1, offsetZ);

        for (int dy = 2; dy >= -4; dy--) {
            BlockPos pos = base.offset(0, dy, 0);
            BlockState state = level.getBlockState(pos);
            if (!canDisturbState(level, pos, state)) {
                continue;
            }
            if (!level.getBlockState(pos.above()).isAir() || !level.getFluidState(pos.above()).isEmpty()) {
                continue;
            }
            return pos.immutable();
        }
        return null;
    }

    private static boolean canDisturbState(ServerLevel level, BlockPos pos, BlockState state) {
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
        return !state.getCollisionShape(level, pos).isEmpty() || state.is(BlockTags.LEAVES) || state.is(BlockTags.FLOWERS);
    }

    private static boolean shouldRunThisTick(ServerPlayer player, IMobPlayerData data) {
        int cadence = getCadence(data);
        return Math.floorMod(player.tickCount + player.getId(), cadence) == 0;
    }

    private static int getCadence(IMobPlayerData data) {
        if (data.getMode() == MobPowerMode.QUESTION) {
            return 6;
        }

        int percent = data.getPercent();
        if (percent >= 100) {
            return 7;
        }
        if (percent >= 80) {
            return 8;
        }
        if (percent >= 60) {
            return 10;
        }
        if (percent >= 40) {
            return 12;
        }
        if (percent >= 20) {
            return 15;
        }
        return 20;
    }

    private static int getGroundSampleCount(IMobPlayerData data, double strength) {
        int samples = 1 + Mth.floor((float) (strength * 2.5D));
        if (data.getMode() == MobPowerMode.QUESTION) {
            samples = 2 + Mth.floor((float) strength);
        }
        return Mth.clamp(samples, 1, MAX_GROUND_SAMPLES);
    }

    private static double getPresenceStrength(IMobPlayerData data) {
        if (data.getMode() == MobPowerMode.QUESTION) {
            return 1.0D;
        }
        if (data.getMode() == MobPowerMode.HUNDRED) {
            return 0.92D;
        }
        return Mth.clamp(data.getPercent() / 100.0D, 0.0D, 1.0D);
    }
}
