package com.example.examplemod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record CharaDeterminationS2CPacket(int value, String reason) {

    public static void encode(CharaDeterminationS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(Math.max(0, Math.min(100, msg.value)));
        buf.writeUtf(msg.reason == null ? "" : msg.reason, 64);
    }

    public static CharaDeterminationS2CPacket decode(FriendlyByteBuf buf) {
        return new CharaDeterminationS2CPacket(buf.readVarInt(), buf.readUtf(64));
    }

    public static void handle(CharaDeterminationS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> ClientPacketBridge.dispatch("handleDetermination", msg));
        context.setPacketHandled(true);
    }
}
