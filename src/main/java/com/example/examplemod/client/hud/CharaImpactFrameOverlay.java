package com.example.examplemod.client.hud;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.gui.ClientScreenOverlayGuard;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CharaImpactFrameOverlay {
    private static int ticksLeft;
    private static int maxTicks;
    private static int cooldownTicks;
    private static int color = 0xFFFFFF;
    private static int maxAlpha = 78;
    private static boolean edgeFrame;

    private CharaImpactFrameOverlay() {}

    public static void triggerCrimson(int ticks, int alpha) {
        trigger(ticks, alpha, 0xFF1A16, true);
    }

    public static void triggerWhiteCrimson(int ticks, int alpha) {
        trigger(ticks, alpha, 0xFFF0EA, true);
    }

    public static void trigger(int ticks, int alpha, int rgb, boolean edges) {
        if (!ClientScreenOverlayGuard.allowImpactFrameOverlay() || cooldownTicks > 0) return;
        maxTicks = Mth.clamp(ticks, 1, 3);
        ticksLeft = maxTicks;
        cooldownTicks = 8;
        color = rgb & 0x00FFFFFF;
        maxAlpha = Mth.clamp(alpha, 0, 90);
        edgeFrame = edges;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (ticksLeft > 0) ticksLeft--;
        if (cooldownTicks > 0) cooldownTicks--;
    }

    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Post event) {
        if (ticksLeft <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        float u = ticksLeft / (float) Math.max(1, maxTicks);
        int alpha = Mth.clamp((int) (maxAlpha * u), 0, 90);
        if (alpha <= 0) return;

        GuiGraphics gui = event.getGuiGraphics();
        int w = event.getWindow().getGuiScaledWidth();
        int h = event.getWindow().getGuiScaledHeight();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gui.fill(0, 0, w, h, (alpha << 24) | color);
        if (edgeFrame) {
            int edge = Mth.clamp(alpha + 26, 0, 120);
            int edgeColor = (edge << 24) | 0x2A0000;
            int thick = Math.max(2, Math.min(w, h) / 38);
            gui.fill(0, 0, w, thick, edgeColor);
            gui.fill(0, h - thick, w, h, edgeColor);
            gui.fill(0, 0, thick, h, edgeColor);
            gui.fill(w - thick, 0, w, h, edgeColor);
        }
        RenderSystem.disableBlend();
    }
}
