package com.example.examplemod.client.hud;

public final class ImpactFlashController {
    // Tunables
    private static final long WINDOW_MS = 250;      // how fast before scaling kicks in (200–350 feels good)
    private static final float MIN_STRENGTH = 0.20f; // minimum flash intensity for rapid hits
    private static final float MAX_ALPHA = 0.45f;    // hard cap so you never get flashbanged
    private static final int FLASH_TICKS = 1;        // duration in ticks (1–2 recommended)

    private static long lastFlashMs = 0L;
    private static float strength = 0f;
    private static int ticksLeft = 0;

    private ImpactFlashController() {}

    public static void trigger(boolean kill, boolean big, boolean milestone) {
        if (!(kill || big || milestone)) return;

        long now = System.currentTimeMillis();
        long dt = now - lastFlashMs;

        float t = clamp(dt / (float) WINDOW_MS, 0f, 1f);
        // quadratic curve: fast repeats -> near MIN_STRENGTH, spaced hits -> near 1
        float scaled = MIN_STRENGTH + (1f - MIN_STRENGTH) * (t * t);

        // Killing blows deserve a bit more juice, but still capped by render alpha
        if (kill) scaled = clamp(scaled + 0.25f, 0f, 1f);

        // If already flashing, keep the stronger one
        strength = Math.max(strength, scaled);
        ticksLeft = FLASH_TICKS;
        lastFlashMs = now;
    }

    public static void clientTick() {
        if (ticksLeft > 0) ticksLeft--;
        else strength = 0f;
    }

    public static float getAlpha() {
        if (ticksLeft <= 0) return 0f;
        float fade = ticksLeft / (float) FLASH_TICKS; // 1 -> 0
        return Math.min(MAX_ALPHA, strength * fade);
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
