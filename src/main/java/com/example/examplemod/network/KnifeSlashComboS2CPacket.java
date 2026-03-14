package com.example.examplemod.network;

import com.example.examplemod.client.events.ClientKnifeSlashComboHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class KnifeSlashComboS2CPacket {
    public final int comboStep;

    public KnifeSlashComboS2CPacket(int comboStep) {
        this.comboStep = comboStep;
    }

    public static void encode(KnifeSlashComboS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.comboStep);
    }

    public static KnifeSlashComboS2CPacket decode(FriendlyByteBuf buf) {
        return new KnifeSlashComboS2CPacket(buf.readVarInt());
    }

    public static void handle(KnifeSlashComboS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->     ClientKnifeSlashComboHandler.onCombo(msg.comboStep));
        ctx.get().setPacketHandled(true);
    }
}
