package com.example.examplemod.client.events;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.cutscene.CinematicManager;
import com.example.examplemod.client.gui.StatsScreen;
import com.example.examplemod.client.hud.ImpactFlashOverlay;
import com.example.examplemod.client.input.ClientKeyHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;


@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ClientEvents {

    private static int refusedCooldown = 0;
    private static float lastHealth = -1f;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null) return;

        // open stats screen on V
        if (ClientKeyHandler.OPEN_STATS_KEY != null
                && ClientKeyHandler.OPEN_STATS_KEY.consumeClick()) {
            mc.setScreen(new StatsScreen());
        }

        // handle BUT IT REFUSED trigger
        handleRefusal(mc, player);
    }

    private static void handleRefusal(Minecraft mc, LocalPlayer player) {
        if (refusedCooldown > 0) {
            refusedCooldown--;
        }

        float hp = player.getHealth();
        float maxHp = player.getMaxHealth();

        // derive LV from max HP (+2 HP per LV)
        double extraHealth = maxHp - 20.0f;
        int lv = (int) Math.max(0, Math.round(extraHealth / 2.0));

        boolean glowing = player.hasEffect(MobEffects.GLOWING);

        if (refusedCooldown == 0
                && lv >= 10
                && hp == 2.0f
                && lastHealth > 2.0f
                && glowing
                && mc.screen == null) {

            CinematicManager.startRefusalCinematic();
            refusedCooldown = 200; // ~10 seconds
        }

        lastHealth = hp;
    }

    // ==========================
    //   OVERLAY REGISTRATION
    // ==========================

    @Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class HudOverlayEvents {

        @SubscribeEvent
        public static void registerOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("impact_flash",
                    (gui, gfx, partialTick, screenWidth, screenHeight) ->
                            ImpactFlashOverlay.render(gui, gfx, partialTick)
            );



        }
    }
}
