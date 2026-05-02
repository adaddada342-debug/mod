package com.example.examplemod.network;

import com.example.examplemod.common.character.DeterminantCharacter;
import com.example.examplemod.common.character.PlayerCharacterState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record CharacterSelectC2SPacket(String characterId) {

    public static void encode(CharacterSelectC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.characterId == null ? "" : msg.characterId, 32);
    }

    public static CharacterSelectC2SPacket decode(FriendlyByteBuf buf) {
        return new CharacterSelectC2SPacket(buf.readUtf(32));
    }

    public static void handle(CharacterSelectC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) return;

            DeterminantCharacter requested = DeterminantCharacter.byId(msg.characterId);
            if (requested != DeterminantCharacter.CHARA || !requested.isEnabled()) {
                player.displayClientMessage(Component.literal("That answer is not ready."), true);
                PlayerCharacterState.sync(player, !PlayerCharacterState.hasSelected(player));
                return;
            }

            PlayerCharacterState.setSelected(player, requested);
            PlayerCharacterState.applySelectionEffects(player);
        });
        context.setPacketHandled(true);
    }
}
