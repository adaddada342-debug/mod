package com.example.examplemod.mob.server.ability;

import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.server.macro.MobMacroChunkController;
import net.minecraft.server.level.ServerPlayer;

public final class MobTerrainUpliftAbility {

    private MobTerrainUpliftAbility() {}

    public static boolean execute(ServerPlayer player, IMobPlayerData data, MobAbilityRouter.OwnerState state, int chargeTicks) {
        MobMacroChunkController.ActivationResult result = MobMacroChunkController.activate(player, data, chargeTicks);
        state.setActionFeedback(result.message());
        return result.success();
    }

    public static boolean hasHeldMass(ServerPlayer player) {
        return MobMacroChunkController.hasHeldChunk(player);
    }

    public static int getCooldownTicks(IMobPlayerData data, boolean launchingHeldMass) {
        int percent = MobAbilityRouter.getEffectivePercent(data);
        if (launchingHeldMass) {
            if (percent >= 100) {
                return 8;
            }
            if (percent >= 60) {
                return 10;
            }
            return 12;
        }

        if (percent >= 100) {
            return 12;
        }
        if (percent >= 80) {
            return 16;
        }
        if (percent >= 60) {
            return 20;
        }
        if (percent >= 40) {
            return 24;
        }
        if (percent >= 20) {
            return 28;
        }
        return 34;
    }
}