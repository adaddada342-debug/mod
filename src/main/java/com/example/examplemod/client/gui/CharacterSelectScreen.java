package com.example.examplemod.client.gui;

import com.example.examplemod.client.character.ClientCharacterState;
import com.example.examplemod.network.CharacterSelectC2SPacket;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class CharacterSelectScreen extends Screen {

    private int charaX0, charaY0, charaX1, charaY1;
    private int mobX0, mobY0, mobX1, mobY1;
    private int disabledFeedbackTicks = 0;

    public CharacterSelectScreen() {
        super(Component.literal("DETERMINANT"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return ClientCharacterState.hasSelected();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!ClientCharacterState.hasSelected() && keyCode == 256) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void tick() {
        if (disabledFeedbackTicks > 0) disabledFeedbackTicks--;
        if (ClientCharacterState.hasSelected() && Minecraft.getInstance().player != null) {
            onClose();
        }
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        renderBackground(gui);
        gui.fill(0, 0, width, height, ClientScreenOverlayGuard.cappedArgb(60, 0x000000));

        drawCentered(gui, "DETERMINANT", width / 2, 34, 0xFFFFFFFF);
        drawCentered(gui, "Choose who answers.", width / 2, 56, 0xFFB0B0B0);

        int cardW = Math.min(260, Math.max(170, (width - 80) / 2));
        int cardH = 138;
        int gap = 24;
        int totalW = cardW * 2 + gap;
        int startX = (width - totalW) / 2;
        int y = Math.max(86, (height - cardH) / 2);

        charaX0 = startX;
        charaY0 = y;
        charaX1 = startX + cardW;
        charaY1 = y + cardH;
        mobX0 = charaX1 + gap;
        mobY0 = y;
        mobX1 = mobX0 + cardW;
        mobY1 = y + cardH;

        boolean charaHover = inside(mouseX, mouseY, charaX0, charaY0, charaX1, charaY1);
        boolean mobHover = inside(mouseX, mouseY, mobX0, mobY0, mobX1, mobY1);

        drawCard(gui, charaX0, charaY0, charaX1, charaY1, charaHover,
                "CHARA", "Playable", "Precision / LOVE / Real Knife", true);
        drawCard(gui, mobX0, mobY0, mobX1, mobY1, mobHover,
                "MOB", "Locked", "Psychic pressure / Coming Soon", false);

        if (disabledFeedbackTicks > 0) {
            drawCentered(gui, "That answer is not ready.", width / 2, mobY1 + 18, 0xFF999999);
        }

        drawCentered(gui, "This choice is saved. Use /det character reset to change it.",
                width / 2, height - 28, 0xFF777777);
        super.render(gui, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        if (inside((int) mouseX, (int) mouseY, charaX0, charaY0, charaX1, charaY1)) {
            ModNetworking.CHANNEL.sendToServer(new CharacterSelectC2SPacket("chara"));
            return true;
        }
        if (inside((int) mouseX, (int) mouseY, mobX0, mobY0, mobX1, mobY1)) {
            disabledFeedbackTicks = 45;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void drawCard(GuiGraphics gui, int x0, int y0, int x1, int y1, boolean hover,
                          String title, String status, String description, boolean playable) {
        int fill = playable ? 0xFF050505 : 0xFF161616;
        int border = playable ? (hover ? 0xFFFF3030 : 0xFF9B1111) : 0xFF555555;
        gui.fill(x0, y0, x1, y1, fill);
        drawBorder(gui, x0, y0, x1, y1, border);

        if (playable && hover) {
            for (int yy = y0 + 7; yy < y1; yy += 9) {
                gui.fill(x0 + 2, yy, x1 - 2, yy + 1, 0x33FF0000);
            }
            gui.fill(x0 + 10, y0 + 9, x1 - 10, y0 + 11, 0x55FF0000);
        }

        int centerX = (x0 + x1) / 2;
        drawCentered(gui, title, centerX, y0 + 24, playable ? 0xFFFFFFFF : 0xFF999999);
        drawCentered(gui, status, centerX, y0 + 54, playable ? 0xFFFF3333 : 0xFF777777);
        drawCentered(gui, description, centerX, y0 + 84, playable ? 0xFFE8E8E8 : 0xFF888888);
        drawCentered(gui, playable ? "Select" : "Coming Soon", centerX, y1 - 28,
                playable ? (hover ? 0xFFFF6060 : 0xFFDDDDDD) : 0xFF666666);
    }

    private void drawBorder(GuiGraphics gui, int x0, int y0, int x1, int y1, int color) {
        gui.fill(x0, y0, x1, y0 + 2, color);
        gui.fill(x0, y1 - 2, x1, y1, color);
        gui.fill(x0, y0, x0 + 2, y1, color);
        gui.fill(x1 - 2, y0, x1, y1, color);
    }

    private void drawCentered(GuiGraphics gui, String text, int x, int y, int color) {
        gui.drawString(font, Component.literal(text), x - font.width(text) / 2, y, color, false);
    }

    private boolean inside(int x, int y, int x0, int y0, int x1, int y1) {
        return x >= x0 && x <= x1 && y >= y0 && y <= y1;
    }
}
