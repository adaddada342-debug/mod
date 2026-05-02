package com.example.examplemod.common.tick;

import com.example.examplemod.Determinant;
import com.example.examplemod.abilities.DeadCalmAbility;
import com.example.examplemod.abilities.SpecialHellAbility;
import com.example.examplemod.common.chara.CharaDialogueHandler;
import com.example.examplemod.common.chara.CharaDialogueTrigger;
import com.example.examplemod.common.character.PlayerCharacterState;
import com.example.examplemod.common.item.RealKnifeItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;


@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class RealKnifeAbilityTicker {

    private static final String TAG_CHARA_HOLDING_KNIFE = "det_chara_holding_knife_prev";

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (event.player.level().isClientSide) return; // server only
        if (!(event.player instanceof ServerPlayer player)) return;

        ServerLevel level = player.serverLevel();
        CompoundTag data = player.getPersistentData();

        boolean holdingKnife =
                player.getMainHandItem().getItem() instanceof RealKnifeItem
                        || player.getOffhandItem().getItem() instanceof RealKnifeItem;

        boolean isChara = PlayerCharacterState.isChara(player);
        if (!isChara) {
            data.putInt("real_knife_dash_ticks", 0);
            data.remove(TAG_CHARA_HOLDING_KNIFE);
            SpecialHellAbility.tick(level, player);
            DeadCalmAbility.forceStop(level, player);
            return;
        }

        boolean wasHoldingKnife = data.getBoolean(TAG_CHARA_HOLDING_KNIFE);
        if (holdingKnife != wasHoldingKnife) {
            data.putBoolean(TAG_CHARA_HOLDING_KNIFE, holdingKnife);
            CharaDialogueHandler.trySpeak(player,
                    holdingKnife ? CharaDialogueTrigger.REAL_KNIFE_HELD : CharaDialogueTrigger.REAL_KNIFE_STOWED);
        }

        // ===== DASH TICKS =====
        if (holdingKnife) {
            int dashTicks = data.getInt("real_knife_dash_ticks");
            if (dashTicks > 0) {
                double vx = data.getDouble("real_knife_dash_vx");
                double vy = data.getDouble("real_knife_dash_vy");
                double vz = data.getDouble("real_knife_dash_vz");

                player.setDeltaMovement(vx, vy, vz);
                player.hurtMarked = true;
                player.fallDistance = 0.0f;

                data.putInt("real_knife_dash_ticks", dashTicks - 1);
            }
        } else {
            data.putInt("real_knife_dash_ticks", 0);
        }

        // ===== SPECIAL HELL SEQUENCE TICK =====
        SpecialHellAbility.tick(level, player);

        // ===== DEAD CALM TICK =====
        DeadCalmAbility.tick(level, player);

    }
}
