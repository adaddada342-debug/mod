package com.example.examplemod.mob.client.hud;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobCapabilities;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.quality.MobQualityPreset;
import com.example.examplemod.mob.server.MobPercentageSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MobPercentHudOverlay {

    private static final float BASE_LERP = 0.18F;
    private static final float FAST_LERP = 0.36F;
    private static final float SNAP_EPSILON = 0.05F;
    private static final int TOP_MARGIN = 18;

    private static boolean visible;
    private static boolean questionMode;
    private static boolean hundredMode;
    private static boolean initialized;
    private static int syncedPercent;
    private static int lastThreshold;
    private static int pulseTicksLeft;
    private static int pulseTotalTicks;
    private static MobPowerMode lastMode = MobPowerMode.NORMAL;
    private static MobQualityPreset qualityPreset = MobQualityPreset.MEDIUM;

    private static float previousDisplayPercent;
    private static float displayPercent;

    private MobPercentHudOverlay() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            reset();
            return;
        }

        if (pulseTicksLeft > 0) {
            pulseTicksLeft--;
        }

        previousDisplayPercent = displayPercent;

        LazyOptional<IMobPlayerData> optional = mc.player.getCapability(MobCapabilities.MOB_PLAYER_DATA);
        if (!optional.isPresent()) {
            reset();
            return;
        }

        optional.ifPresent(MobPercentHudOverlay::updateState);
    }

    public static void render(GuiGraphics guiGraphics, float partialTick, int screenWidth) {
        if (!visible) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }

        String text = questionMode ? "???%" : Math.max(0, Math.round(Mth.lerp(partialTick, previousDisplayPercent, displayPercent))) + "%";
        float pulse = getPulseStrength(partialTick);
        float eventPulse = MobPresenceOverlay.getEventPulseStrength(partialTick);
        float hundredBurst = MobTransformationOverlay.getHundredBurstStrength(partialTick);
        float questionLayer = MobTransformationOverlay.getQuestionLayerStrength(partialTick);
        float overlayScale = qualityPreset.profile().scaleOverlay(1.0F);

        float emphasis = Mth.clamp((pulse * 0.55F) + (eventPulse * 0.35F) + (hundredBurst * 0.70F) + (questionLayer * 0.40F), 0.0F, 1.0F);
        float scale = getBaseScale() * (0.94F + ((overlayScale - 1.0F) * 0.18F)) * (1.0F + (emphasis * 0.08F));
        int textWidth = mc.font.width(text);
        int bandWidth = Math.max(92, Mth.ceil((textWidth * scale) + 48.0F));
        int bandHeight = questionMode ? 24 : 22;
        int bandX = (screenWidth - bandWidth) / 2;
        int bandY = TOP_MARGIN + (questionMode ? 8 : 4);

        guiGraphics.fill(bandX, bandY, bandX + bandWidth, bandY + bandHeight, argb(getBandAlpha(emphasis), getBandColor()));
        int sideInset = 10;
        int lineWidth = Math.max(10, (bandWidth - Mth.ceil(textWidth * scale) - 24) / 2);
        int lineY = bandY + (bandHeight / 2);
        int lineAlpha = getLineAlpha(emphasis);
        if (lineWidth > 6) {
            guiGraphics.fill(bandX + sideInset, lineY - 1, bandX + sideInset + lineWidth, lineY + 1, argb(lineAlpha, getLineColor()));
            guiGraphics.fill(bandX + bandWidth - sideInset - lineWidth, lineY - 1, bandX + bandWidth - sideInset, lineY + 1, argb(lineAlpha, getLineColor()));
        }

        float x = ((screenWidth - (textWidth * scale)) * 0.5F) / scale;
        float y = (questionMode ? 12.5F : 11.0F);
        int tick = mc.player.tickCount;
        float jitterX = getXJitter(tick, emphasis);
        float jitterY = getYJitter(tick, emphasis);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().scale(scale, scale, 1.0F);
        guiGraphics.drawString(mc.font, text, (int) (x + jitterX) + 1, (int) (y + jitterY) + 1, argb(getShadowAlpha(emphasis), 0x000000), false);
        guiGraphics.drawString(mc.font, text, (int) (x + jitterX), (int) (y + jitterY), getTextColor(), false);
        guiGraphics.pose().popPose();
    }

    private static void updateState(IMobPlayerData data) {
        visible = data.isMobActive();
        questionMode = data.getMode() == MobPowerMode.QUESTION;
        hundredMode = data.getMode() == MobPowerMode.HUNDRED;
        qualityPreset = data.getQualityPreset();

        if (!visible) {
            initialized = false;
            pulseTicksLeft = 0;
            pulseTotalTicks = 0;
            lastMode = MobPowerMode.NORMAL;
            return;
        }

        syncedPercent = data.getPercent();
        int threshold = MobPercentageSystem.getThresholdFloor(data.getPercent(), data.getMode());
        if (!initialized) {
            displayPercent = data.getPercent();
            previousDisplayPercent = displayPercent;
            initialized = true;
            lastThreshold = threshold;
            lastMode = data.getMode();
            return;
        }

        if (threshold != lastThreshold || data.getMode() != lastMode) {
            startPulse(data.getMode() == MobPowerMode.QUESTION ? 18 : data.getMode() == MobPowerMode.HUNDRED ? 14 : threshold >= 80 ? 12 : 9);
            lastThreshold = threshold;
            lastMode = data.getMode();
        }

        if (questionMode) {
            return;
        }

        float target = data.getPercent();
        float delta = Math.abs(target - displayPercent);
        float lerp = delta >= 15.0F ? FAST_LERP : BASE_LERP;
        displayPercent = Mth.lerp(lerp, displayPercent, target);
        if (Math.abs(target - displayPercent) <= SNAP_EPSILON) {
            displayPercent = target;
        }
    }

    private static float getBaseScale() {
        if (questionMode) {
            return 2.72F;
        }
        if (hundredMode) {
            return 2.58F;
        }
        if (syncedPercent >= 80) {
            return 2.36F;
        }
        if (syncedPercent >= 40) {
            return 2.18F;
        }
        return 2.04F;
    }

    private static int getTextColor() {
        if (questionMode) {
            return 0xFFE8EEF9;
        }
        if (hundredMode) {
            return 0xFFF7FAFF;
        }
        if (syncedPercent >= 80) {
            return 0xFFE6F0FF;
        }
        if (syncedPercent >= 40) {
            return 0xFFF0F5FF;
        }
        return 0xFFF4F7FF;
    }

    private static int getBandColor() {
        if (questionMode) {
            return 0x00070C13;
        }
        if (hundredMode) {
            return 0x00152131;
        }
        if (syncedPercent >= 60) {
            return 0x00101926;
        }
        return 0x000A1119;
    }

    private static int getLineColor() {
        if (questionMode) {
            return 0x002E394A;
        }
        if (hundredMode) {
            return 0x00D9ECFF;
        }
        if (syncedPercent >= 80) {
            return 0x00BFD8F7;
        }
        return 0x00879CB7;
    }

    private static int getBandAlpha(float emphasis) {
        float scaled = qualityPreset.profile().scaleOverlay(questionMode ? 0.72F : hundredMode ? 0.60F : 0.42F);
        return Mth.clamp((int) ((scaled * 40.0F) + (emphasis * 22.0F)), 18, questionMode ? 92 : 74);
    }

    private static int getLineAlpha(float emphasis) {
        float scaled = qualityPreset.profile().scaleOverlay(questionMode ? 0.55F : hundredMode ? 0.68F : 0.40F);
        return Mth.clamp((int) ((scaled * 42.0F) + (emphasis * 26.0F)), 18, hundredMode ? 110 : 82);
    }

    private static int getShadowAlpha(float emphasis) {
        return Mth.clamp(110 + Mth.floor(emphasis * 64.0F), 110, 190);
    }

    private static float getPulseStrength(float partialTick) {
        if (pulseTicksLeft <= 0 || pulseTotalTicks <= 0) {
            return 0.0F;
        }
        return Mth.clamp((pulseTicksLeft - partialTick) / Math.max(1.0F, pulseTotalTicks), 0.0F, 1.0F);
    }

    private static float getXJitter(int tick, float emphasis) {
        if (questionMode) {
            return Mth.sin((tick * 0.08F) + 0.4F) * 0.40F * (0.35F + emphasis);
        }
        if (hundredMode) {
            return Mth.sin((tick * 0.72F) + 0.9F) * (0.35F + (emphasis * 0.65F));
        }
        if (syncedPercent >= 80) {
            return Mth.sin((tick * 0.38F) + 0.6F) * (0.12F + (emphasis * 0.25F));
        }
        return 0.0F;
    }

    private static float getYJitter(int tick, float emphasis) {
        if (questionMode) {
            return Mth.cos((tick * 0.07F) + 0.8F) * 0.25F * (0.35F + emphasis);
        }
        if (hundredMode) {
            return Mth.cos((tick * 0.66F) + 1.1F) * (0.22F + (emphasis * 0.40F));
        }
        return 0.0F;
    }

    private static void startPulse(int durationTicks) {
        pulseTotalTicks = Math.max(1, durationTicks);
        pulseTicksLeft = pulseTotalTicks;
    }

    private static int argb(int alpha, int rgb) {
        return (Mth.clamp(alpha, 0, 255) << 24) | (rgb & 0x00FFFFFF);
    }

    private static void reset() {
        visible = false;
        questionMode = false;
        hundredMode = false;
        initialized = false;
        syncedPercent = 0;
        lastThreshold = 0;
        pulseTicksLeft = 0;
        pulseTotalTicks = 0;
        qualityPreset = MobQualityPreset.MEDIUM;
        lastMode = MobPowerMode.NORMAL;
        previousDisplayPercent = 0.0F;
        displayPercent = 0.0F;
    }
}