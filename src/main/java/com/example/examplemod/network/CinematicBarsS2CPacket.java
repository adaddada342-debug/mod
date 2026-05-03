package com.example.examplemod.network;

import com.example.examplemod.client.gui.CinematicCutdownOverlay;
import com.example.examplemod.client.gui.ClientScreenOverlayGuard;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record CinematicBarsS2CPacket(int durationTicks) {

    public static void encode(CinematicBarsS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.durationTicks);
    }

    public static CinematicBarsS2CPacket decode(FriendlyByteBuf buf) {
        return new CinematicBarsS2CPacket(buf.readInt());
    }

    public static void handle(CinematicBarsS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (msg.durationTicks <= 0) CinematicCutdownOverlay.stopBars();
            else if (!ClientScreenOverlayGuard.suppressScreenOverlays()) CinematicCutdownOverlay.startBars(msg.durationTicks);
        });
        ctx.get().setPacketHandled(true);
    }
}
