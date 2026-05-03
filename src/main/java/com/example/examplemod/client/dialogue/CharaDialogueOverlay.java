package com.example.examplemod.client.dialogue;

import com.example.examplemod.Determinant;
import com.example.examplemod.network.CharaDialogueS2CPacket;
import com.example.examplemod.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Single-line client overlay for Chara presence lines.
 *
 * Modes:
 *   - MODE_AMBIENT  (default): bottom-left, low alpha, no box, jittered fade.
 *   - MODE_VERDICT: bottom-left, full alpha, faint red tint, optional one-shot tick.
 *   - MODE_TITLE_CARD: legacy refusal cinematic (kept intact).
 *   - MODE_ACTIONBAR / MODE_SUBTITLE_BOX: legacy fallbacks (subtitle re-styled
 *     to ambient so existing forced/story callers do not look intrusive).
 *
 * Single-line rule: a new line replaces the current one only if the current
 * one has already started fading. Otherwise the new packet is dropped.
 */
@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CharaDialogueOverlay {

    private static String text = "";
    private static int ticksPerChar = 1;
    private static int durationTicks = 0;
    private static int age = 0;
    private static int mode = CharaDialogueS2CPacket.MODE_AMBIENT;
    private static int lastCharCount = 0;
    private static boolean verdictTickPlayed = false;

    private static int fadeInTicks = 4;
    private static int fadeOutTicks = 12;
    private static long lastVerdictTickNano = 0L;

    private static final RandomSource RNG = RandomSource.create();

    private CharaDialogueOverlay() {}

    public static void show(String incomingText, int incomingTicksPerChar, int incomingDurationTicks, int incomingMode) {
        boolean stillVisible = durationTicks > 0 && age < durationTicks - fadeOutTicks;
        if (stillVisible) {
            // Drop new line; preserves single-line / no-stacking rule.
            return;
        }

        text = incomingText == null ? "" : incomingText;
        ticksPerChar = Math.max(1, incomingTicksPerChar);
        durationTicks = Math.max(1, incomingDurationTicks);
        age = 0;
        mode = clampMode(incomingMode);
        lastCharCount = 0;
        verdictTickPlayed = false;
        // jitter fades ±10%
        fadeInTicks = 3 + RNG.nextInt(3);
        fadeOutTicks = 10 + RNG.nextInt(5);

        Minecraft mc = Minecraft.getInstance();
        if (mode == CharaDialogueS2CPacket.MODE_ACTIONBAR && mc.player != null) {
            mc.gui.setOverlayMessage(Component.literal(text), false);
        }
    }

    private static int clampMode(int incomingMode) {
        if (incomingMode < 0) return CharaDialogueS2CPacket.MODE_AMBIENT;
        if (incomingMode > CharaDialogueS2CPacket.MODE_VERDICT) return CharaDialogueS2CPacket.MODE_AMBIENT;
        return incomingMode;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (durationTicks <= 0) return;
        age++;
        if (age >= durationTicks) {
            durationTicks = 0;
            text = "";
            lastCharCount = 0;
        }
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (durationTicks <= 0 || text.isEmpty()) return;
        if (mode == CharaDialogueS2CPacket.MODE_ACTIONBAR) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        int chars = Math.min(text.length(), age / ticksPerChar);
        if (chars <= 0) return;
        String shown = text.substring(0, chars);
        playBeepIfNeeded(mc, shown, chars);

        GuiGraphics gui = event.getGuiGraphics();
        int w = event.getWindow().getGuiScaledWidth();
        int h = event.getWindow().getGuiScaledHeight();

        if (mode == CharaDialogueS2CPacket.MODE_TITLE_CARD) {
            renderTitleCard(gui, mc, shown, w, h);
            return;
        }
        renderAmbient(gui, mc, shown, w, h);
    }

    private static void renderTitleCard(GuiGraphics gui, Minecraft mc, String shown, int w, int h) {
        int y = h / 2 + 34;
        int boxW = Math.min(w - 40, mc.font.width(shown) + 42);
        int x0 = (w - boxW) / 2;
        gui.fill(x0, y - 10, x0 + boxW, y + 18, 0x78000000);
        gui.fill(x0, y - 10, x0 + boxW, y - 8, 0xFFFF2020);
        gui.drawString(mc.font, Component.literal(shown), x0 + (boxW - mc.font.width(shown)) / 2, y, 0xFFFFFFFF, false);
    }

    private static void renderAmbient(GuiGraphics gui, Minecraft mc, String shown, int w, int h) {
        float alpha = computeAlpha();
        if (alpha <= 0.01f) return;

        boolean verdict = mode == CharaDialogueS2CPacket.MODE_VERDICT;
        int textColor;
        if (verdict) {
            playVerdictTickOnce(mc);
            int rgb = 0xFFD0D0;
            int a = Mth.clamp((int) (alpha * 255f), 0, 255);
            textColor = (a << 24) | rgb;
        } else {
            int a = Mth.clamp((int) (alpha * 178f), 0, 255); // ~70% peak
            textColor = (a << 24) | 0xE6E6E6;
        }

        int x = 12;
        int y = h - 36;
        // Soft shadow only; no box, no center.
        int shadowColor = (Mth.clamp((int) (alpha * 140f), 0, 255) << 24);
        gui.drawString(mc.font, Component.literal(shown), x + 1, y + 1, shadowColor, false);
        gui.drawString(mc.font, Component.literal(shown), x, y, textColor, false);

        if (verdict) {
            // Single tiny accent bar to the left, no animation.
            int barAlpha = Mth.clamp((int) (alpha * 220f), 0, 255);
            int barColor = (barAlpha << 24) | 0xFF2020;
            gui.fill(x - 5, y - 1, x - 3, y + mc.font.lineHeight, barColor);
        }
    }

    private static float computeAlpha() {
        if (age < fadeInTicks) return age / (float) fadeInTicks;
        int tail = durationTicks - age;
        if (tail < fadeOutTicks) return Math.max(0f, tail / (float) fadeOutTicks);
        return 1f;
    }

    private static void playBeepIfNeeded(Minecraft mc, String shown, int chars) {
        if (chars <= lastCharCount) return;
        // Ambient mode: silent. Verdict and legacy modes get the existing beep.
        if (mode == CharaDialogueS2CPacket.MODE_AMBIENT) {
            lastCharCount = chars;
            return;
        }
        char c = shown.charAt(chars - 1);
        if (!Character.isWhitespace(c) && c != '.' && c != ',' && c != '\'' && c != '"') {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(
                    ModSounds.TALK_BEEP.get(),
                    0.76f + RNG.nextFloat() * 0.12f,
                    0.42f
            ));
        }
        lastCharCount = chars;
    }

    private static void playVerdictTickOnce(Minecraft mc) {
        if (verdictTickPlayed) return;
        verdictTickPlayed = true;
        long now = System.nanoTime();
        // Cap one verdict tick per 60s per client.
        if (now - lastVerdictTickNano < 60_000_000_000L) return;
        lastVerdictTickNano = now;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(
                ModSounds.TALK_BEEP.get(),
                0.55f,
                0.20f
        ));
    }
}
