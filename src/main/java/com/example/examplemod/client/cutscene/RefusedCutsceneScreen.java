package com.example.examplemod.client.cutscene;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

public class RefusedCutsceneScreen extends Screen {

    private int tick;

    public RefusedCutsceneScreen() {
        super(Component.empty());
    }

    @Override
    protected void init() {
        super.init();
        tick = 0;

        // Initial shock sound
        if (Minecraft.getInstance().player != null) {
            var p = Minecraft.getInstance().player;
            p.level().playLocalSound(
                    p.getX(), p.getY(), p.getZ(),
                    SoundEvents.LIGHTNING_BOLT_THUNDER,
                    SoundSource.PLAYERS,
                    0.8f,
                    1.4f,
                    false
            );
        }
    }

    @Override
    public boolean isPauseScreen() {
        return true; // freeze world during cutscene
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false; // no skipping
    }

    @Override
    public void tick() {
        super.tick();
        tick++;

        var mc = Minecraft.getInstance();
        var player = mc.player;

        // Heartbeat / tension sound
        if (tick == 40 && player != null) {
            player.level().playLocalSound(
                    player.getX(), player.getY(), player.getZ(),
                    SoundEvents.WARDEN_HEARTBEAT,
                    SoundSource.PLAYERS,
                    1.0f,
                    0.8f,
                    false
            );
        }

        // Power-up chime when the soul "explodes"
        if (tick == 110 && player != null) {
            player.level().playLocalSound(
                    player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ENCHANTMENT_TABLE_USE,
                    SoundSource.PLAYERS,
                    1.0f,
                    1.2f,
                    false
            );
        }

        // End of cutscene: close & give brief buff
        if (tick > 150) {
            if (player != null) {
                player.addEffect(new MobEffectInstance(
                        MobEffects.DAMAGE_BOOST,
                        20 * 12, // 12 seconds
                        1,
                        false,
                        true,
                        true
                ));
                player.addEffect(new MobEffectInstance(
                        MobEffects.DAMAGE_RESISTANCE,
                        20 * 12,
                        0,
                        false,
                        true,
                        true
                ));
                player.addEffect(new MobEffectInstance(
                        MobEffects.MOVEMENT_SPEED,
                        20 * 12,
                        0,
                        false,
                        true,
                        true
                ));
            }

            mc.setScreen(null);
        }
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        int w = this.width;
        int h = this.height;

        // ===== LAYER 1: base black background =====
        gui.fill(0, 0, w, h, 0xFF000000);

        // ===== PHASE 0: "camera closing in" (0–20 ticks) =====
        if (tick < 20) {
            float t = tick / 20.0f;
            int barSize = (int) (t * (h / 2f));

            // black bars top/bottom like an anime camera zoom
            gui.fill(0, 0, w, barSize, 0xFF000000);
            gui.fill(0, h - barSize, w, h, 0xFF000000);

            // slight white flash in the middle
            int alpha = (int) (255 * (1.0f - t));
            int flashColor = (alpha << 24) | 0xFFFFFF;
            gui.fill(0, 0, w, h, flashColor);
        }

        // subtle red vignette after the flash starts to fade
        if (tick >= 10) {
            int alpha = 80;
            int color = (alpha << 24) | 0x220000;
            gui.fill(0, 0, w, h, color);
        }

        // ===== PHASE 1: "You can't die here." (20–60) =====
        if (tick >= 20 && tick < 60) {
            String line = "You can't die here.";

            double phase = (tick - 20) / 3.0;
            int jitterX = (int) (Math.sin(phase * 2.1) * 2);
            int jitterY = (int) (Math.cos(phase * 1.7) * 1);

            int y = h / 2 - 30 + jitterY;
            drawCentered(gui, line, w / 2 + jitterX, y, 0xFFCCCCCC);

            // faint echo / glitch line
            if ((tick / 3) % 2 == 0) {
                drawCentered(gui, line, w / 2 + jitterX + 1, y + 1, 0x33FFFFFF);
            }
        }

        // ===== PHASE 2: player silhouette + shattered soul (60–100) =====
        if (tick >= 60 && tick < 100) {
            float t = (tick - 60) / 40.0f; // 0 → 1

            // player "silhouette" as a simple black figure with white outline
            int silWidth = 40;
            int silHeight = 70;
            int cx = w / 2;
            int cy = h / 2 + 10;

            int x0 = cx - silWidth / 2;
            int y0 = cy - silHeight / 2;
            int x1 = cx + silWidth / 2;
            int y1 = cy + silHeight / 2;

            // white border
            gui.fill(x0 - 2, y0 - 2, x1 + 2, y1 + 2, 0xFFFFFFFF);
            // black body
            gui.fill(x0, y0, x1, y1, 0xFF000000);

            // "head"
            int headSize = 18;
            int hx0 = cx - headSize / 2;
            int hy0 = y0 - headSize - 2;
            int hx1 = cx + headSize / 2;
            int hy1 = hy0 + headSize;

            gui.fill(hx0 - 2, hy0 - 2, hx1 + 2, hy1 + 2, 0xFFFFFFFF);
            gui.fill(hx0, hy0, hx1, hy1, 0xFF000000);

            // shattered soul pieces (three hearts drifting apart)
            String heart = "\u2665";
            int baseY = hy0 + headSize + 6;

            // left piece
            drawCentered(gui, heart,
                    cx - 18 - (int) (t * 10),
                    baseY - (int) (t * 4),
                    0xFFFF5555);

            // center faint
            drawCentered(gui, heart,
                    cx,
                    baseY,
                    0x55FFFFFF);

            // right piece
            drawCentered(gui, heart,
                    cx + 18 + (int) (t * 10),
                    baseY - (int) (t * 4),
                    0xFFFF55FF);
        }

        // ===== PHASE 3: soul re-forming + build up (100–120) =====
        if (tick >= 100 && tick < 120) {
            float t = (tick - 100) / 20.0f; // 0 → 1
            String heart = "\u2665";
            int cx = w / 2;
            int cy = h / 2;

            // three hearts lerping back into center
            int offset = (int) ( (1.0f - t) * 20);

            drawCentered(gui, heart, cx - offset, cy, 0xFFFF5555);
            drawCentered(gui, heart, cx + offset, cy, 0xFFFF55FF);
            drawCentered(gui, heart, cx, cy - offset / 2, 0xFFFFFFFF);

            // glow pulse
            int radius = 30 + (int) (t * 40);
            int alpha = (int) (150 * t);
            int glowColor = (alpha << 24) | 0xFFFFFF;
            int gx0 = cx - radius;
            int gy0 = cy - radius;
            int gx1 = cx + radius;
            int gy1 = cy + radius;
            gui.fill(gx0, gy0, gx1, gy1, glowColor);
        }

        // ===== PHASE 4: massive anime "BUT IT REFUSED." explosion (120–150) =====
        if (tick >= 120) {
            int phaseTicks = tick - 120;
            float t = Math.min(1.0f, phaseTicks / 20.0f); // 0 → 1 for the first 20 ticks

            // expanding white flash circle (fake with full-screen fade)
            int alpha = (int) (255 * (1.0f - t));
            int flashColor = (alpha << 24) | 0xFFFFFF;
            gui.fill(0, 0, w, h, flashColor);

            String text = "BUT IT REFUSED.";

            double wave = phaseTicks / 2.5;
            int jitterX = (int) (Math.sin(wave) * 4);
            int jitterY = (int) (Math.cos(wave * 1.3) * 3);

            int centerX = w / 2 + jitterX;
            int baseY = h / 2 + jitterY;

            // glowy outline layers
            int mainColor = 0xFFFFFFFF;
            int outline1 = 0xFFFF5555;
            int outline2 = 0xFFAA00FF;

            drawCentered(gui, text, centerX - 2, baseY, outline1);
            drawCentered(gui, text, centerX + 2, baseY, outline2);
            drawCentered(gui, text, centerX, baseY - 2, outline1);
            drawCentered(gui, text, centerX, baseY + 2, outline2);

            // core text
            drawCentered(gui, text, centerX, baseY, mainColor);
        }

        super.render(gui, mouseX, mouseY, partialTick);
    }

    private void drawCentered(GuiGraphics gui, String text, int centerX, int y, int color) {
        int w = this.font.width(text);
        gui.drawString(this.font, text, centerX - w / 2, y, color, false);
    }
}
