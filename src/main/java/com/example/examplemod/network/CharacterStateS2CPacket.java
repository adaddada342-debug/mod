package com.example.examplemod.network;

import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.chara.CharaAbsoluteMode;
import com.example.examplemod.common.chara.CharaStyleHandler;
import com.example.examplemod.common.combat.DeathRefusalHandler;
import com.example.examplemod.common.combat.PlayerLVHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record CharacterStateS2CPacket(String characterId, boolean hasSelected, boolean openSelect,
                                      int love, int xp, int determination, boolean deathRefusalUsed,
                                      int absoluteTicks) {

    public CharacterStateS2CPacket(ServerPlayer player, boolean openSelect) {
        this(
                PlayerCharacterState.getSelected(player).id(),
                PlayerCharacterState.hasSelected(player),
                openSelect,
                PlayerLVHandler.getLV(player),
                PlayerLVHandler.getXP(player),
                CharaStyleHandler.getStyle(player),
                DeathRefusalHandler.hasUsed(player),
                CharaAbsoluteMode.getTicks(player)
        );
    }

    public static void encode(CharacterStateS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.characterId == null ? "none" : msg.characterId, 32);
        buf.writeBoolean(msg.hasSelected);
        buf.writeBoolean(msg.openSelect);
        buf.writeVarInt(msg.love);
        buf.writeVarInt(msg.xp);
        buf.writeVarInt(msg.determination);
        buf.writeBoolean(msg.deathRefusalUsed);
        buf.writeVarInt(Math.max(0, msg.absoluteTicks));
    }

    public static CharacterStateS2CPacket decode(FriendlyByteBuf buf) {
        return new CharacterStateS2CPacket(
                buf.readUtf(32),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readVarInt()
        );
    }

    public static void handle(CharacterStateS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> ClientPacketBridge.dispatch("handleCharacterState", msg));
        context.setPacketHandled(true);
    }
}
