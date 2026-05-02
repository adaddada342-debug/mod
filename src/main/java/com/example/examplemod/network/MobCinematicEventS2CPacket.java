package com.example.examplemod.network;

import com.example.examplemod.mob.client.fx.MobCinematicEffects;
import com.example.examplemod.mob.fx.MobCinematicEvent;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record MobCinematicEventS2CPacket(MobCinematicEvent event, float intensity) {

    public static void encode(MobCinematicEventS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.event);
        buf.writeFloat(msg.intensity);
    }

    public static MobCinematicEventS2CPacket decode(FriendlyByteBuf buf) {
        return new MobCinematicEventS2CPacket(buf.readEnum(MobCinematicEvent.class), buf.readFloat());
    }

    public static void handle(MobCinematicEventS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> MobCinematicEffects.trigger(msg.event(), msg.intensity()));
        ctx.get().setPacketHandled(true);
    }
}