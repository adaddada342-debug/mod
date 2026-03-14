package com.example.examplemod.client.chat;

import com.example.examplemod.Determinant;
import com.example.examplemod.network.ModNetworking;
import com.example.examplemod.network.OverheadDialogueS2CPacket;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ChatDialogueInterceptor {

    @SubscribeEvent
    public static void onChat(ClientChatEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        String msg = e.getMessage().trim();
        if (msg.isEmpty()) return;

        // Cancel normal chat
        e.setCanceled(true);

        // Send to server, which will broadcast
        ModNetworking.CHANNEL.sendToServer(
                new OverheadDialogueS2CPacket(mc.player.getId(), msg)
        );
    }
}
