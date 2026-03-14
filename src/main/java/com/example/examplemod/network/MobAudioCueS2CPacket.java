package com.example.examplemod.network;

import com.example.examplemod.mob.audio.MobAudioCue;
import com.example.examplemod.mob.client.audio.MobAudioController;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record MobAudioCueS2CPacket(MobAudioCue cue, boolean active) {

    public static void encode(MobAudioCueS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.cue);
        buf.writeBoolean(msg.active);
    }

    public static MobAudioCueS2CPacket decode(FriendlyByteBuf buf) {
        return new MobAudioCueS2CPacket(buf.readEnum(MobAudioCue.class), buf.readBoolean());
    }

    public static void handle(MobAudioCueS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> MobAudioController.handleCue(msg.cue(), msg.active()));
        ctx.get().setPacketHandled(true);
    }
}
