package com.example.examplemod.common.combat;

import com.example.examplemod.network.ModNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

public final class ImpactFlashRules {
    private ImpactFlashRules() {}

    // Tunables
    private static final float BIG_HIT_FLAT = 6.0f;
    private static final float BIG_HIT_PERCENT = 0.20f; // 20% of max HP
    private static final int MILESTONE_EVERY = 3;
    private static final int FLASH_TICKS = 1;

    public static void maybeSend(ServerPlayer attacker, LivingEntity target, float finalDamage, int comboCount) {
        // Decide triggers SERVER-SIDE (correct place)
        boolean kill = (target.getHealth() - finalDamage) <= 0.0f;

        boolean big = finalDamage >= BIG_HIT_FLAT
                || finalDamage >= (target.getMaxHealth() * BIG_HIT_PERCENT);

        boolean milestone = comboCount > 0 && (comboCount % MILESTONE_EVERY == 0);

        if (!(kill || big || milestone)) return;

        // Base strength: killing blow > big hit > milestone
        float baseStrength = kill ? 1.0f : (big ? 0.75f : 0.55f);

        ModNetworking.sendImpactFlash(attacker, baseStrength, FLASH_TICKS);
    }
}
