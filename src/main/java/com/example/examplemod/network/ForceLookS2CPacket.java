package com.example.examplemod.network;

import com.example.examplemod.client.cutscene.ClientLookLock;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class ForceLookS2CPacket {

    private final boolean enable;
    private final float yaw;
    private final float pitch;

    public ForceLookS2CPacket(boolean enable, float yaw, float pitch) {
        this.enable = enable;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public static void encode(ForceLookS2CPacket pkt, FriendlyByteBuf buf) {
        buf.writeBoolean(pkt.enable);
        buf.writeFloat(pkt.yaw);
        buf.writeFloat(pkt.pitch);
    }

    public static ForceLookS2CPacket decode(FriendlyByteBuf buf) {
        return new ForceLookS2CPacket(buf.readBoolean(), buf.readFloat(), buf.readFloat());
    }

    public static void handle(ForceLookS2CPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientLookLock.set(pkt.enable, pkt.yaw, pkt.pitch));
        ctx.get().setPacketHandled(true);
    }
}
