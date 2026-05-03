package com.example.examplemod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record CharaSpecialHellFxS2CPacket(double x, double y, double z,
                                          float radius, int durationTicks,
                                          int detonationTick, long seed) {

    public static void encode(CharaSpecialHellFxS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeFloat(Math.max(1.0f, Math.min(96.0f, msg.radius)));
        buf.writeVarInt(Math.max(20, Math.min(260, msg.durationTicks)));
        buf.writeVarInt(Math.max(0, Math.min(260, msg.detonationTick)));
        buf.writeLong(msg.seed);
    }

    public static CharaSpecialHellFxS2CPacket decode(FriendlyByteBuf buf) {
        return new CharaSpecialHellFxS2CPacket(
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readLong()
        );
    }

    public static void handle(CharaSpecialHellFxS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> ClientPacketBridge.dispatch("handleSpecialHell", msg));
        context.setPacketHandled(true);
    }
}
