package com.example.examplemod.network;

import com.example.examplemod.common.chara.CharaExplosionService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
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
            Vec3 eye = player.getEyePosition();
            Vec3 end = eye.add(player.getLookAngle().scale(18.0D));
            HitResult hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            Vec3 center = hit.getType() == HitResult.Type.MISS ? eye.add(player.getLookAngle().scale(16.0D)) : hit.getLocation();
            CharaExplosionService.fireGenericTest(player.serverLevel(), player, center, 128.0f);
        });
        context.setPacketHandled(true);
    }
}
