package com.example.examplemod.network;

import com.example.examplemod.client.cutscene.CutsceneManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class CutsceneS2CPacket {
    private final String id;
    private final int durationTicks;

    public CutsceneS2CPacket(String id, int durationTicks) {
        this.id = id;
        this.durationTicks = durationTicks;
    }

    public static void encode(CutsceneS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.id);
        buf.writeInt(msg.durationTicks);
    }

    public static CutsceneS2CPacket decode(FriendlyByteBuf buf) {
        return new CutsceneS2CPacket(buf.readUtf(64), buf.readInt());
    }

    public static void handle(CutsceneS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (msg.durationTicks <= 0 || msg.id == null || msg.id.isEmpty()) {
                CutsceneManager.stop();
            } else {
                CutsceneManager.start(msg.id, msg.durationTicks);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
