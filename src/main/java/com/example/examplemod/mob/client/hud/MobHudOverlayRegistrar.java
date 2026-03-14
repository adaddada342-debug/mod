package com.example.examplemod.mob.client.hud;

import com.example.examplemod.Determinant;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MobHudOverlayRegistrar {

    private MobHudOverlayRegistrar() {}

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("mob_percent",
                (gui, guiGraphics, partialTick, screenWidth, screenHeight) ->
                        MobPercentHudOverlay.render(guiGraphics, partialTick, screenWidth)
        );

        event.registerAboveAll("mob_presence",
                (gui, guiGraphics, partialTick, screenWidth, screenHeight) ->
                        MobPresenceOverlay.render(guiGraphics, partialTick, screenWidth, screenHeight)
        );

        event.registerAboveAll("mob_transform",
                (gui, guiGraphics, partialTick, screenWidth, screenHeight) ->
                        MobTransformationOverlay.render(guiGraphics, partialTick, screenWidth, screenHeight)
        );
    }
}
