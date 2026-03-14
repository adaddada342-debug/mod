package com.example.examplemod.abilities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

public final class AbilityUtil {
    private AbilityUtil() {}

    /**
     * Hard teleport (server-authoritative) + client sync.
     */
    public static void forceTeleport(ServerLevel level, ServerPlayer player, double x, double y, double z) {
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0.0F;

        player.teleportTo(level, x, y, z, player.getYRot(), player.getXRot());
        if (player.connection != null) {
            player.connection.teleport(x, y, z, player.getYRot(), player.getXRot());
        }
    }

    /**
     * Teleport to X/Z safely:
     * - finds a 2-block-tall air space near the top surface
     * - if none exists nearby, breaks 2 blocks (feet + head) to create space
     */
    public static void safeTeleportOrDig(ServerLevel level, ServerPlayer player, double x, double z) {
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);

        // Surface Y at that column
        int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);

        // Candidate feet position (clamped)
        int startY = clamp(surfaceY + 1, level.getMinBuildHeight() + 2, level.getMaxBuildHeight() - 3);
        BlockPos baseFeet = new BlockPos(bx, startY, bz);

        // Try to find a nearby safe 2-high spot first (no grief)
        BlockPos safe = findSafeTwoHighSpot(level, baseFeet, 6);
        if (safe != null) {
            forceTeleport(level, player, safe.getX() + 0.5, safe.getY(), safe.getZ() + 0.5);
            return;
        }

        // No safe space found -> dig 2 blocks at baseFeet
        BlockPos feet = baseFeet;
        BlockPos head = feet.above();

        breakIfPossible(level, head);
        breakIfPossible(level, feet);

        forceTeleport(level, player, feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
    }


// ...

    public static void spawnDeadCalmHintParticles(ServerLevel level, ServerPlayer player) {
        level.sendParticles(
                ParticleTypes.ASH,
                player.getX(), player.getY() + 1.0, player.getZ(),
                2,            // count
                0.2, 0.3, 0.2,// spread
                0.01          // speed
        );
    }


    private static BlockPos findSafeTwoHighSpot(ServerLevel level, BlockPos baseFeet, int radius) {
        int baseX = baseFeet.getX();
        int baseZ = baseFeet.getZ();

        for (int r = 0; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    // ring only (faster)
                    if (Math.abs(dx) != r && Math.abs(dz) != r) continue;

                    int x = baseX + dx;
                    int z = baseZ + dz;

                    int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    int y = clamp(surfaceY + 1, level.getMinBuildHeight() + 2, level.getMaxBuildHeight() - 3);

                    BlockPos feet = new BlockPos(x, y, z);
                    if (isSafeTwoHigh(level, feet)) return feet;

                    // also try a few blocks above/below in uneven terrain
                    for (int dy = 1; dy <= 4; dy++) {
                        BlockPos up = feet.above(dy);
                        if (isSafeTwoHigh(level, up)) return up;

                        BlockPos down = feet.below(dy);
                        if (isSafeTwoHigh(level, down)) return down;
                    }
                }
            }
        }
        return null;
    }

    private static boolean isSafeTwoHigh(ServerLevel level, BlockPos feet) {
        int y = feet.getY();
        if (y <= level.getMinBuildHeight() + 1) return false;
        if (y >= level.getMaxBuildHeight() - 2) return false;

        BlockPos head = feet.above();
        BlockPos floor = feet.below();

        // Need solid ground
        if (level.getBlockState(floor).isAir()) return false;

        // Need 2 blocks of air space
        return level.getBlockState(feet).isAir() && level.getBlockState(head).isAir();
    }

    private static void breakIfPossible(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return;

        // Don't break unbreakable blocks
        if (state.getDestroySpeed(level, pos) < 0) return;

        // Break without drops
        level.destroyBlock(pos, false);
    }

    private static int clamp(int v, int min, int max) {
        if (v < min) return min;
        if (v > max) return max;
        return v;
    }
}
