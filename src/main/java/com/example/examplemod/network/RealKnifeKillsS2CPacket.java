package com.example.examplemod.network;

import com.example.examplemod.client.events.ClientRealKnifeKillsHud;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class RealKnifeKillsS2CPacket {
    public final int kills;

    public RealKnifeKillsS2CPacket(int kills) {
        this.kills = kills;
    }

    public static void encode(RealKnifeKillsS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.kills);
    }

    public static RealKnifeKillsS2CPacket decode(FriendlyByteBuf buf) {
        return new RealKnifeKillsS2CPacket(buf.readVarInt());
    }

    public static void handle(RealKnifeKillsS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ClientRealKnifeKillsHud.onKills(msg.kills));
        ctx.get().setPacketHandled(true);
    }
}
