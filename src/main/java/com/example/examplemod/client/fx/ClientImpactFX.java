package com.example.examplemod.client.fx;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.gui.ClientScreenOverlayGuard;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;

@Mod.EventBusSubscriber(
        modid = Determinant.MODID,
        bus = Mod.EventBusSubscriber.Bus.FORGE,
        value = Dist.CLIENT
)
public class ClientImpactFX {

    // Camera shake
    private static int shakeTicks = 0;
    private static float shakeStrength = 0.0f;

    // Impact frame
    private static int impactTicks = 0;

    // Strength used by the impact frame (0..1)
    private static float flashStrength = 0f;

    // Spam scaling (for triggerFlash path)
    private static long lastFlashMs = 0L;

    // Tunables
    private static final long SCALE_WINDOW_MS = 250;   // faster than this -> reduced strength
    private static final float MIN_STRENGTH = 0.20f;   // floor when spammed
    private static final int MAX_ALPHA = 110;          // 80–130 range, lower = less blinding
    private static final boolean WHITE_FRAME = true;

    private static final Random RNG = new Random();

    private ClientImpactFX() {}

    /**
     * Entry point used by ImpactFXS2CPacket.
     * Old behavior: shake + optional flash.
     *
     * IMPORTANT:
     * - Flash ONLY happens if impact > 0
     * - Flash is forced to 1 tick max (blink fast)
     */
    public static void trigger(float strength, int shake, int impact) {
        shakeStrength = Math.max(shakeStrength, strength);
        shakeTicks = Math.max(shakeTicks, shake);

        // ✅ Only flash if packet requested it
        if (impact > 0) {
            impactTicks = 1; // ✅ really quick, always 1 tick
            flashStrength = Math.max(flashStrength, 1.0f); // old frame is a full-strength blink
        }
    }

    /**
     * Optional attacker-only flash entry point (if you keep it).
     * This one scales down when spammed.
     */
    public static void triggerFlash(float baseStrength, int flashTicks) {
        long now = System.currentTimeMillis();
        long dt = now - lastFlashMs;

        float t = clamp(dt / (float) SCALE_WINDOW_MS, 0f, 1f);
        float scaled = MIN_STRENGTH + (1f - MIN_STRENGTH) * (t * t);

        float combined = clamp(baseStrength * scaled, 0f, 1f);

        flashStrength = Math.max(flashStrength, combined);
        impactTicks = Math.max(impactTicks, Math.min(flashTicks, 1)); // ✅ still 1 tick max
        lastFlashMs = now;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;

        if (shakeTicks > 0) shakeTicks--;

        if (impactTicks > 0) {
            impactTicks--;
        } else {
            flashStrength = 0f; // reset when flash is done
        }

        // decay shake strength smoothly
        shakeStrength *= 0.90f;
        if (shakeStrength < 0.01f) shakeStrength = 0f;
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles e) {
        if (shakeTicks <= 0 || shakeStrength <= 0.0f) return;

        float t = shakeTicks / 12.0f;
        float amp = shakeStrength * (0.4f + 0.6f * t);

        float yaw = ((RNG.nextFloat() - 0.5f) * 2f) * amp;
        float pitch = ((RNG.nextFloat() - 0.5f) * 2f) * amp;

        e.setYaw(e.getYaw() + yaw);
        e.setPitch(e.getPitch() + pitch);
    }

    // ============================
    // THE ACTUAL IMPACT FRAME (old style, amended)
    // ============================
    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Post e) {
        // ✅ Only require impactTicks (don’t require flashStrength to be > 0 from some other system)
        if (impactTicks <= 0) return;
        if (ClientScreenOverlayGuard.suppressScreenOverlays()) return;

        int w = e.getWindow().getGuiScaledWidth();
        int h = e.getWindow().getGuiScaledHeight();

        // 1-tick blink: no fancy fade needed, but keep strength + cap
        int alpha = (int) (MAX_ALPHA * clamp(flashStrength, 0f, 1f));
        alpha = ClientScreenOverlayGuard.capAlpha(alpha);

        int color = WHITE_FRAME
                ? ((alpha << 24) | 0xFFFFFF)
                : ((alpha << 24) | 0x000000);

        e.getGuiGraphics().fill(0, 0, w, h, color);
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
