package com.example.examplemod.events;

import com.example.examplemod.Determinant;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ThrownMobTrailTicker {

    private static final String TAG_THROW_TRAIL = "det_throw_trail";

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.level instanceof ServerLevel level)) return;

        // Explicit AABB required. Whole world is too big, so use loaded chunks area-ish:
        // Here we just use a huge box around the world origin? Nope.
        // Better: iterate all players and do local AABBs around them.
        for (var player : level.players()) {
            AABB area = player.getBoundingBox().inflate(128.0); // trail only matters near players

            List<LivingEntity> list = level.getEntitiesOfClass(LivingEntity.class, area,
                    e -> e.isAlive() && e.getPersistentData().getInt(TAG_THROW_TRAIL) > 0);

            for (LivingEntity entity : list) {
                CompoundTag nbt = entity.getPersistentData();
                int ticks = nbt.getInt(TAG_THROW_TRAIL);
                if (ticks <= 0) continue;

                nbt.putInt(TAG_THROW_TRAIL, ticks - 1);

                Vec3 p = entity.position().add(0, entity.getBbHeight() * 0.6, 0);

                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        p.x, p.y, p.z,
                        3, 0.12, 0.12, 0.12, 0.01);

                level.sendParticles(ParticleTypes.CRIT,
                        p.x, p.y, p.z,
                        2, 0.08, 0.08, 0.08, 0.25);

                level.sendParticles(ParticleTypes.POOF,
                        p.x, p.y, p.z,
                        1, 0.10, 0.10, 0.10, 0.01);
            }
        }
    }
}
