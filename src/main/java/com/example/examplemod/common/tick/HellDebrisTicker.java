package com.example.examplemod.common.tick;

import com.example.examplemod.Determinant;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class HellDebrisTicker {

    private static final String DEBRIS_TAG = "determinant_hell_debris";
    private static final String DEBRIS_LIFE = "determinant_debris_life";
    private static final String DEBRIS_SINK = "determinant_debris_sink";

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.level instanceof ServerLevel level)) return;

        // iterate only displays (fast enough at these counts)
        for (var e : level.getEntities().getAll()) {
            if (!(e instanceof Display.BlockDisplay bd)) continue;
            if (!bd.getTags().contains(DEBRIS_TAG)) continue;

            int life = bd.getPersistentData().getInt(DEBRIS_LIFE);
            double sink = bd.getPersistentData().getDouble(DEBRIS_SINK);

            if (life <= 0) {
                bd.discard();
                continue;
            }

            bd.getPersistentData().putInt(DEBRIS_LIFE, life - 1);

            // slowly sink into ground
            bd.setPos(bd.getX(), bd.getY() - sink, bd.getZ());
        }
    }
}
