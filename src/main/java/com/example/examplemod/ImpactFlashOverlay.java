package com.example.examplemod;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

public class ImpactFlashOverlay implements IGuiOverlay {

    // You can register this instance in your client setup
    public static final ImpactFlashOverlay INSTANCE = new ImpactFlashOverlay();

    // how long the flash lasts (in ticks)
    public static final int MAX_TICKS = 4;
    public static int flashTicks = 0;

    /** Call this from client-side code when you want an impact flash */
    public static void trigger() {
        flashTicks = MAX_TICKS;
    }

    /** Optional: variable duration flash */
    public static void trigger(int ticks) {
        flashTicks = Math.max(1, Math.min(ticks, 40)); // clamp between 1 and 40
    }

    @Override
    public void render(ForgeGui forgeGui, GuiGraphics guiGraphics,
                       float partialTick, int width, int height) {

        if (flashTicks <= 0) return;

        // 1.0f -> 0.0f as it fades
        float alphaFrac = (float) flashTicks / (float) MAX_TICKS;
        int alpha = (int) (alphaFrac * 255.0f);

        // ARGB: alpha + white (you can change the colour if you want)
        int color = (alpha << 24) | 0x00FFFFFF;

        RenderSystem.enableBlend();
        guiGraphics.fill(0, 0, width, height, color);
        RenderSystem.disableBlend();

        flashTicks--;
    }
}
