package com.example.examplemod.common.tick;

import com.example.examplemod.Determinant;
import com.example.examplemod.abilities.DeadCalmAbility;
import com.example.examplemod.abilities.SpecialHellAbility;
import com.example.examplemod.common.item.RealKnifeItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;


@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class RealKnifeAbilityTicker {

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
