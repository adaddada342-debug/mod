package com.example.examplemod.client.cutscene;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class RefusalScreen extends Screen {

    private int ticks;
    private boolean playedRoar;
    private boolean ambientStarted;

    private static final String LINE_1 = "I can't die yet...";
    private static final String LINE_2 = "There's still so much for me to achieve, to accomplish.";
    private static final String LINE_3 = "I REFUSE TO DIE.";
    private static final String LINE_FINAL = "But it refused.";

    public RefusalScreen() {
        super(Component.empty());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        ticks++;

        Minecraft mc = Minecraft.getInstance();

        // One-time dramatic roar at start
        if (!playedRoar) {
            if (mc.player != null) {
                mc.player.playSound(
                        net.minecraft.sounds.SoundEvents.WARDEN_ROAR,
                        1.8F,
                        0.85F
                );
            }
            playedRoar = true;
        }

        // Start low ambient tone after a moment so it's not dead silent
        if (!ambientStarted && ticks > 15) {
            if (mc.player != null) {
                mc.player.playSound(
                        net.minecraft.sounds.SoundEvents.AMBIENT_CAVE.value(),
                        0.7F,
                        0.9F
                );
            }
            ambientStarted = true;
        }

        // Close a bit after the final line finishes (~11 seconds total)
        if (ticks > 220) {
            mc.setScreen(null);
        }
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partial) {

        // Full black background
        gui.fill(0, 0, this.width, this.height, 0xFF000000);

        int centerY = this.height / 2;

        // ---- SCREEN SHAKE CALC ----
        int shakeX = 0;
        int shakeY = 0;
        if (ticks >= 160 && ticks <= 190) {
            // Shake strongest at 160 and fade out towards 190
            int strength = 4;
            double fade = 1.0 - ((ticks - 160) / 30.0); // 1 → 0
            int amp = (int) (strength * Math.max(0.0, fade));

            if (amp > 0) {
                // Simple pseudo-random based on ticks to keep it deterministic
                int seed = ticks * 31;
                shakeX = (seed % (amp * 2 + 1)) - amp;
                shakeY = ((seed / 7) % (amp * 2 + 1)) - amp;
            }
        }

        // Apply shake to all text / overlays
        gui.pose().pushPose();
        gui.pose().translate(shakeX, shakeY, 0);

        // Helper: ~20 ticks from 0 → 255 alpha
        java.util.function.IntUnaryOperator fade = (t) ->
                Math.min(255, Math.max(0, (int) (t * 12.75)));

        // ---------- LINES 1–3 (only before final phase) ----------
        if (ticks < 160) {
            // LINE 1
            if (ticks >= 20) {
                int alpha = (ticks < 40)
                        ? fade.applyAsInt(ticks - 20)
                        : 255;
                drawCentered(gui, LINE_1, centerY - 40, alpha, 0xFFFFFF);
            }

            // LINE 2
            if (ticks >= 60) {
                int alpha = (ticks < 80)
                        ? fade.applyAsInt(ticks - 60)
                        : 255;
                drawCentered(gui, LINE_2, centerY - 10, alpha, 0xFFFFFF);
            }

            // LINE 3
            if (ticks >= 100) {
                int alpha = (ticks < 120)
                        ? fade.applyAsInt(ticks - 100)
                        : 255;
                drawCentered(gui, LINE_3, centerY + 20, alpha, 0xFFFFFF);
            }
        }

        // ---------- FINAL RED LINE: only text on screen ----------
        if (ticks >= 160) {
            int alpha = (ticks < 180)
                    ? fade.applyAsInt(ticks - 160)
                    : 255;

            // Draw centered in the middle of the screen, 2x size
            drawCenteredScaled(gui, LINE_FINAL, this.width / 2, centerY, alpha, 0xFF0000, 2.0f);
        }

        // ---------- RED VIGNETTE BUILD-UP ----------
        if (ticks >= 140) {
            int raw = (ticks - 140) * 8;
            int alpha = Math.min(180, Math.max(0, raw));
            int color = ((alpha & 0xFF) << 24) | 0x550000; // dark red overlay
            gui.fill(0, 0, this.width, this.height, color);
        }

        // ---------- WHITE FLASH RIGHT BEFORE CUT BACK ----------
        if (ticks >= 210 && ticks <= 220) {
            float t = (220 - ticks) / 10.0F; // 1 → 0
            int alpha = (int)(t * 255.0F);
            int color = ((alpha & 0xFF) << 24) | 0xFFFFFF;
            gui.fill(0, 0, this.width, this.height, color);
        }

        gui.pose().popPose();
    }

    // Normal centered text (no scaling)
    private void drawCentered(GuiGraphics gui, String text, int y, int alpha, int rgb) {
        var font = Minecraft.getInstance().font;
        int x = (this.width - font.width(text)) / 2;

        int argb = ((alpha & 0xFF) << 24) | (rgb & 0xFFFFFF);
        gui.drawString(font, text, x, y, argb, false);
    }

    // Centered + scaled text for the final line
    private void drawCenteredScaled(
            GuiGraphics gui,
            String text,
            int centerX,
            int centerY,
            int alpha,
            int rgb,
            float scale
    ) {
        var font = Minecraft.getInstance().font;

        int color = ((alpha & 0xFF) << 24) | (rgb & 0xFFFFFF);

        gui.pose().pushPose();
        gui.pose().translate(centerX, centerY, 0);
        gui.pose().scale(scale, scale, 1.0F);

        int w = font.width(text);
        int h = font.lineHeight;

        gui.drawString(font, text, -w / 2, -h / 2, color, false);

        gui.pose().popPose();
    }
}
