package com.example.examplemod.mob.client.hud;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.gui.ClientScreenOverlayGuard;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobCapabilities;
import com.example.examplemod.mob.capability.MobPowerMode;
import com.example.examplemod.mob.client.fx.MobCinematicEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MobPresenceOverlay {

    private static boolean active;
    private static boolean questionMode;
    private static boolean hundredMode;
    private static boolean initialized;
    private static int lastPercent;
    private static int pulseTicksLeft;
    private static int pulseTotalTicks;
    private static float previousPressure;
    private static float pressure;

    private MobPresenceOverlay() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            reset();
            return;
        }

        if (pulseTicksLeft > 0) {
            pulseTicksLeft--;
        }

        previousPressure = pressure;
        LazyOptional<IMobPlayerData> optional = minecraft.player.getCapability(MobCapabilities.MOB_PLAYER_DATA);
        if (!optional.isPresent()) {
            reset();
            return;
        }

        optional.ifPresent(MobPresenceOverlay::updateState);
    }

    public static float getCurrentPressure(float partialTick) {
        if (!active) {
            return 0.0F;
        }
        return Mth.lerp(partialTick, previousPressure, pressure);
    }

    public static float getEventPulseStrength(float partialTick) {
        if (pulseTicksLeft <= 0 || pulseTotalTicks <= 0) {
            return 0.0F;
        }
        return Mth.clamp((pulseTicksLeft - partialTick) / Math.max(1.0F, pulseTotalTicks), 0.0F, 1.0F);
    }

    public static void render(GuiGraphics guiGraphics, float partialTick, int screenWidth, int screenHeight) {
        if (ClientScreenOverlayGuard.suppressScreenOverlays()) {
            return;
        }
        if (!active) {
            return;
        }

        float strength = getCurrentPressure(partialTick);
        float cinematicShock = MobCinematicEffects.getOverlayShock(partialTick);
        if (strength <= 0.02F && cinematicShock <= 0.01F) {
            return;
        }

        float pulse = getEventPulseStrength(partialTick);
        float motionPulse = 0.5F + (0.5F * Mth.sin((Minecraft.getInstance().player == null ? 0.0F : Minecraft.getInstance().player.tickCount) * (questionMode ? 0.08F : 0.14F)));
        float phasePulse = MobCinematicEffects.getQuestionPhasePulse(partialTick);
        float composite = Mth.clamp(strength + (pulse * 0.35F) + (cinematicShock * 0.28F), 0.0F, 1.0F);

        int edgeSize = Mth.clamp((int) (Math.min(screenWidth, screenHeight) * (0.06F + (composite * 0.07F) + (cinematicShock * 0.03F))), 18, 102);
        int edgeAlpha = getEdgeAlpha(composite, pulse, motionPulse, cinematicShock);
        int bandAlpha = getBandAlpha(composite, pulse, phasePulse, cinematicShock);
        int edgeColor = (edgeAlpha << 24) | getEdgeTint();

        guiGraphics.fill(0, 0, screenWidth, edgeSize, edgeColor);
        guiGraphics.fill(0, screenHeight - edgeSize, screenWidth, screenHeight, edgeColor);
        guiGraphics.fill(0, 0, edgeSize, screenHeight, edgeColor);
        guiGraphics.fill(screenWidth - edgeSize, 0, screenWidth, screenHeight, edgeColor);

        int centerAlpha = getCenterAlpha(composite, pulse, cinematicShock);
        if (centerAlpha > 0) {
            int centerHeight = Math.max(10, screenHeight / 9);
            int centerTop = (screenHeight - centerHeight) / 2;
            guiGraphics.fill(0, centerTop, screenWidth, centerTop + centerHeight, (centerAlpha << 24) | getCenterTint());
        }

        Minecraft minecraft = Minecraft.getInstance();
        int tick = minecraft.player == null ? 0 : minecraft.player.tickCount;
        int bandCount = questionMode ? 4 + Mth.floor(phasePulse * 3.0F) : (hundredMode ? 6 : 2 + Mth.floor(composite * 4.0F));
        for (int i = 0; i < bandCount; i++) {
            int height = questionMode ? 5 + (i % 2) * 2 : 3 + (i % 3) * 2;
            int speed = questionMode ? 2 : hundredMode ? 7 : 4;
            int offset = Math.floorMod((tick * speed) + (i * 37), screenHeight + 30) - 15;
            int color = (Math.max(2, bandAlpha - (i * 2)) << 24) | getBandTint();
            guiGraphics.fill(0, offset, screenWidth, Math.min(screenHeight, offset + height), color);
        }

        int seamAlpha = Mth.clamp((int) ((4.0F + (cinematicShock * 18.0F) + (phasePulse * 10.0F)) * (questionMode ? 1.4F : hundredMode ? 1.2F : 1.0F)), 0, 52);
        if (seamAlpha > 0) {
            int seamX = screenWidth / 2;
            guiGraphics.fill(seamX - 1, 0, seamX + 1, screenHeight, (seamAlpha << 24) | (questionMode ? 0x00121A27 : 0x000F1A24));
        }

        if (pulse > 0.02F || hundredMode || cinematicShock > 0.04F) {
            int pulseAlpha = Mth.clamp((int) ((pulse * 42.0F) + (hundredMode ? 12.0F : 0.0F) + (cinematicShock * 22.0F)), 0, 72);
            int lineY = screenHeight / 2;
            guiGraphics.fill(0, lineY - 1, screenWidth, lineY + 1, (pulseAlpha << 24) | 0x00D9E5FF);
        }
    }

    private static void updateState(IMobPlayerData data) {
        MobPowerMode mode = data.getMode();
        boolean nextQuestionMode = mode == MobPowerMode.QUESTION;
        boolean nextHundredMode = mode == MobPowerMode.HUNDRED;
        int rawPercent = data.getPercent();
        float target = getTargetPressure(data);
        boolean nextActive = data.isMobActive() && target > 0.01F;

        if (!nextActive) {
            reset();
            return;
        }

        if (!initialized) {
            active = true;
            questionMode = nextQuestionMode;
            hundredMode = nextHundredMode;
            initialized = true;
            lastPercent = rawPercent;
            pressure = target;
            previousPressure = target;
            return;
        }

        int oldBracket = getBracketFloor(lastPercent);
        int newBracket = getBracketFloor(rawPercent);
        if (!questionMode && nextQuestionMode) {
            startPulse(18);
        } else if (!hundredMode && nextHundredMode) {
            startPulse(14);
        } else if (!nextQuestionMode && oldBracket != newBracket) {
            startPulse(newBracket >= 80 ? 12 : newBracket >= 60 ? 10 : newBracket >= 40 ? 8 : 6);
        }

        active = true;
        questionMode = nextQuestionMode;
        hundredMode = nextHundredMode;
        lastPercent = rawPercent;

        float delta = Math.abs(target - pressure);
        float lerp = questionMode ? 0.10F : (delta >= 0.20F ? 0.16F : 0.10F);
        pressure = Mth.lerp(lerp, pressure, target);
        if (Math.abs(target - pressure) <= 0.01F) {
            pressure = target;
        }
    }

    private static int getBracketFloor(int percent) {
        if (percent >= 80) {
            return 80;
        }
        if (percent >= 60) {
            return 60;
        }
        if (percent >= 40) {
            return 40;
        }
        if (percent >= 20) {
            return 20;
        }
        return 0;
    }

    private static void startPulse(int durationTicks) {
        pulseTotalTicks = Math.max(1, durationTicks);
        pulseTicksLeft = pulseTotalTicks;
    }

    private static int getEdgeAlpha(float composite, float pulse, float motionPulse, float cinematicShock) {
        if (questionMode) {
            return ClientScreenOverlayGuard.capAlpha((int) (48.0F + (composite * 38.0F) + (pulse * 14.0F) + (cinematicShock * 18.0F)));
        }
        if (hundredMode) {
            return Mth.clamp((int) (18.0F + (composite * 44.0F) + (motionPulse * 8.0F) + (pulse * 18.0F) + (cinematicShock * 16.0F)), 0, 104);
        }
        return Mth.clamp((int) (6.0F + (composite * 34.0F) + (pulse * 12.0F) + (cinematicShock * 14.0F)), 0, 82);
    }

    private static int getBandAlpha(float composite, float pulse, float phasePulse, float cinematicShock) {
        if (questionMode) {
            return Mth.clamp((int) (7.0F + (composite * 14.0F) + (phasePulse * 12.0F) + (cinematicShock * 8.0F)), 0, 34);
        }
        if (hundredMode) {
            return Mth.clamp((int) (6.0F + (composite * 18.0F) + (pulse * 10.0F) + (cinematicShock * 8.0F)), 0, 40);
        }
        return Mth.clamp((int) (3.0F + (composite * 10.0F) + (pulse * 6.0F) + (cinematicShock * 6.0F)), 0, 26);
    }

    private static int getCenterAlpha(float composite, float pulse, float cinematicShock) {
        if (questionMode) {
            return Mth.clamp((int) (10.0F + (composite * 18.0F) + (cinematicShock * 12.0F)), 0, 40);
        }
        if (hundredMode || composite >= 0.60F || cinematicShock >= 0.18F) {
            return Mth.clamp((int) ((composite * 14.0F) + (pulse * 18.0F) + (cinematicShock * 16.0F)), 0, 38);
        }
        return 0;
    }

    private static int getEdgeTint() {
        if (questionMode) {
            return 0x00070A12;
        }
        if (hundredMode) {
            return 0x00131A25;
        }
        return 0x000A1019;
    }

    private static int getBandTint() {
        if (questionMode) {
            return 0x000B1018;
        }
        if (hundredMode) {
            return 0x00182333;
        }
        return 0x000A0E16;
    }

    private static int getCenterTint() {
        if (questionMode) {
            return 0x000A111B;
        }
        if (hundredMode) {
            return 0x001D2735;
        }
        return 0x000E141E;
    }

    private static float getTargetPressure(IMobPlayerData data) {
        if (!data.isMobActive()) {
            return 0.0F;
        }

        float base;
        if (data.getMode() == MobPowerMode.QUESTION) {
            base = 1.0F;
        } else if (data.getMode() == MobPowerMode.HUNDRED) {
            base = 0.92F;
        } else {
            base = Mth.clamp((data.getPercent() - 4.0F) / 96.0F, 0.0F, 0.86F);
        }
        return data.getQualityPreset().profile().scaleOverlay(base);
    }

    private static void reset() {
        active = false;
        questionMode = false;
        hundredMode = false;
        initialized = false;
        lastPercent = 0;
        pulseTicksLeft = 0;
        pulseTotalTicks = 0;
        previousPressure = 0.0F;
        pressure = 0.0F;
    }
}
