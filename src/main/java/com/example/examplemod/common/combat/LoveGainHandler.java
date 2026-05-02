package com.example.examplemod.common.combat;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.chara.CharaDialogueHandler;
import com.example.examplemod.common.chara.CharaDialogueTrigger;
import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class LoveGainHandler {

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) return;

        // Who killed this entity?
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            if (!PlayerCharacterState.isChara(player)) return;
            // Don’t award XP for suicide / killing yourself
            if (event.getEntity() == player) return;

            // 1 XP per kill. You can make this depend on mob type later.
            int before = PlayerLVHandler.getLV(player);
            PlayerLVHandler.addKillXP(player, 1);
            int after = PlayerLVHandler.getLV(player);
            if (after > before) {
                CharaDialogueHandler.trySpeak(player, CharaDialogueTrigger.LV_GAIN,
                        after == 5 || after == 10 || after == 15 || after == 20);
            }
            ModNetworking.sendCharacterState(player, false);
        }
    }
}
