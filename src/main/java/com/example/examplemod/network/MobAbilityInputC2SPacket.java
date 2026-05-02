package com.example.examplemod.network;

import com.example.examplemod.mob.ability.MobAbilityType;
import com.example.examplemod.mob.server.ability.MobAbilityRouter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class MobAbilityInputC2SPacket {

    private final MobAbilityType abilityType;
    private final int chargeTicks;

    public MobAbilityInputC2SPacket(MobAbilityType abilityType, int chargeTicks) {
        this.abilityType = abilityType;
        this.chargeTicks = Math.max(0, chargeTicks);
    }

    public MobAbilityType getAbilityType() {
        return abilityType;
    }

    public int getChargeTicks() {
        return chargeTicks;
    }

    public static void encode(MobAbilityInputC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.abilityType.getId());
        buf.writeVarInt(msg.chargeTicks);
    }

    public static MobAbilityInputC2SPacket decode(FriendlyByteBuf buf) {
        return new MobAbilityInputC2SPacket(MobAbilityType.byId(buf.readVarInt()), buf.readVarInt());
    }

    public static void handle(MobAbilityInputC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) {
                return;
            }
            MobAbilityRouter.handleRequest(player, msg.getAbilityType(), msg.getChargeTicks());
        });
        context.setPacketHandled(true);
    }
}