package com.example.examplemod.client.gui;

import com.example.examplemod.Determinant;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import static net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CinematicCutdownOverlay {

    private CinematicCutdownOverlay() {}

    // ---------------- Bars state ----------------
    private static boolean barsActive = false;
    private static int barsTicksLeft = 0;
    private static int barsTotalTicks = 0;

    // ---------------- Subtitle state ----------------
    private static boolean subActive = false;
    private static String subText = "";
    private static int subTicksPerChar = 1;
    private static int subTicksLeft = 0;
    private static int subTotalTicks = 0;
    private static int subTickCounter = 0;
    private static int lastCharCount = 0;
    private static final RandomSource RNG = RandomSource.create();


    // Tweakables
    private static final int BAR_PIXELS_AT_1080P = 120;
    private static final int EASE_TICKS = 8;

    // Subtitle styling
    private static final int SUB_COLOR = 0xE0FF2A2A;   // ARGB red
    private static final int PLATE_COLOR = 0x3C000000; // ARGB dark

    // ---------------- Public API (called by packets) ----------------
    public static void startBars(int durationTicks) {
        barsActive = true;
        barsTotalTicks = Math.max(1, durationTicks);
        barsTicksLeft = barsTotalTicks;
    }

    public static void stopBars() {
        barsActive = false;
        barsTicksLeft = 0;
        barsTotalTicks = 0;
    }

    private static void playBeepForNewChars(Minecraft mc, String shown) {
        int now = shown.length();
        if (now <= lastCharCount) return;

        // If multiple chars appeared in one frame, beep once for the newest
        char c = shown.charAt(now - 1);

        // silent characters
        if (c == ' ' || c == '.' || c == ',' || c == '!' || c == '?' || c == '"' || c == '\'') {
            lastCharCount = now;
            return;
        }

        float pitch = 0.85f + RNG.nextFloat() * 0.10f; // lower tone for Chara
        float volume = 0.55f;

        // ✅ Does not require mc.player; always plays for the local client
        mc.getSoundManager().play(SimpleSoundInstance.forUI(
                com.example.examplemod.registry.ModSounds.TALK_BEEP.get(),
                pitch,
                volume
        ));

        lastCharCount = now;
    }


    public static void startSubtitle(String text, int ticksPerChar, int durationTicks) {
        subActive = true;
        subText = (text == null) ? "" : text;
        subTicksPerChar = Math.max(1, ticksPerChar);
        subTotalTicks = Math.max(1, durationTicks);
        subTicksLeft = subTotalTicks;
        subTickCounter = 0;
        lastCharCount = 0;

    }

    public static void stopSubtitle() {
        subActive = false;
        subText = "";
        subTicksPerChar = 1;
        subTicksLeft = 0;
        subTotalTicks = 0;
        subTickCounter = 0;
        lastCharCount = 0;

    }

    // ---------------- Tick down durations reliably ----------------
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            stopBars();
            stopSubtitle();
            return;
        }

        if (barsActive) {
            if (barsTicksLeft > 0) barsTicksLeft--;
            if (barsTicksLeft <= 0) stopBars();
        }

        if (subActive) {
            if (subTicksLeft > 0) {
                subTicksLeft--;
                subTickCounter++;
            }
            if (subTicksLeft <= 0) stopSubtitle();
        }
    }

    // ---------------- Render in world pipeline (works even when HUD is hidden) ----------------
    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent e) {
        if (e.getStage() != AFTER_LEVEL) return;
        if (!barsActive && !subActive) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        int barH = getBarHeight(h);

        boolean suppressScreenOverlays = ClientScreenOverlayGuard.suppressScreenOverlays();
        float barAlpha = barsActive && !suppressScreenOverlays ? computeAlpha(barsTotalTicks, barsTicksLeft) : 0.0f;
        int a = ClientScreenOverlayGuard.capAlpha((int) (barAlpha * 255.0f));
        int barColor = (a << 24); // black w/ alpha

        // Save current projection and switch to 2D screen projection
        Matrix4f oldProj = RenderSystem.getProjectionMatrix();
        Matrix4f ortho = new Matrix4f().setOrtho2D(0.0f, (float) w, (float) h, 0.0f);
        RenderSystem.setProjectionMatrix(ortho, VertexSorting.ORTHOGRAPHIC_Z);

        PoseStack pose = new PoseStack();
        Matrix4f mat = pose.last().pose();

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        // Bars
        if (barsActive && a > 0) {
            drawQuad(mat, 0, 0, w, barH, barColor);
            drawQuad(mat, 0, h - barH, w, h, barColor);
        }

        // Subtitle centered inside bottom bar
        if (subActive && !subText.isEmpty()) {
            String shown = typed(subText, subTickCounter, subTicksPerChar);
            playBeepForNewChars(mc, shown);


            Font font = mc.font;

            int barTop = h - barH;
            int centerY = barTop + (barH / 2);
            int y = centerY - (font.lineHeight / 2);

            int textW = font.width(shown);
            int padX = 10;
            int padY = 4;

            int x1 = (w / 2) - (textW / 2) - padX;
            int x2 = (w / 2) + (textW / 2) + padX;
            int y1 = y - padY;
            int y2 = y + font.lineHeight + padY;

            if (x1 < 8) x1 = 8;
            if (x2 > w - 8) x2 = w - 8;

            // plate behind text
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            drawQuad(mat, x1, y1, x2, y2, PLATE_COLOR);

            // text
            MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
            font.drawInBatch(
                    shown,
                    (float) ((w / 2) - (textW / 2)),
                    (float) y,
                    SUB_COLOR,
                    false,
                    mat,
                    buffers,
                    Font.DisplayMode.NORMAL,
                    0,
                    0x00F000F0
            );
            buffers.endBatch();
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();

        // Restore original projection
        RenderSystem.setProjectionMatrix(oldProj, VertexSorting.ORTHOGRAPHIC_Z);
    }

    // ---------------- Helpers ----------------

    private static int getBarHeight(int guiScaledHeight) {
        return Math.max(40, (int) (guiScaledHeight * (BAR_PIXELS_AT_1080P / 1080.0)));
    }

    private static float computeAlpha(int total, int left) {
        if (total <= 0) return 0f;
        int elapsed = total - left;
        float in = clamp01(elapsed / (float) EASE_TICKS);
        float out = clamp01(left / (float) EASE_TICKS);
        return Math.min(in, out);
    }

    private static float clamp01(float v) {
        if (v < 0f) return 0f;
        if (v > 1f) return 1f;
        return v;
    }

    private static String typed(String full, int tickCounter, int ticksPerChar) {
        int chars = Math.min(full.length(), tickCounter / Math.max(1, ticksPerChar));
        return full.substring(0, chars);
    }

    private static void drawQuad(Matrix4f mat, int x1, int y1, int x2, int y2, int argb) {
        float a = ((argb >> 24) & 255) / 255.0f;
        float r = ((argb >> 16) & 255) / 255.0f;
        float g = ((argb >> 8) & 255) / 255.0f;
        float b = (argb & 255) / 255.0f;

        Tesselator t = Tesselator.getInstance();
        BufferBuilder bb = t.getBuilder();

        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        bb.vertex(mat, (float) x1, (float) y2, 0.0f).color(r, g, b, a).endVertex();
        bb.vertex(mat, (float) x2, (float) y2, 0.0f).color(r, g, b, a).endVertex();
        bb.vertex(mat, (float) x2, (float) y1, 0.0f).color(r, g, b, a).endVertex();
        bb.vertex(mat, (float) x1, (float) y1, 0.0f).color(r, g, b, a).endVertex();
        t.end();
    }
}
