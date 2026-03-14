package com.example.examplemod.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.overlay.ForgeGui;

public final class ImpactFlashOverlay {

    private ImpactFlashOverlay() {}

    /**
     * Forge GUI overlay render hook.
     * Draws a simple full-screen flash so the effect does not depend on any external texture asset.
     */
    public static void render(ForgeGui gui, GuiGraphics gfx, float partialTick) {
        float alpha = ImpactFlashController.getAlpha();
        if (alpha <= 0f) return;

        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        int a = Math.max(0, Math.min(255, (int) (alpha * 255.0f)));
        int color = (a << 24) | 0x00FFFFFF;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gfx.fill(0, 0, w, h, color);
        RenderSystem.disableBlend();
    }
}
