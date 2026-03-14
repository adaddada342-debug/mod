package com.example.examplemod.network;

import com.example.examplemod.client.gui.CinematicCutdownOverlay;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record CinematicSubtitleS2CPacket(String text, int ticksPerChar, int durationTicks) {

    public static void encode(CinematicSubtitleS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.text, 32767);
        buf.writeVarInt(msg.ticksPerChar);
        buf.writeVarInt(msg.durationTicks);
    }

    public static CinematicSubtitleS2CPacket decode(FriendlyByteBuf buf) {
        String t = buf.readUtf(32767);
        int tpc = buf.readVarInt();
        int dur = buf.readVarInt();
        return new CinematicSubtitleS2CPacket(t, tpc, dur);
    }

    public static void handle(CinematicSubtitleS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (msg.durationTicks <= 0 || msg.text == null || msg.text.isEmpty()) {
                CinematicCutdownOverlay.stopSubtitle();
            } else {
                CinematicCutdownOverlay.startSubtitle(msg.text, Math.max(1, msg.ticksPerChar), msg.durationTicks);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
