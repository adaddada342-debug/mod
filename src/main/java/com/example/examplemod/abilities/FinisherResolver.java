package com.example.examplemod.abilities;

import com.example.examplemod.events.RealKnifeKillTracker;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class FinisherResolver {

    private static final int CLEAVE_MIN_STREAK = 15;
    private static final int AERIAL_MIN_STREAK = 20;

    private FinisherResolver() {}

    /**
     * If the player's NEXT normal strike would kill the target, return EXECUTION.
     * Otherwise, use streak gates for other finisher variants.
     */
    public static FinisherType resolve(ServerPlayer player, LivingEntity target, int lv) {
        if (target == null || !target.isAlive()) return null;

        // 1) LETHAL CHECK (no HP bar needed)
        float nextStrike = estimateNextStrikeDamage(player, lv);

        // include absorption so bosses with absorption don't "fake" lethal
        float effectiveHp = target.getHealth() + target.getAbsorptionAmount();

        if (effectiveHp <= nextStrike) {
            return FinisherType.EXECUTION;
        }

        // 2) Other finishers stay gated by streak (so you don't get free AoE constantly)
        int streak = player.getPersistentData().getInt(RealKnifeKillTracker.TAG_STREAK);

        if (!player.onGround() && streak >= AERIAL_MIN_STREAK) {
            return FinisherType.AERIAL;
        }

        if (streak >= CLEAVE_MIN_STREAK) {
            return FinisherType.CLEAVE;
        }

        return null;
    }

    /**
     * Mirrors your RealKnifeItem#hurtEnemy extra damage logic:
     * base attack damage + lv scaling bonuses.
     *
     * This is a prediction, not a perfect combat simulator (crit/enchant/resistance etc.).
     * It's intentionally simple and consistent.
     */
    private static float estimateNextStrikeDamage(ServerPlayer player, int lv) {
        double base = player.getAttributeValue(Attributes.ATTACK_DAMAGE);

        float extra = 0.0f;
        if (lv > 0) {
            extra += lv;
            if (lv >= 10) extra += 5.0f;
            if (lv >= 15) extra += 8.0f;
        }

        return (float) base + extra;
    }
}
