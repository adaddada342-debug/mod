package com.example.examplemod.mob.client.input;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.ability.MobAbilityType;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobCapabilities;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.entity.MobMacroChunkEntity;
import com.example.examplemod.mob.server.MobPsychicTuning;
import com.example.examplemod.network.MobAbilityInputC2SPacket;
import com.example.examplemod.network.ModNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class MobAbilityKeyTick {

    private static MobAbilityType selectedAbility = MobAbilityType.TERRAIN_UPLIFT;
    private static boolean chargingTerrainLift;
    private static int terrainChargeTicks;
    private static int lastChargeStage;

    private MobAbilityKeyTick() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            resetCharge();
            return;
        }

        IMobPlayerData mobData = minecraft.player.getCapability(MobCapabilities.MOB_PLAYER_DATA).resolve().orElse(null);

        if (MobClientKeyHandler.CYCLE_MOB_ABILITY_KEY != null) {
            while (MobClientKeyHandler.CYCLE_MOB_ABILITY_KEY.consumeClick()) {
                if (chargingTerrainLift) {
                    releaseChargedLift();
                }
                selectedAbility = selectedAbility.next();
                minecraft.player.displayClientMessage(buildSelectionMessage(mobData), true);
            }
        }

        if (selectedAbility == MobAbilityType.TERRAIN_UPLIFT && MobClientKeyHandler.ACTIVATE_MOB_ABILITY_KEY != null) {
            if (hasLocalHeldMacroChunk(minecraft)) {
                if (chargingTerrainLift) {
                    resetCharge();
                }
                while (MobClientKeyHandler.ACTIVATE_MOB_ABILITY_KEY.consumeClick()) {
                    ModNetworking.CHANNEL.sendToServer(new MobAbilityInputC2SPacket(selectedAbility, 0));
                }
                return;
            }

            handleTerrainCharge(minecraft, mobData);
            return;
        }

        if (chargingTerrainLift) {
            releaseChargedLift();
        }

        if (MobClientKeyHandler.ACTIVATE_MOB_ABILITY_KEY != null) {
            while (MobClientKeyHandler.ACTIVATE_MOB_ABILITY_KEY.consumeClick()) {
                if (mobData == null) {
                    minecraft.player.displayClientMessage(Component.literal(selectedAbility.getDisplayName()), true);
                }
                ModNetworking.CHANNEL.sendToServer(new MobAbilityInputC2SPacket(selectedAbility, 0));
            }
        }
    }

    public static MobAbilityType getSelectedAbility() {
        return selectedAbility;
    }

    public static boolean isChargingTerrainLift() {
        return chargingTerrainLift;
    }

    public static float getTerrainChargeProgress() {
        return Mth.clamp(terrainChargeTicks / (float) MobPsychicTuning.MAX_TERRAIN_CHARGE_TICKS, 0.0F, 1.0F);
    }

    public static int getTerrainChargeStage() {
        return lastChargeStage;
    }

    private static void handleTerrainCharge(Minecraft minecraft, IMobPlayerData data) {
        boolean keyDown = MobClientKeyHandler.ACTIVATE_MOB_ABILITY_KEY.isDown();
        if (keyDown) {
            if (!chargingTerrainLift) {
                chargingTerrainLift = true;
                terrainChargeTicks = 0;
                lastChargeStage = 0;
                if (minecraft.player != null && data != null && data.isMobActive()) {
                    minecraft.player.displayClientMessage(Component.literal("Hold to widen the lift. Release to tear terrain free."), true);
                }
            }

            terrainChargeTicks = Math.min(MobPsychicTuning.MAX_TERRAIN_CHARGE_TICKS, terrainChargeTicks + 1);
            int chargeStage = MobPsychicTuning.getChargeStage(terrainChargeTicks);
            if (chargeStage != lastChargeStage && minecraft.player != null) {
                minecraft.player.displayClientMessage(Component.literal(getChargeStageMessage(chargeStage)), true);
                lastChargeStage = chargeStage;
            }
            return;
        }

        if (chargingTerrainLift) {
            releaseChargedLift();
        }
    }

    private static boolean hasLocalHeldMacroChunk(Minecraft minecraft) {
        if (minecraft.player == null || minecraft.level == null) {
            return false;
        }

        return !minecraft.level.getEntitiesOfClass(
                MobMacroChunkEntity.class,
                minecraft.player.getBoundingBox().inflate(48.0D, 24.0D, 48.0D),
                entity -> minecraft.player.getUUID().equals(entity.getOwnerUuid()) && entity.isHeldState()
        ).isEmpty();
    }

    private static void releaseChargedLift() {
        if (!chargingTerrainLift) {
            return;
        }

        ModNetworking.CHANNEL.sendToServer(new MobAbilityInputC2SPacket(selectedAbility, terrainChargeTicks));
        resetCharge();
    }

    private static String getChargeStageMessage(int chargeStage) {
        return switch (chargeStage) {
            case 3 -> "Major lift pressure reached.";
            case 2 -> "Reality is starting to tear wide.";
            case 1 -> "The terrain is giving way.";
            default -> "Hold to charge the lift.";
        };
    }

    private static Component buildSelectionMessage(IMobPlayerData data) {
        StringBuilder builder = new StringBuilder(selectedAbility.getDisplayName());
        if (data == null || !data.isMobActive()) {
            builder.append(" - dormant until danger or strain raises your %.");
            return Component.literal(builder.toString());
        }

        int effectivePercent = data.getMode() == MobPowerMode.QUESTION ? 100 : data.getPercent();
        if (selectedAbility.isUnlockedAt(effectivePercent)) {
            builder.append(" - ").append(selectedAbility.getActionHint());
        } else {
            builder.append(" - unlocks at ").append(selectedAbility.getRequiredPercent()).append("%.");
        }
        return Component.literal(builder.toString());
    }

    private static void resetCharge() {
        chargingTerrainLift = false;
        terrainChargeTicks = 0;
        lastChargeStage = 0;
    }
}
