package com.example.examplemod.network;

import com.example.examplemod.client.hud.RealKnifeStyleHud;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class RealKnifeStyleS2CPacket {
    public final int addPoints;
    public final String reason;

    public RealKnifeStyleS2CPacket(int addPoints, String reason) {
        this.addPoints = addPoints;
        this.reason = reason;
    }

    public static void encode(RealKnifeStyleS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.addPoints);
        buf.writeUtf(msg.reason, 64);
    }

    public static RealKnifeStyleS2CPacket decode(FriendlyByteBuf buf) {
        int pts = buf.readVarInt();
        String reason = buf.readUtf(64);
        return new RealKnifeStyleS2CPacket(pts, reason);
    }

    public static void handle(RealKnifeStyleS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> RealKnifeStyleHud.addStyle(msg.addPoints, msg.reason));
        ctx.get().setPacketHandled(true);
    }
}
