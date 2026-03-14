package com.example.examplemod.client.hud;

import com.example.examplemod.Determinant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class KnifeComboHud {

    private static int showTicks = 0;
    private static int step = 0;

    private KnifeComboHud() {}

    public static void show(int comboStep) {
        step = comboStep;
        showTicks = 10; // 10 game ticks ~= 0.5s at 20 TPS
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (showTicks > 0) showTicks--;
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (showTicks <= 0) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        GuiGraphics gg = event.getGuiGraphics();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();

        String txt = String.valueOf(step);
        int scale = 4;

        gg.pose().pushPose();
        gg.pose().translate(w / 2f, h / 2f - 20, 0);
        gg.pose().scale(scale, scale, 1);

        int x = -mc.font.width(txt) / 2;
        gg.drawString(mc.font, Component.literal(txt), x, 0, 0xFFFFFF, true);

        gg.pose().popPose();
    }
}
