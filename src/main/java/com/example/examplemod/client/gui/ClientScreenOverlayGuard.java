package com.example.examplemod.client.gui;

import com.example.examplemod.client.fx.ClientCharaExplosionVfx;
import net.minecraft.client.Minecraft;

public final class ClientScreenOverlayGuard {

    public static boolean disableAllScreenOverlays = true;
    public static final int MAX_SCREEN_ALPHA = 60;

    private ClientScreenOverlayGuard() {}

    public static boolean charaCinematicActive() {
        Minecraft mc = Minecraft.getInstance();
        return ClientCharaExplosionVfx.isCinematicActive() || mc.screen instanceof FakeDeathRefusalScreen;
    }

    public static boolean suppressScreenOverlays() {
        return disableAllScreenOverlays || charaCinematicActive();
    }

    public static boolean suppressLongScreenOverlays() {
        return disableAllScreenOverlays || charaCinematicActive();
    }

    public static boolean allowImpactFrameOverlay() {
        return true;
    }

    public static int capAlpha(int alpha) {
        return Math.max(0, Math.min(MAX_SCREEN_ALPHA, alpha));
    }

    public static int cappedArgb(int alpha, int rgb) {
        return (capAlpha(alpha) << 24) | (rgb & 0x00FFFFFF);
    }
}
