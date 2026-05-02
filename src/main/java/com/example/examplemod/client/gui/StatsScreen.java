package com.example.examplemod.client.gui;

import com.example.examplemod.client.character.ClientCharacterState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

public class StatsScreen extends Screen {

    public StatsScreen() {
        super(Component.literal("STATS"));
    }

    @Override
    public boolean isPauseScreen() {
        // Don’t fully pause the game when this is open
        return false;
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        int width = this.width;
        int height = this.height;

        // Center box
        int boxWidth = 200;
        int boxHeight = 170;
        int x0 = (width - boxWidth) / 2;
        int y0 = (height - boxHeight) / 2;
        int x1 = x0 + boxWidth;
        int y1 = y0 + boxHeight;

        // Solid black box with white border (Undertale style)
        gui.fill(x0, y0, x1, y1, 0xFF000000);        // black
        gui.fill(x0, y0, x1, y0 + 1, 0xFFFFFFFF);    // top border
        gui.fill(x0, y1 - 1, x1, y1, 0xFFFFFFFF);    // bottom border
        gui.fill(x0, y0, x0 + 1, y1, 0xFFFFFFFF);    // left border
        gui.fill(x1 - 1, y0, x1, y1, 0xFFFFFFFF);    // right border

        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            super.render(gui, mouseX, mouseY, partialTick);
            return;
        }

        // ----- Derive LV from max health -----
        float maxHp = player.getMaxHealth();  // server-side buff is synced
        float hp = player.getHealth();

        // baseHealth = 20.0, extraHealth = 2.0 * LV  =>  LV = (maxHp - 20) / 2
        double extraHealth = maxHp - 20.0;
        int lv = (int) Math.max(0, Math.round(extraHealth / 2.0));

        // Approximate kills from LV (5 kills per LV in your handler)
        int kills = lv * 5;

        // Display ATK and DEF based on LV
        double atkDisplay = 1.0 + lv * 0.5;       // same formula as your buff
        int armor = player.getArmorValue();
        int defDisplay = armor + lv;              // armor plus LV for clarity

        // ----- Draw text -----
        int lineY = y0 + 16;
        int lineStep = 14;
        int centerX = width / 2;

        // Name + LV
        drawCentered(gui,
                Component.literal(player.getName().getString() + "  LV " + lv),
                centerX, lineY);
        lineY += lineStep;

        drawCentered(gui,
                Component.literal("CHARACTER " + ClientCharacterState.selected().displayName().toUpperCase()),
                centerX, lineY);
        lineY += lineStep;

        // HP
        drawCentered(gui,
                Component.literal("HP  " + (int) hp + " / " + (int) maxHp),
                centerX, lineY);
        lineY += lineStep;

        // ATK
        drawCentered(gui,
                Component.literal("ATK " + String.format("%.1f", atkDisplay)),
                centerX, lineY);
        lineY += lineStep;

        // DEF
        drawCentered(gui,
                Component.literal("DEF " + defDisplay),
                centerX, lineY);
        lineY += lineStep;

        // KILLS (approx from LV)
        drawCentered(gui,
                Component.literal("KILLS " + kills),
                centerX, lineY);
        lineY += lineStep;

        drawCentered(gui,
                Component.literal("DETERMINATION " + ClientCharacterState.determination()),
                centerX, lineY);
        lineY += lineStep;

        // Hint
        drawCentered(gui,
                Component.literal("[Press ESC to close]"),
                centerX, lineY);

        super.render(gui, mouseX, mouseY, partialTick);
    }

    private void drawCentered(GuiGraphics gui, Component text, int centerX, int y) {
        int w = this.font.width(text);
        gui.drawString(this.font, text, centerX - w / 2, y, 0xFFFFFFFF, false);
    }
}
