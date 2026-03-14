package com.example.examplemod.abilities;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

import java.util.List;

public class AftermathEffects {
    public static void tickHellAftermath(ServerLevel level, ServerPlayer caster, double cx, double cy, double cz) {
        double radius = 18.0; // tune (this is the “zone of damage” area)
        double y0 = cy + 0.05;

        // Particles (lightweight)
        if (level.getGameTime() % 2 == 0) {
            level.sendParticles(ParticleTypes.SMOKE, cx, y0, cz, 8, radius * 0.25, 0.10, radius * 0.25, 0.01);
            level.sendParticles(ParticleTypes.ASH,   cx, y0, cz, 10, radius * 0.35, 0.15, radius * 0.35, 0.01);
        }
        if (level.getGameTime() % 5 == 0) {
            level.sendParticles(ParticleTypes.FLAME, cx, y0 + 0.2, cz, 5, radius * 0.18, 0.05, radius * 0.18, 0.01);
        }

        // Debuff any mobs inside
        AABB box = new AABB(cx - radius, cy - 2, cz - radius, cx + radius, cy + 4, cz + radius);
        List<LivingEntity> mobs = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && e != caster);

        for (LivingEntity e : mobs) {
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0, false, true));
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, false, true));
        }
    }
}
