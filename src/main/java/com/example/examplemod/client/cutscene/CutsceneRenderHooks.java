package com.example.examplemod.client.cutscene;

import com.example.examplemod.Determinant;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(
        modid = Determinant.MODID,
        value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE
)
public class CutsceneRenderHooks {

    private CutsceneRenderHooks() {
    }

    /**
     * Hide first-person hands during cutscenes
     * (fixes the "mirror / looking at myself" effect)
     */
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (CutsceneManager.isActive()) {
            event.setCanceled(true);
        }
    }

    /**
     * Hide ALL HUD elements during cutscenes
     * (health bar, hotbar, crosshair, etc.)
     */
    @SubscribeEvent
    public static void onRenderGui(RenderGuiOverlayEvent.Pre event) {
        if (CutsceneManager.isActive()) {
            event.setCanceled(true);
        }
    }
}
