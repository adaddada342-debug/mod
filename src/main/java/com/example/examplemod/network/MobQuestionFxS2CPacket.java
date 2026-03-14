package com.example.examplemod.network;

import com.example.examplemod.mob.client.hud.MobTransformationOverlay;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record MobQuestionFxS2CPacket(boolean active, int entryTicks) {

    public static void encode(MobQuestionFxS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.active);
        buf.writeVarInt(msg.entryTicks);
    }

    public static MobQuestionFxS2CPacket decode(FriendlyByteBuf buf) {
        return new MobQuestionFxS2CPacket(buf.readBoolean(), buf.readVarInt());
    }

    public static void handle(MobQuestionFxS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (msg.active) {
                MobTransformationOverlay.startQuestionFx(msg.entryTicks);
            } else {
                MobTransformationOverlay.stopQuestionFx();
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
