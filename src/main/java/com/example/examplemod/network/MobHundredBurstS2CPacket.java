package com.example.examplemod.network;

import com.example.examplemod.mob.client.hud.MobTransformationOverlay;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record MobHundredBurstS2CPacket(int durationTicks) {

    public static void encode(MobHundredBurstS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.durationTicks);
    }

    public static MobHundredBurstS2CPacket decode(FriendlyByteBuf buf) {
        return new MobHundredBurstS2CPacket(buf.readVarInt());
    }

    public static void handle(MobHundredBurstS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> MobTransformationOverlay.startHundredBurst(msg.durationTicks));
        ctx.get().setPacketHandled(true);
    }
}
