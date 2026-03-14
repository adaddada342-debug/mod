package com.example.examplemod.network;

import com.example.examplemod.client.cutscene.CinematicInputLock;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class CinematicInputLockS2CPacket {

    private final int durationTicks; // <= 0 means stop

    public CinematicInputLockS2CPacket(int durationTicks) {
        this.durationTicks = durationTicks;
    }

    public static void encode(CinematicInputLockS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.durationTicks);
    }

    public static CinematicInputLockS2CPacket decode(FriendlyByteBuf buf) {
        return new CinematicInputLockS2CPacket(buf.readInt());
    }

    public static void handle(CinematicInputLockS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (msg.durationTicks <= 0) {
                CinematicInputLock.stop();
            } else {
                CinematicInputLock.start(msg.durationTicks);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
