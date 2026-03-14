package com.example.examplemod.network;

import com.example.examplemod.client.fx.ClientImpactFX;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;


public class ImpactFXS2CPacket {
    public final float strength;
    public final int shakeTicks;
    public final int flashTicks;

    public ImpactFXS2CPacket(float strength, int shakeTicks, int flashTicks) {
        this.strength = strength;
        this.shakeTicks = shakeTicks;
        this.flashTicks = flashTicks;
    }

    public static void encode(ImpactFXS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeFloat(msg.strength);
        buf.writeVarInt(msg.shakeTicks);
        buf.writeVarInt(msg.flashTicks);
    }

    public static ImpactFXS2CPacket decode(FriendlyByteBuf buf) {
        return new ImpactFXS2CPacket(buf.readFloat(), buf.readVarInt(), buf.readVarInt());
    }

    public static void handle(ImpactFXS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientImpactFX.trigger(msg.strength, msg.shakeTicks, msg.flashTicks));
        ctx.get().setPacketHandled(true);
    }
}
