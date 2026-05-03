package com.example.examplemod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record CharaDialogueS2CPacket(String text, int ticksPerChar, int durationTicks, int mode) {

    public static final int MODE_SUBTITLE_BOX = 0;
    public static final int MODE_ACTIONBAR = 1;
    public static final int MODE_TITLE_CARD = 2;
    public static final int MODE_WORLD_CAPTION = 3;
    public static final int MODE_AMBIENT = 4;
    public static final int MODE_VERDICT = 5;

    private static final int MODE_MAX = 5;

    public static void encode(CharaDialogueS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.text == null ? "" : msg.text, 512);
        buf.writeVarInt(Math.max(1, msg.ticksPerChar));
        buf.writeVarInt(Math.max(1, msg.durationTicks));
        buf.writeVarInt(Math.max(0, Math.min(MODE_MAX, msg.mode)));
    }

    public static CharaDialogueS2CPacket decode(FriendlyByteBuf buf) {
        return new CharaDialogueS2CPacket(
                buf.readUtf(512),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt()
        );
    }

    public static void handle(CharaDialogueS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> ClientPacketBridge.dispatch("handleDialogue", msg));
        context.setPacketHandled(true);
    }
}
