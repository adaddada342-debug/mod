package com.example.examplemod.network;

import com.example.examplemod.client.dialogue.ClientOverheadDialogue;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record OverheadDialogueS2CPacket(int entityId, String text) {

    public static void encode(OverheadDialogueS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
        buf.writeUtf(msg.text, 256);
    }

    public static OverheadDialogueS2CPacket decode(FriendlyByteBuf buf) {
        return new OverheadDialogueS2CPacket(
                buf.readVarInt(),
                buf.readUtf(256)
        );
    }

    public static void handle(OverheadDialogueS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                ClientOverheadDialogue.start(msg.entityId, msg.text)
        );
        ctx.get().setPacketHandled(true);
    }
}
