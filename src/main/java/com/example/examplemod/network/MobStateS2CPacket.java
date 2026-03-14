package com.example.examplemod.network;

import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.quality.MobQualityPreset;
import com.example.examplemod.mob.server.MobStateAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class MobStateS2CPacket {

    private final boolean mobActive;
    private final int percent;
    private final MobPowerMode mode;
    private final MobQualityPreset qualityPreset;

    public MobStateS2CPacket(boolean mobActive, int percent, MobPowerMode mode, MobQualityPreset qualityPreset) {
        this.mobActive = mobActive;
        this.percent = percent;
        this.mode = mode;
        this.qualityPreset = qualityPreset;
    }

    public static void encode(MobStateS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.mobActive);
        buf.writeVarInt(msg.percent);
        buf.writeEnum(msg.mode);
        buf.writeEnum(msg.qualityPreset);
    }

    public static MobStateS2CPacket decode(FriendlyByteBuf buf) {
        return new MobStateS2CPacket(
                buf.readBoolean(),
                buf.readVarInt(),
                buf.readEnum(MobPowerMode.class),
                buf.readEnum(MobQualityPreset.class)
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
                data.setQualityPreset(msg.qualityPreset);
                data.clearDirty();
            });
        });
        ctx.get().setPacketHandled(true);
    }
}