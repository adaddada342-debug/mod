package com.example.examplemod.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

public final class FakeDeathRefusalScreen extends Screen {

    private static final int DEATH_GLITCH_TICK = 15;
    private static final int REFUSAL_TICK = 35;
    private static final int SOUL_TICK = 55;

    private final int durationTicks;
    private final long seed;
    private int age;

    public FakeDeathRefusalScreen(int durationTicks, long seed) {
        super(Component.literal("You Died!"));
        this.durationTicks = Mth.clamp(durationTicks, 20, 120);
        this.seed = seed;
    }

    @Override
    protected void init() {
        addDisabledButton("Respawn", this.width / 2 - 102, this.height / 4 + 72);
        addDisabledButton("Title Screen", this.width / 2 + 2, this.height / 4 + 72);
    }

    private void addDisabledButton(String text, int x, int y) {
        Button button = Button.builder(Component.literal(text), ignored -> {})
                .bounds(x, y, 100, 20)
                .build();
        button.active = false;
        addRenderableWidget(button);
    }

    @Override
    public void tick() {
        age++;
        if (age >= durationTicks) {
            Minecraft.getInstance().setScreen(null);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        float t = age + partialTick;
        if (!ClientScreenOverlayGuard.disableAllScreenOverlays) {
            gui.fill(0, 0, this.width, this.height, ClientScreenOverlayGuard.cappedArgb(60, 0x000000));
        }

        if (t < REFUSAL_TICK) {
            renderFakeDeath(gui, t);
            super.render(gui, mouseX, mouseY, partialTick);
        } else if (t < SOUL_TICK) {
            renderRefusal(gui, t);
        } else {
            renderSoul(gui, t);
        }
    }

    private void renderFakeDeath(GuiGraphics gui, float t) {
        int cx = this.width / 2;
        int y = this.height / 4;
        if (t < DEATH_GLITCH_TICK) {
            drawCentered(gui, "You Died!", cx, y, 0xFFFF5555);
            return;
        }

        int phase = (int) ((t - DEATH_GLITCH_TICK) / 3.0f);
        String title = switch (phase % 5) {
            case 0 -> "You Di_d";
            case 1 -> "Result: Death";
            case 2 -> "Result: Invalid";
            case 3 -> "Outcome rejected";
            default -> "Write denied";
        };
        int jitter = (((int) seed + phase * 17) & 3) - 1;
        drawCentered(gui, title, cx + jitter, y, phase % 2 == 0 ? 0xFFFF7777 : 0xFFFFFFFF);
        drawCentered(gui, "process returned nonzero outcome", cx - jitter, y + 22, 0xFFB8B8B8);

        int tearY = y + 48 + (phase % 4) * 6;
        gui.fill(cx - 118, tearY, cx + 118, tearY + 1, 0x88FF2020);
        gui.fill(cx - 75 + jitter * 8, tearY + 5, cx + 92, tearY + 6, 0x66FFFFFF);
    }

    private void renderRefusal(GuiGraphics gui, float t) {
        float u = Mth.clamp((t - REFUSAL_TICK) / 20.0f, 0.0f, 1.0f);
        int alpha = Mth.clamp((int) (255.0f * Math.min(1.0f, u * 2.4f)), 0, 255);
        int color = (alpha << 24) | 0x00E8E8E8;
        drawCentered(gui, "But it refused.", this.width / 2, this.height / 2 - 4, color);
    }

    private void renderSoul(GuiGraphics gui, float t) {
        int cx = this.width / 2;
        int cy = this.height / 2;
        float pulse = 0.5f + 0.5f * Mth.sin(t * 0.45f);
        drawCentered(gui, "But it refused.", cx, cy - 54, 0x88E8E8E8);
        drawSoulHalf(gui, cx - 6, cy, -1, 0xCCAA0505);
        drawSoulHalf(gui, cx + 6, cy, 1, 0xCCAA0505);
        gui.fill(cx - 1, cy - 17, cx + 1, cy - 10, 0xFFFFFFFF);
        gui.fill(cx + 1, cy - 10, cx + 3, cy - 3, 0xFFFFE0D0);
        gui.fill(cx - 2, cy - 3, cx, cy + 8, 0xFFFFFFFF);
        gui.fill(cx, cy + 8, cx + 2, cy + 19, 0xFFFF3030);
        int glow = Mth.clamp((int) (70 + pulse * 70), 0, 150);
        gui.fill(cx - 3, cy - 3, cx + 3, cy + 3, (glow << 24) | 0xFFF6E8);
    }

    private void drawSoulHalf(GuiGraphics gui, int cx, int cy, int side, int color) {
        int dir = side < 0 ? -1 : 1;
        gui.fill(cx - 3, cy - 18, cx + 3, cy - 10, color);
        gui.fill(cx - 7, cy - 10, cx + 5 * dir, cy - 2, color);
        gui.fill(cx - 8, cy - 2, cx + 4 * dir, cy + 7, color);
        gui.fill(cx - 6, cy + 7, cx + 3 * dir, cy + 15, color);
        gui.fill(cx - 3, cy + 15, cx + 1 * dir, cy + 21, color);
    }

    private void drawCentered(GuiGraphics gui, String text, int x, int y, int color) {
        gui.drawString(this.font, Component.literal(text), x - this.font.width(text) / 2, y, color, false);
    }
}
