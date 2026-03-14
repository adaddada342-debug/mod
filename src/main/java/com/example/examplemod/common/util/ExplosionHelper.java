package com.example.examplemod.common.util;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public class ExplosionHelper {

    public static void triggerExplosion(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        float power = 8.0F;

        level.explode(
                player,
                player.getX(),
                player.getY(),
                player.getZ(),
                power,
                ServerLevel.ExplosionInteraction.TNT
        );

        // Particle splash
        level.sendParticles(
                net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER,
                player.getX(), player.getY() + 1, player.getZ(),
                1, 0,0,0,0
        );

        // Extra safety
        player.fallDistance = 0;
    }
}
