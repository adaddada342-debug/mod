package com.example.examplemod.mob.client.hud;

import com.example.examplemod.Determinant;
import com.example.examplemod.mob.capability.IMobPlayerData;
import com.example.examplemod.mob.capability.MobCapabilities;
import com.example.examplemod.mob.capability.MobPowerMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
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
        if (!active) {
            return;
        }

        float strength = getCurrentPressure(partialTick);
        if (strength <= 0.02F) {
            return;
        }

        float pulse = getEventPulseStrength(partialTick);
        float motionPulse = 0.5F + (0.5F * Mth.sin((Minecraft.getInstance().player == null ? 0.0F : Minecraft.getInstance().player.tickCount) * (questionMode ? 0.08F : 0.14F)));
        float composite = Mth.clamp(strength + (pulse * 0.35F), 0.0F, 1.0F);

        int edgeSize = Mth.clamp((int) (Math.min(screenWidth, screenHeight) * (0.06F + (composite * 0.06F))), 18, 86);
        int edgeAlpha = getEdgeAlpha(composite, pulse, motionPulse);
        int bandAlpha = getBandAlpha(composite, pulse);
        int edgeColor = (edgeAlpha << 24) | getEdgeTint();

        guiGraphics.fill(0, 0, screenWidth, edgeSize, edgeColor);
        guiGraphics.fill(0, screenHeight - edgeSize, screenWidth, screenHeight, edgeColor);
        guiGraphics.fill(0, 0, edgeSize, screenHeight, edgeColor);
        guiGraphics.fill(screenWidth - edgeSize, 0, screenWidth, screenHeight, edgeColor);

        int centerAlpha = getCenterAlpha(composite, pulse);
        if (centerAlpha > 0) {
            int centerHeight = Math.max(10, screenHeight / 9);
            int centerTop = (screenHeight - centerHeight) / 2;
            guiGraphics.fill(0, centerTop, screenWidth, centerTop + centerHeight, (centerAlpha << 24) | getCenterTint());
        }

        Minecraft minecraft = Minecraft.getInstance();
        int tick = minecraft.player == null ? 0 : minecraft.player.tickCount;
        int bandCount = questionMode ? 4 : (hundredMode ? 6 : 2 + Mth.floor(composite * 3.0F));
        for (int i = 0; i < bandCount; i++) {
            int height = questionMode ? 5 + (i % 2) * 2 : 3 + (i % 3) * 2;
            int offset = Math.floorMod((tick * (questionMode ? 2 : hundredMode ? 7 : 4)) + (i * 37), screenHeight + 30) - 15;
            int color = (Math.max(2, bandAlpha - (i * 2)) << 24) | getBandTint();
            guiGraphics.fill(0, offset, screenWidth, Math.min(screenHeight, offset + height), color);
        }

        if (pulse > 0.02F || hundredMode) {
            int pulseAlpha = Mth.clamp((int) ((pulse * 42.0F) + (hundredMode ? 12.0F : 0.0F)), 0, 58);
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

        if (!questionMode && nextQuestionMode) {
            startPulse(18);
        } else if (!hundredMode && nextHundredMode) {
            startPulse(14);
        } else if (!nextQuestionMode && !nextHundredMode && ((lastPercent < 60 && rawPercent >= 60) || (lastPercent < 80 && rawPercent >= 80))) {
            startPulse(rawPercent >= 80 ? 12 : 9);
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

    private static void startPulse(int durationTicks) {
        pulseTotalTicks = Math.max(1, durationTicks);
        pulseTicksLeft = pulseTotalTicks;
    }

    private static int getEdgeAlpha(float composite, float pulse, float motionPulse) {
        if (questionMode) {
            return Mth.clamp((int) (48.0F + (composite * 38.0F) + (pulse * 14.0F)), 0, 118);
        }
        if (hundredMode) {
            return Mth.clamp((int) (18.0F + (composite * 44.0F) + (motionPulse * 8.0F) + (pulse * 18.0F)), 0, 92);
        }
        return Mth.clamp((int) (6.0F + (composite * 34.0F) + (pulse * 12.0F)), 0, 72);
    }

    private static int getBandAlpha(float composite, float pulse) {
        if (questionMode) {
            return Mth.clamp((int) (7.0F + (composite * 14.0F)), 0, 28);
        }
        if (hundredMode) {
            return Mth.clamp((int) (6.0F + (composite * 18.0F) + (pulse * 10.0F)), 0, 34);
        }
        return Mth.clamp((int) (3.0F + (composite * 10.0F) + (pulse * 6.0F)), 0, 22);
    }

    private static int getCenterAlpha(float composite, float pulse) {
        if (questionMode) {
            return Mth.clamp((int) (10.0F + (composite * 18.0F)), 0, 34);
        }
        if (hundredMode || composite >= 0.60F) {
            return Mth.clamp((int) ((composite * 14.0F) + (pulse * 18.0F)), 0, 34);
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
        if (data.getMode() == MobPowerMode.QUESTION) {
            return 1.0F;
        }
        if (data.getMode() == MobPowerMode.HUNDRED) {
            return 0.92F;
        }
        return Mth.clamp((data.getPercent() - 4.0F) / 96.0F, 0.0F, 0.86F);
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

    @Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {

        private Registration() {}

        @SubscribeEvent
        public static void registerOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("mob_presence",
                    (gui, guiGraphics, partialTick, screenWidth, screenHeight) ->
                            MobPresenceOverlay.render(guiGraphics, partialTick, screenWidth, screenHeight)
            );
        }
    }
}
