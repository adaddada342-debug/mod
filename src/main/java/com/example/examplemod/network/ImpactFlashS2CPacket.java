package com.example.examplemod.network;

import com.example.examplemod.client.fx.ClientImpactFX;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Sent from server -> client (attacker only) to show a brief impact flash.
 * This is separate from ImpactFXS2CPacket so we don't flash everyone nearby.
 */
public class ImpactFlashS2CPacket {
    public final float baseStrength; // 0..1
    public final int flashTicks;      // duration in ticks

    public ImpactFlashS2CPacket(float baseStrength, int flashTicks) {
        this.baseStrength = baseStrength;
        this.flashTicks = flashTicks;
    }

    public static void encode(ImpactFlashS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeFloat(msg.baseStrength);
        buf.writeVarInt(msg.flashTicks);
    }

    public static ImpactFlashS2CPacket decode(FriendlyByteBuf buf) {
        return new ImpactFlashS2CPacket(buf.readFloat(), buf.readVarInt());
    }

    public static void handle(ImpactFlashS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientImpactFX.triggerFlash(msg.baseStrength, msg.flashTicks));
        ctx.get().setPacketHandled(true);
    }
}
