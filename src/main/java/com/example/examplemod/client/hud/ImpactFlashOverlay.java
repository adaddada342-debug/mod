package com.example.examplemod.client.hud;

import com.example.examplemod.Determinant;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.gui.overlay.ForgeGui;

public final class ImpactFlashOverlay {

    private static final ResourceLocation TEX =
            new ResourceLocation(Determinant.MODID, "textures/gui/impact_flash.png");

    private ImpactFlashOverlay() {}

    /**
     * Forge GUI overlay render hook
     * Signature MUST be (ForgeGui, GuiGraphics, float)
     */
    public static void render(ForgeGui gui, GuiGraphics gfx, float partialTick) {
        float alpha = ImpactFlashController.getAlpha();
        if (alpha <= 0f) return;

        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        gfx.setColor(1f, 1f, 1f, alpha);
        gfx.blit(TEX, 0, 0, 0, 0, w, h, w, h);
        gfx.setColor(1f, 1f, 1f, 1f);

        RenderSystem.disableBlend();
    }
}
