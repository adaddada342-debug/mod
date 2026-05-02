package com.example.examplemod.mob.client.fx;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.cutscene.ClientLookLock;
import com.example.examplemod.client.cutscene.CutsceneManager;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobCapabilities;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.client.hud.MobPresenceOverlay;
import com.example.examplemod.mob.client.hud.MobTransformationOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class MobCameraEffects {

    private MobCameraEffects() {}

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        if (ClientLookLock.isEnabled() || CutsceneManager.isActive()) {
            return;
        }

        LazyOptional<IMobPlayerData> optional = minecraft.player.getCapability(MobCapabilities.MOB_PLAYER_DATA);
        if (!optional.isPresent()) {
            return;
        }

        optional.ifPresent(data -> applyCameraPressure(event, minecraft, data));
    }

    private static void applyCameraPressure(ViewportEvent.ComputeCameraAngles event, Minecraft minecraft, IMobPlayerData data) {
        float partialTick = (float) event.getPartialTick();
        if (!data.isMobActive() && MobCinematicEffects.getOverlayShock(partialTick) <= 0.01F) {
            return;
        }

        float pressure = data.getMode() == MobPowerMode.QUESTION
                ? 1.0F
                : data.getMode() == MobPowerMode.HUNDRED
                ? 0.92F
                : Mth.clamp((data.getPercent() - 4.0F) / 96.0F, 0.0F, 0.86F);
        pressure = Math.max(pressure, MobPresenceOverlay.getCurrentPressure(partialTick));

        float burst = MobTransformationOverlay.getHundredBurstStrength(partialTick);
        float questionLayer = MobTransformationOverlay.getQuestionLayerStrength(partialTick);
        float pulse = MobPresenceOverlay.getEventPulseStrength(partialTick);
        float cinematicShock = MobCinematicEffects.getOverlayShock(partialTick);
        float yawKick = MobCinematicEffects.getCameraYawKick(partialTick);
        float pitchKick = MobCinematicEffects.getCameraPitchKick(partialTick);
        float rollKick = MobCinematicEffects.getCameraRollKick(partialTick);
        if (pressure <= 0.03F && burst <= 0.01F && questionLayer <= 0.01F && pulse <= 0.01F && cinematicShock <= 0.01F
                && Math.abs(yawKick) <= 0.002F && Math.abs(pitchKick) <= 0.002F && Math.abs(rollKick) <= 0.002F) {
            return;
        }

        float time = minecraft.player.tickCount + partialTick;
        float strain = pressure * pressure;
        float yawOffset;
        float pitchOffset;
        float rollOffset;

        if (data.getMode() == MobPowerMode.QUESTION || questionLayer > 0.20F) {
            float phasePulse = MobCinematicEffects.getQuestionPhasePulse(partialTick);
            float phaseInstability = switch (MobCinematicEffects.getQuestionPhaseView()) {
                case EXTRACTION_SURGE -> 0.08F;
                case CATASTROPHIC_CONTROL -> 0.16F;
                case AFTERMATH -> 0.05F;
                case PRESSURE -> 0.03F;
                case NONE -> 0.0F;
            };
            yawOffset = Mth.sin(time * (0.045F + phaseInstability * 0.18F)) * (0.04F + (questionLayer * 0.08F) + (phasePulse * 0.06F))
                    + Mth.cos(time * 0.018F) * 0.03F;
            pitchOffset = Mth.cos((time * (0.033F + (phaseInstability * 0.08F))) + 1.2F) * (0.03F + (questionLayer * 0.05F))
                    + Mth.sin(time * 0.11F) * phaseInstability * 0.10F;
            rollOffset = Mth.sin(time * 0.017F) * (0.06F + (questionLayer * 0.14F) + (phasePulse * 0.10F))
                    + Mth.cos(time * 0.031F) * phaseInstability * 0.18F;
        } else {
            float hum = Mth.sin(time * (0.16F + (strain * 0.10F)));
            float surge = burst + (pulse * 0.45F) + (cinematicShock * 0.60F);
            yawOffset = hum * (0.02F + (strain * 0.10F)) + Mth.cos(time * 0.33F) * surge * 0.10F;
            pitchOffset = Mth.cos((time * (0.12F + (strain * 0.08F))) + 0.8F) * (0.02F + (strain * 0.08F))
                    + Mth.sin(time * 0.67F) * surge * 0.06F;
            rollOffset = Mth.sin((time * 0.09F) + 0.9F) * (0.01F + (strain * 0.05F))
                    + Mth.sin(time * 0.74F) * surge * 0.08F;
        }

        event.setYaw(event.getYaw() + yawOffset + yawKick);
        event.setPitch(event.getPitch() + pitchOffset + pitchKick);
        event.setRoll(rollOffset + rollKick);
    }
}