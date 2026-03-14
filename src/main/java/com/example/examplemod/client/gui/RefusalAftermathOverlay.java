package com.example.examplemod.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(value = Dist.CLIENT)
public final class RefusalAftermathOverlay {

    private RefusalAftermathOverlay() {}

    @SubscribeEvent
    public static void render(RenderGuiOverlayEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        if (mc.player.hasEffect(net.minecraft.world.effect.MobEffects.WEAKNESS)
                && !mc.player.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE)) {

            GuiGraphics g = e.getGuiGraphics();
            int w = e.getWindow().getGuiScaledWidth();
            int h = e.getWindow().getGuiScaledHeight();

            g.fill(0, 0, w, h, 0x33000000);
        }
    }
}
