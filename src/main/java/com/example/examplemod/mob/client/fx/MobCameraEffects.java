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
        if (!data.isMobActive()) {
            return;
        }

        float pressure = data.getMode() == MobPowerMode.QUESTION
                ? 1.0F
                : data.getMode() == MobPowerMode.HUNDRED
                ? 0.92F
                : Mth.clamp((data.getPercent() - 4.0F) / 96.0F, 0.0F, 0.86F);
        pressure = Math.max(pressure, MobPresenceOverlay.getCurrentPressure(0.0F));

        float burst = MobTransformationOverlay.getHundredBurstStrength(0.0F);
        float questionLayer = MobTransformationOverlay.getQuestionLayerStrength(0.0F);
        float pulse = MobPresenceOverlay.getEventPulseStrength(0.0F);
        if (pressure <= 0.03F && burst <= 0.01F && questionLayer <= 0.01F && pulse <= 0.01F) {
            return;
        }

        float time = minecraft.player.tickCount + 0.5F;
        float strain = pressure * pressure;
        float yawOffset;
        float pitchOffset;
        float rollOffset;

        if (data.getMode() == MobPowerMode.QUESTION || questionLayer > 0.20F) {
            yawOffset = Mth.sin(time * 0.045F) * (0.04F + (questionLayer * 0.08F))
                    + Mth.cos(time * 0.018F) * 0.03F;
            pitchOffset = Mth.cos((time * 0.033F) + 1.2F) * (0.03F + (questionLayer * 0.05F));
            rollOffset = Mth.sin(time * 0.017F) * (0.06F + (questionLayer * 0.14F));
        } else {
            float hum = Mth.sin(time * (0.16F + (strain * 0.10F)));
            float surge = burst + (pulse * 0.45F);
            yawOffset = hum * (0.02F + (strain * 0.10F)) + Mth.cos(time * 0.33F) * surge * 0.10F;
            pitchOffset = Mth.cos((time * (0.12F + (strain * 0.08F))) + 0.8F) * (0.02F + (strain * 0.08F))
                    + Mth.sin(time * 0.67F) * surge * 0.06F;
            rollOffset = Mth.sin((time * 0.09F) + 0.9F) * (0.01F + (strain * 0.05F))
                    + Mth.sin(time * 0.74F) * surge * 0.08F;
        }

        event.setYaw(event.getYaw() + yawOffset);
        event.setPitch(event.getPitch() + pitchOffset);
        event.setRoll(rollOffset);
    }
}
