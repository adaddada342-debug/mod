package com.example.examplemod.client.cutscene;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.example.examplemod.Determinant;


@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CinematicManager {

    private static boolean active = false;
    private static int tick = 0;

    private static CameraType originalCameraType;

    public static void startRefusalCinematic() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) return;

        if (active) return; // already running

        active = true;
        tick = 0;

        originalCameraType = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);

        // lightning / shock sound
        mc.level.playLocalSound(
                player.getX(),
                player.getY(),
                player.getZ(),
                SoundEvents.LIGHTNING_BOLT_THUNDER,
                SoundSource.PLAYERS,
                1.0f,
                1.5f,
                false
        );
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!active) return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null) {
            stop();
            return;
        }

        tick++;

        // PHASE 1 – orbit & soul flames (0–110)
        if (tick < 110) {
            double t = Math.max(0, (tick - 10) / 100.0);
            double angle = Math.toRadians(360 * t * 1.3);

            float yaw = (float) Math.toDegrees(angle) + 180f;
            player.setYRot(yaw);
            player.setYHeadRot(yaw);

            if (tick % 2 == 0) {
                mc.level.addParticle(
                        ParticleTypes.SOUL_FIRE_FLAME,
                        player.getX() + (mc.level.random.nextDouble() - 0.5) * 0.3,
                        player.getY() + 1.1,
                        player.getZ() + (mc.level.random.nextDouble() - 0.5) * 0.3,
                        0, 0.02, 0
                );
            }
        }

        // PHASE 2 – soul shards inwards (110–140)
        if (tick >= 110 && tick < 140) {
            double t = (tick - 110) / 30.0;

            double bx = player.getX();
            double by = player.getY() + 1.0;
            double bz = player.getZ();
            double spread = 0.7 * (1 - t);

            spawnShard(player, bx - spread, by, bz, 0.04, 0.03, 0);
            spawnShard(player, bx + spread, by, bz, -0.04, 0.03, 0);
            spawnShard(player, bx, by + spread * 0.5, bz, 0, 0.04, 0);
        }

        // PHASE 3 – explosion & text (tick 140)
        if (tick == 140) {
            mc.level.playLocalSound(
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    SoundEvents.DRAGON_FIREBALL_EXPLODE,
                    SoundSource.PLAYERS,
                    1.3f,
                    1.0f,
                    false
            );

            for (int i = 0; i < 80; i++) {
                double angle = Math.PI * 2 * i / 80.0;
                double vx = Math.cos(angle) * 0.3;
                double vz = Math.sin(angle) * 0.3;

                mc.level.addParticle(
                        ParticleTypes.END_ROD,
                        player.getX(),
                        player.getY() + 1.2,
                        player.getZ(),
                        vx, 0.1, vz
                );
            }

            player.displayClientMessage(
                    Component.literal("§l§fBUT §cIT §5REFUSED."),
                    false
            );
        }

        // PHASE 4 – camera shake (140–170)
        if (tick >= 140 && tick < 170) {
            float shake = 3.0f;
            float jitter = (mc.level.random.nextFloat() - 0.5f) * shake;
            player.setYRot(player.getYRot() + jitter);
            player.setYHeadRot(player.getYRot());
        }

        // end
        if (tick > 170) {
            stop();
        }
    }

    private static void stop() {
        if (!active) return;
        active = false;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.options.setCameraType(originalCameraType);
        }
    }

    private static void spawnShard(LocalPlayer player, double x, double y, double z, double vx, double vy, double vz) {
        player.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, vx, vy, vz);
    }
}
