package com.example.examplemod.client.events;

import com.example.examplemod.Determinant;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientRealKnifeKillsHud {

    private static int showTicks = 0;
    private static int lastStreak = 0;

    private ClientRealKnifeKillsHud() {}

    public static void onKills(int streak) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        lastStreak = streak;
        showTicks = 30; // show for 1.5 seconds

        mc.gui.setOverlayMessage(Component.literal("KILL STREAK: " + streak), false);

        System.out.println("[Determinant] Kill streak = " + streak);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        if (showTicks > 0) {
            showTicks--;
            if (showTicks == 0) {
                // Clear the overlay and reset the visible counter
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null) {
                    mc.gui.setOverlayMessage(Component.empty(), false);
                }
                lastStreak = 0;
            }
        }
    }
}
