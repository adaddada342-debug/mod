package com.example.examplemod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record CharaExplosionS2CPacket(Kind kind, double x, double y, double z,
                                      float visualRadius, float gameplayRadius, float intensity,
                                      int prechargeTicks, int detonationTick, int durationTicks, long seed) {

    public enum Kind {
        DEATH_REFUSAL,
        SPECIAL_HELL,
        VOID_LINE,
        GENERIC_TEST
    }

    public static void encode(CharaExplosionS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.kind == null ? Kind.GENERIC_TEST : msg.kind);
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeFloat(Math.max(1.0f, Math.min(240.0f, msg.visualRadius)));
        buf.writeFloat(Math.max(0.0f, Math.min(64.0f, msg.gameplayRadius)));
        buf.writeFloat(Math.max(0.05f, Math.min(4.0f, msg.intensity)));
        buf.writeVarInt(Math.max(0, Math.min(80, msg.prechargeTicks)));
        buf.writeVarInt(Math.max(8, Math.min(160, msg.detonationTick)));
        buf.writeVarInt(Math.max(40, Math.min(260, msg.durationTicks)));
        buf.writeLong(msg.seed);
    }

    public static CharaExplosionS2CPacket decode(FriendlyByteBuf buf) {
        return new CharaExplosionS2CPacket(
                buf.readEnum(Kind.class),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readLong()
        );
    }

    public static void handle(CharaExplosionS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> ClientPacketBridge.dispatch("handleExplosion", msg));
        context.setPacketHandled(true);
    }
}
