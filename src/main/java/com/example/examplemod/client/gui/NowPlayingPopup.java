package com.example.examplemod.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class NowPlayingPopup {

    private static String title;
    private static String artist;

    private static long startMs;
    private static long durationMs = 4500L; // total time visible (ms)
    private static boolean active = false;

    private NowPlayingPopup() {}

    /** Show the popup once. Call this exactly when the song starts. */
    public static void show(String trackTitle, String trackArtist) {
        title = trackTitle;
        artist = trackArtist;
        startMs = System.currentTimeMillis();
        active = true;
    }

    /** Optional: change how long it stays visible. */
    public static void setDurationMs(long ms) {
        durationMs = Math.max(1000L, ms);
    }

    private static boolean isActive() {
        if (!active) return false;

        long age = System.currentTimeMillis() - startMs;
        if (age > durationMs) {
            active = false;
            return false;
        }
        return true;
    }

    /** Called from the GUI overlay render event. */
    public static void render(GuiGraphics gg) {
        if (!isActive()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        long age = System.currentTimeMillis() - startMs;

        // Fade config
        long fadeIn = 250L;
        long fadeOut = 400L;
        long hold = Math.max(0L, durationMs - fadeIn - fadeOut);

        float alpha;
        if (age < fadeIn) {
            alpha = age / (float) fadeIn;
        } else if (age < fadeIn + hold) {
            alpha = 1f;
        } else {
            long outAge = age - (fadeIn + hold);
            alpha = 1f - (outAge / (float) fadeOut);
        }
        alpha = clamp01(alpha);

        // Slide-in from left
        float slideT = (age < fadeIn) ? (age / (float) fadeIn) : 1f;
        slideT = easeOutCubic(clamp01(slideT));

        var font = mc.font;
        Component line1 = Component.literal(title == null ? "" : title);
        Component line2 = Component.literal(artist == null ? "" : ("by " + artist));

        int pad = 8;
        int w1 = font.width(line1);
        int w2 = font.width(line2);
        int width = Math.max(w1, w2) + pad * 2;
        int height = (font.lineHeight * 2) + pad * 2;

        // Top-left placement
        int targetX = 10;
        int y = 10;

        // slide from off-screen
        int x = (int) lerp(-width - 10, targetX, slideT);

        // Colors with alpha
        int bg = withAlpha(0xFF000000, (int) (alpha * 170));      // background
        int border = withAlpha(0xFFFFFFFF, (int) (alpha * 80));   // border
        int text1 = withAlpha(0xFFFFFFFF, (int) (alpha * 255));   // title
        int text2 = withAlpha(0xFFE0E0E0, (int) (alpha * 240));   // artist

        // Box
        gg.fill(x, y, x + width, y + height, bg);

        // Border
        gg.fill(x, y, x + width, y + 1, border);
        gg.fill(x, y + height - 1, x + width, y + height, border);
        gg.fill(x, y, x + 1, y + height, border);
        gg.fill(x + width - 1, y, x + width, y + height, border);

        // Text
        gg.drawString(font, line1, x + pad, y + pad, text1, false);
        gg.drawString(font, line2, x + pad, y + pad + font.lineHeight, text2, false);

        // Progress bar (tiny)
        float prog = clamp01(age / (float) durationMs);
        int barH = 2;
        int barW = (int) (width * prog);
        int barColor = withAlpha(0xFFFFFFFF, (int) (alpha * 140));
        gg.fill(x, y + height - barH, x + barW, y + height, barColor);
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float easeOutCubic(float t) {
        return 1f - (float) Math.pow(1f - t, 3);
    }

    private static int withAlpha(int argb, int a) {
        a = Math.max(0, Math.min(255, a));
        return (a << 24) | (argb & 0x00FFFFFF);
    }
}
