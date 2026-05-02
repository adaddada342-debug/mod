package com.example.examplemod.mob.client.hud;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobCapabilities;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.client.fx.MobCinematicEffects;
import com.example.examplemod.mob.client.input.MobAbilityKeyTick;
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
        float cinematicShock = MobCinematicEffects.getHudShock(partialTick);
        float overlayScale = qualityPreset.profile().scaleOverlay(1.0F);

        float emphasis = Mth.clamp((pulse * 0.55F) + (eventPulse * 0.35F) + (hundredBurst * 0.70F) + (questionLayer * 0.40F) + (cinematicShock * 0.55F), 0.0F, 1.0F);
        float scale = getBaseScale() * (0.94F + ((overlayScale - 1.0F) * 0.18F)) * (1.0F + (emphasis * 0.08F));
        int textWidth = mc.font.width(text);
        String bracketLabel = getBracketLabel();
        int bracketWidth = mc.font.width(bracketLabel);
        int bandWidth = Math.max(108, Mth.ceil((textWidth * scale) + 56.0F));
        int bandHeight = questionMode ? 28 : 26;
        int bandX = (screenWidth - bandWidth) / 2;
        int bandY = TOP_MARGIN + (questionMode ? 8 : 4);

        guiGraphics.fill(bandX, bandY, bandX + bandWidth, bandY + bandHeight, argb(getBandAlpha(emphasis), getBandColor()));
        int sideInset = 10;
        int lineWidth = Math.max(10, (bandWidth - Mth.ceil(textWidth * scale) - 24) / 2);
        int lineY = bandY + (bandHeight / 2) - 2;
        int lineAlpha = getLineAlpha(emphasis);
        if (lineWidth > 6) {
            guiGraphics.fill(bandX + sideInset, lineY - 1, bandX + sideInset + lineWidth, lineY + 1, argb(lineAlpha, getLineColor()));
            guiGraphics.fill(bandX + bandWidth - sideInset - lineWidth, lineY - 1, bandX + bandWidth - sideInset, lineY + 1, argb(lineAlpha, getLineColor()));
        }

        float x = ((screenWidth - (textWidth * scale)) * 0.5F) / scale;
        float y = (questionMode ? 11.5F : 10.0F);
        int tick = mc.player.tickCount;
        float jitterX = getXJitter(tick, emphasis);
        float jitterY = getYJitter(tick, emphasis);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().scale(scale, scale, 1.0F);
        guiGraphics.drawString(mc.font, text, (int) (x + jitterX) + 1, (int) (y + jitterY) + 1, argb(getShadowAlpha(emphasis), 0x000000), false);
        guiGraphics.drawString(mc.font, text, (int) (x + jitterX), (int) (y + jitterY), getTextColor(), false);
        guiGraphics.pose().popPose();

        int bracketColor = argb(Mth.clamp(128 + Mth.floor(emphasis * 60.0F), 120, 220), getBracketColor());
        guiGraphics.drawString(mc.font, bracketLabel, bandX + ((bandWidth - bracketWidth) / 2), bandY + bandHeight - 9, bracketColor, false);

        if (!questionMode) {
            int markerWidth = Math.max(40, bandWidth - 28);
            int markerX = bandX + ((bandWidth - markerWidth) / 2);
            int markerY = bandY + bandHeight - 3;
            guiGraphics.fill(markerX, markerY, markerX + markerWidth, markerY + 1, argb(70, 0x304153));
            int filled = Mth.clamp(Math.round(markerWidth * (syncedPercent / 100.0F)), 0, markerWidth);
            if (filled > 0) {
                guiGraphics.fill(markerX, markerY, markerX + filled, markerY + 1, argb(180, getBracketColor()));
            }
        }

        renderChargeReadout(guiGraphics, mc, bandX, bandY, bandWidth, bandHeight, emphasis);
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
            startPulse(data.getMode() == MobPowerMode.QUESTION ? 18 : data.getMode() == MobPowerMode.HUNDRED ? 14 : threshold >= 80 ? 12 : threshold >= 60 ? 10 : threshold >= 40 ? 8 : 6);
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

    private static void renderChargeReadout(GuiGraphics guiGraphics,
                                            Minecraft mc,
                                            int bandX,
                                            int bandY,
                                            int bandWidth,
                                            int bandHeight,
                                            float emphasis) {
        if (!MobAbilityKeyTick.isChargingTerrainLift()) {
            return;
        }

        float progress = MobAbilityKeyTick.getTerrainChargeProgress();
        int stage = MobAbilityKeyTick.getTerrainChargeStage();
        String label = getChargeLabel(stage);
        int labelWidth = mc.font.width(label);
        int readoutWidth = Math.max(108, labelWidth + 20);
        int readoutX = bandX + ((bandWidth - readoutWidth) / 2);
        int readoutY = bandY + bandHeight + 4;
        int alpha = Mth.clamp(70 + Mth.floor((qualityPreset.profile().scaleOverlay(0.55F) * 26.0F) + (emphasis * 18.0F)), 44, 116);
        int barWidth = Math.max(44, readoutWidth - 16);
        int fillWidth = Mth.clamp(Math.round(barWidth * progress), 0, barWidth);

        guiGraphics.fill(readoutX, readoutY, readoutX + readoutWidth, readoutY + 14, argb(alpha, questionMode ? 0x000B121A : 0x000D1620));
        guiGraphics.drawString(mc.font, label, readoutX + ((readoutWidth - labelWidth) / 2), readoutY + 3, argb(210, questionMode ? 0xDCE7F8 : 0xD8E8FF), false);

        int barX = readoutX + 8;
        int barY = readoutY + 12;
        guiGraphics.fill(barX, barY, barX + barWidth, barY + 2, argb(76, 0x243547));
        if (fillWidth > 0) {
            guiGraphics.fill(barX, barY, barX + fillWidth, barY + 2, argb(178, stage >= 3 ? 0xEAF3FF : stage == 2 ? 0xB7D9FF : 0x84B8EE));
        }
    }

    private static String getChargeLabel(int stage) {
        return switch (stage) {
            case 3 -> "MAJOR LANDMASS TEAR";
            case 2 -> "WIDE EXTRACTION PRESSURE";
            case 1 -> "TERRAIN FRACTURE BUILDING";
            default -> "LIFT PRESSURE BUILDING";
        };
    }

    private static String getBracketLabel() {
        if (questionMode) {
            return "REALITY OVERRIDDEN";
        }
        if (hundredMode) {
            return "100% RELEASE";
        }
        if (syncedPercent >= 80) {
            return "BREAKING POINT";
        }
        if (syncedPercent >= 60) {
            return "FIELD SURGE";
        }
        if (syncedPercent >= 40) {
            return "PRESSURE BUILD";
        }
        if (syncedPercent >= 20) {
            return "RISING STRAIN";
        }
        return "DORMANT STATIC";
    }

    private static int getBracketColor() {
        if (questionMode) {
            return 0xDCE7F8;
        }
        if (hundredMode) {
            return 0xEAF3FF;
        }
        if (syncedPercent >= 80) {
            return 0xDDEBFF;
        }
        if (syncedPercent >= 60) {
            return 0xC6DBFA;
        }
        if (syncedPercent >= 40) {
            return 0xB6CAE5;
        }
        if (syncedPercent >= 20) {
            return 0xA4B6CC;
        }
        return 0x8796AB;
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
        if (syncedPercent >= 80) {
            return 0x00101926;
        }
        if (syncedPercent >= 40) {
            return 0x000E1721;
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
        return Mth.clamp((int) ((scaled * 40.0F) + (emphasis * 24.0F)), 18, questionMode ? 92 : 78);
    }

    private static int getLineAlpha(float emphasis) {
        float scaled = qualityPreset.profile().scaleOverlay(questionMode ? 0.55F : hundredMode ? 0.68F : 0.40F);
        return Mth.clamp((int) ((scaled * 42.0F) + (emphasis * 28.0F)), 18, hundredMode ? 110 : 86);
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