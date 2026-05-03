package com.example.examplemod.common.tick;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.chara.CharaAbsoluteMode;
import com.example.examplemod.common.chara.CharaDialogueHandler;
import com.example.examplemod.common.chara.CharaDialogueTrigger;
import com.example.examplemod.common.chara.CharaStyleHandler;
import com.example.examplemod.common.chara.presence.CharaPresenceArbiter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CharaRuntimeTicker {

    private CharaRuntimeTicker() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;
        if (!PlayerCharacterState.isChara(player)) return;

        CharaStyleHandler.tick(player);
        CharaAbsoluteMode.tick(player);
        CharaPresenceArbiter.tick(player);

        // Sensor: idle / movement classification feeds memory.
        if (player.getDeltaMovement().lengthSqr() > 0.0025) {
            CharaPresenceArbiter.noteMovementActive(player);
        } else if ((player.tickCount % 20) == 0) {
            CharaPresenceArbiter.noteIdle(player);
        }

        if ((player.tickCount % 80) == 0 && player.getHealth() <= Math.max(4.0F, player.getMaxHealth() * 0.20F)) {
            CharaDialogueHandler.trySpeak(player, CharaDialogueTrigger.LOW_HEALTH);
        }
        if ((player.tickCount % 600) == 0 && player.getRandom().nextFloat() < 0.16F) {
            CharaDialogueHandler.trySpeak(player, CharaDialogueTrigger.IDLE);
        }
        if ((player.tickCount % 1200) == 0 && player.serverLevel().isRaining()) {
            CharaDialogueHandler.trySpeak(player, CharaDialogueTrigger.WEATHER);
        }
        if ((player.tickCount % 1200) == 300 && !player.serverLevel().dimensionType().hasFixedTime()
                && player.serverLevel().isNight()) {
            CharaDialogueHandler.trySpeak(player, CharaDialogueTrigger.NIGHT);
        }
        if ((player.tickCount % 3600) == 900 && player.getRandom().nextFloat() < 0.12F) {
            CharaDialogueHandler.trySpeak(player, CharaDialogueTrigger.RARE_META);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        CharaPresenceArbiter.onWorldUnload();
    }
}
