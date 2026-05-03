package com.example.examplemod.network;

import com.example.examplemod.common.chara.CharaExplosionService;
import com.example.examplemod.common.combat.DeathRefusalHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record CharaDevExplosionC2SPacket() {

    public static void encode(CharaDevExplosionC2SPacket msg, FriendlyByteBuf buf) {
    }

    public static CharaDevExplosionC2SPacket decode(FriendlyByteBuf buf) {
        return new CharaDevExplosionC2SPacket();
    }

    public static void handle(CharaDevExplosionC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) return;
            boolean allowed = player.hasPermissions(2)
                    || (player.getServer() != null && player.getServer().isSingleplayerOwner(player.getGameProfile()));
            if (!allowed) return;
            if (DeathRefusalHandler.isSequenceActive(player)) return;
            Vec3 center = player.position().add(0.0D, 1.5D, 0.0D);
            CharaExplosionService.fireDevVisualTest(player.serverLevel(), center);
        });
        context.setPacketHandled(true);
    }
}
