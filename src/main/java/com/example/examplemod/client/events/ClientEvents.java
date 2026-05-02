package com.example.examplemod.client.events;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.gui.StatsScreen;
import com.example.examplemod.client.gui.CharacterSelectScreen;
import com.example.examplemod.client.hud.ImpactFlashOverlay;
import com.example.examplemod.client.input.ClientKeyHandler;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientEvents {

    private ClientEvents() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        if (ClientKeyHandler.OPEN_STATS_KEY != null && ClientKeyHandler.OPEN_STATS_KEY.consumeClick()) {
            mc.setScreen(new StatsScreen());
        }

        if (ClientKeyHandler.OPEN_CHARACTER_SELECT_KEY != null && ClientKeyHandler.OPEN_CHARACTER_SELECT_KEY.consumeClick()) {
            mc.setScreen(new CharacterSelectScreen());
        }
    }

    @Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class HudOverlayEvents {
        private HudOverlayEvents() {}

        @SubscribeEvent
        public static void registerOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("impact_flash",
                    (gui, gfx, partialTick, screenWidth, screenHeight) ->
                            ImpactFlashOverlay.render(gui, gfx, partialTick)
            );
        }
    }
}
