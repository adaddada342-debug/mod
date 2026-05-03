package com.example.examplemod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record DeathRefusalSequenceS2CPacket(int durationTicks, long seed) {

    public static void encode(DeathRefusalSequenceS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(Math.max(20, Math.min(120, msg.durationTicks)));
        buf.writeLong(msg.seed);
    }

    public static DeathRefusalSequenceS2CPacket decode(FriendlyByteBuf buf) {
        return new DeathRefusalSequenceS2CPacket(buf.readVarInt(), buf.readLong());
    }

    public static void handle(DeathRefusalSequenceS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> ClientPacketBridge.dispatch("handleDeathRefusalSequence", msg));
        context.setPacketHandled(true);
    }
}
