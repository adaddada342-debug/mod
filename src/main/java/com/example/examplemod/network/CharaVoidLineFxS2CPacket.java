package com.example.examplemod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record CharaVoidLineFxS2CPacket(double ax, double ay, double az,
                                       double bx, double by, double bz,
                                       float width, int chargeTicks, int burstTicks,
                                       float power, long seed) {

    public static void encode(CharaVoidLineFxS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.ax);
        buf.writeDouble(msg.ay);
        buf.writeDouble(msg.az);
        buf.writeDouble(msg.bx);
        buf.writeDouble(msg.by);
        buf.writeDouble(msg.bz);
        buf.writeFloat(Math.max(0.05f, Math.min(6.0f, msg.width)));
        buf.writeVarInt(Math.max(0, Math.min(100, msg.chargeTicks)));
        buf.writeVarInt(Math.max(1, Math.min(80, msg.burstTicks)));
        buf.writeFloat(Math.max(0.1f, Math.min(4.0f, msg.power)));
        buf.writeLong(msg.seed);
    }

    public static CharaVoidLineFxS2CPacket decode(FriendlyByteBuf buf) {
        return new CharaVoidLineFxS2CPacket(
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readFloat(),
                buf.readLong()
        );
    }

    public static void handle(CharaVoidLineFxS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> ClientPacketBridge.dispatch("handleVoidLine", msg));
        context.setPacketHandled(true);
    }
}
