package com.example.examplemod.network;

import com.example.examplemod.client.ClientLeftArmHide;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class HideLeftArmS2CPacket {
    private final int ticks;

    public HideLeftArmS2CPacket(int ticks) {
        this.ticks = ticks;
    }

    public static void encode(HideLeftArmS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.ticks);
    }

    public static HideLeftArmS2CPacket decode(FriendlyByteBuf buf) {
        return new HideLeftArmS2CPacket(buf.readVarInt());
    }

    public static void handle(HideLeftArmS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientLeftArmHide.hideForTicks(msg.ticks));
        ctx.get().setPacketHandled(true);
    }
}
