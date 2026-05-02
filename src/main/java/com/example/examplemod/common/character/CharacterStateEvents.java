package com.example.examplemod.common.character;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.chara.CharaDialogueHandler;
import com.example.examplemod.common.chara.CharaDialogueTrigger;
import com.example.examplemod.common.chara.CharaStyleHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CharacterStateEvents {

    private CharacterStateEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onClone(PlayerEvent.Clone event) {
        if (!(event.getOriginal() instanceof ServerPlayer oldPlayer)) return;
        if (!(event.getEntity() instanceof ServerPlayer newPlayer)) return;

        PlayerCharacterState.copyFrom(oldPlayer, newPlayer);
        CharaStyleHandler.copyFrom(oldPlayer, newPlayer);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerCharacterState.reapplyCharacterStats(player);
        PlayerCharacterState.sync(player, true);
        CharaStyleHandler.sync(player, "");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerCharacterState.reapplyCharacterStats(player);
        PlayerCharacterState.sync(player, false);
        CharaStyleHandler.sync(player, "");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerCharacterState.reapplyCharacterStats(player);
        PlayerCharacterState.sync(player, false);
        CharaStyleHandler.sync(player, "");
        if (PlayerCharacterState.isChara(player)) {
            CharaDialogueHandler.trySpeak(player, CharaDialogueTrigger.DIMENSION_CHANGE);
        }
    }
}
