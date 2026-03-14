package com.example.examplemod.common.combat;

import com.example.examplemod.Determinant;
import com.example.examplemod.abilities.AbilityStateKeys;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SpecialHellImmunityHandler {

    private SpecialHellImmunityHandler() {}

    @SubscribeEvent
    public static void onLivingAttack(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player.level().isClientSide) return;

        if (!player.getPersistentData().getBoolean(AbilityStateKeys.HELL_IMMUNE)) return;

        DamageSource src = event.getSource();

        // ✅ allow ONLY void damage
        if ("out_of_world".equals(src.getMsgId())) return;

        // ❌ cancel everything else
        event.setCanceled(true);
    }
}
