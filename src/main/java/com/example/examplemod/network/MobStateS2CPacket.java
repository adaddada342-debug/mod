package com.example.examplemod.network;

import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.server.MobStateAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class MobStateS2CPacket {

    private final boolean mobActive;
    private final int percent;
    private final MobPowerMode mode;

    public MobStateS2CPacket(boolean mobActive, int percent, MobPowerMode mode) {
        this.mobActive = mobActive;
        this.percent = percent;
        this.mode = mode;
    }

    public static void encode(MobStateS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.mobActive);
        buf.writeVarInt(msg.percent);
        buf.writeEnum(msg.mode);
    }

    public static MobStateS2CPacket decode(FriendlyByteBuf buf) {
        return new MobStateS2CPacket(
                buf.readBoolean(),
                buf.readVarInt(),
                buf.readEnum(MobPowerMode.class)
        );
    }

    public static void handle(MobStateS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) {
                return;
            }

            MobStateAccess.get(mc.player).ifPresent(data -> {
                data.setMobActive(msg.mobActive);
                data.setPercent(msg.percent);
                data.setMode(msg.mode);
                data.clearDirty();
            });
        });
        ctx.get().setPacketHandled(true);
    }
}
