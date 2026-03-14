package com.example.examplemod.network;

import com.example.examplemod.mob.ability.MobAbilityType;
import com.example.examplemod.mob.server.ability.MobAbilityRouter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class MobAbilityInputC2SPacket {

    private final MobAbilityType abilityType;

    public MobAbilityInputC2SPacket(MobAbilityType abilityType) {
        this.abilityType = abilityType;
    }

    public MobAbilityType getAbilityType() {
        return abilityType;
    }

    public static void encode(MobAbilityInputC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.abilityType.getId());
    }

    public static MobAbilityInputC2SPacket decode(FriendlyByteBuf buf) {
        return new MobAbilityInputC2SPacket(MobAbilityType.byId(buf.readVarInt()));
    }

    public static void handle(MobAbilityInputC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) {
                return;
            }
            MobAbilityRouter.handleRequest(player, msg.getAbilityType());
        });
        context.setPacketHandled(true);
    }
}
