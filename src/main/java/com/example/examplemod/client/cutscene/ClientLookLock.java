package com.example.examplemod.client.cutscene;

import com.example.examplemod.Determinant;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;


@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientLookLock {

    private static boolean enabled = false;
    private static float lockYaw = 0.0f;
    private static float lockPitch = 0.0f;

    private static float smoothYaw = 0.0f;
    private static float smoothPitch = 0.0f;

    private ClientLookLock() {}

    public static void set(boolean on, float yaw, float pitch) {
        enabled = on;
        lockYaw = yaw;
        lockPitch = Mth.clamp(pitch, -80.0f, 80.0f);

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            smoothYaw = mc.player.getYRot();
            smoothPitch = mc.player.getXRot();
        }
    }

    public static boolean isEnabled() {
        return enabled;
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles e) {
        if (!enabled) return;

        if (CutsceneManager.isActive()) return;

        // smooth so it doesn't jitter / snap
        smoothYaw = rotLerp(smoothYaw, lockYaw, 0.35f);
        smoothPitch = Mth.lerp(0.35f, smoothPitch, lockPitch);

        e.setYaw(smoothYaw);
        e.setPitch(smoothPitch);
        e.setRoll(0.0f);

        // keep third-person model consistent (optional but recommended)
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.setYRot(smoothYaw);
            mc.player.setXRot(smoothPitch);
            mc.player.setYHeadRot(smoothYaw);
            mc.player.setYBodyRot(smoothYaw);
        }
    }

    private static float rotLerp(float current, float target, float factor) {
        float delta = Mth.wrapDegrees(target - current);
        return current + delta * factor;
    }
}
