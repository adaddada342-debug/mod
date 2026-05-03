package com.example.examplemod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record CharaExplosionS2CPacket(Kind kind, double x, double y, double z,
                                      float radius, float intensity, int durationTicks, int detonationTick, long seed) {

    public enum Kind {
        DEATH_REFUSAL,
        SPECIAL_HELL,
        VOID_LINE,
        GENERIC_TEST,
        DEV_TEST
    }

    public CharaExplosionS2CPacket(Kind kind, double x, double y, double z,
                                   float radius, float intensity, int durationTicks, long seed) {
        this(kind, x, y, z, radius, intensity, durationTicks, defaultDetonationTick(kind), seed);
    }

    private static int defaultDetonationTick(Kind kind) {
        return kind == Kind.DEV_TEST || kind == Kind.DEATH_REFUSAL ? 122 : -1;
    }

    public static void encode(CharaExplosionS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.kind == null ? Kind.GENERIC_TEST : msg.kind);
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeFloat(Math.max(1.0f, Math.min(64.0f, msg.radius)));
        buf.writeFloat(Math.max(0.05f, Math.min(4.0f, msg.intensity)));
        buf.writeVarInt(Math.max(20, Math.min(280, msg.durationTicks)));
        buf.writeVarInt(msg.detonationTick);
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
