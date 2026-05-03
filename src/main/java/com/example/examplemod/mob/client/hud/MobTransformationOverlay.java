package com.example.examplemod.mob.client.hud;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.gui.ClientScreenOverlayGuard;
import com.example.examplemod.mob.capability.MobCapabilities;
import com.example.examplemod.mob.client.fx.MobCinematicEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MobTransformationOverlay {

    private static final float BIG_SCALE = 4.0F;
    private static final float HUNDRED_FLASH_ALPHA = 0.75F;
    private static final float QUESTION_DARK_ALPHA = 0.74F;

    private static int hundredBurstTicksLeft;
    private static int hundredBurstTotalTicks;
    private static int questionEntryTicksLeft;
    private static int questionEntryTotalTicks;
    private static boolean questionActive;

    private MobTransformationOverlay() {}

    public static void startHundredBurst(int durationTicks) {
        hundredBurstTotalTicks = Math.max(1, durationTicks);
        hundredBurstTicksLeft = hundredBurstTotalTicks;
    }

    public static void startQuestionFx(int entryTicks) {
        questionActive = true;
        if (entryTicks > 0) {
            questionEntryTotalTicks = entryTicks;
            questionEntryTicksLeft = entryTicks;
        }
    }

    public static void stopQuestionFx() {
        questionActive = false;
        questionEntryTicksLeft = 0;
        questionEntryTotalTicks = 0;
        MobCinematicEffects.clearQuestionPhase();
    }

    public static float getHundredBurstStrength(float partialTick) {
        return getNormalizedStrength(hundredBurstTicksLeft, hundredBurstTotalTicks, partialTick);
    }

    public static float getQuestionEntryStrength(float partialTick) {
        return getNormalizedStrength(questionEntryTicksLeft, questionEntryTotalTicks, partialTick);
    }

    public static float getQuestionLayerStrength(float partialTick) {
        float entry = getQuestionEntryStrength(partialTick);
        if (questionActive) {
            return Mth.clamp(0.84F + (entry * 0.34F), 0.0F, 1.0F);
        }
        return entry * 0.70F;
    }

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

        if (hundredBurstTicksLeft > 0) {
            hundredBurstTicksLeft--;
        }
        if (questionEntryTicksLeft > 0) {
            questionEntryTicksLeft--;
        }
    }

    public static void render(GuiGraphics guiGraphics, float partialTick, int screenWidth, int screenHeight) {
        if (ClientScreenOverlayGuard.suppressScreenOverlays()) {
            return;
        }
        if (hundredBurstTicksLeft <= 0 && !questionActive && questionEntryTicksLeft <= 0) {
            return;
        }

        float overlayScale = resolveOverlayScale();
        if (questionActive || questionEntryTicksLeft > 0) {
            renderQuestionLayer(guiGraphics, screenWidth, screenHeight, partialTick, overlayScale);
        }
        if (hundredBurstTicksLeft > 0) {
            renderHundredBurst(guiGraphics, screenWidth, screenHeight, partialTick, overlayScale);
        }
        if (questionEntryTicksLeft > 0) {
            renderQuestionEntry(guiGraphics, screenWidth, screenHeight, partialTick, overlayScale);
        }
    }

    private static void renderHundredBurst(GuiGraphics guiGraphics, int screenWidth, int screenHeight, float partialTick, float overlayScale) {
        Minecraft minecraft = Minecraft.getInstance();
        float burst = getHundredBurstStrength(partialTick);
        float progress = 1.0F - burst;
        float cinematicShock = MobCinematicEffects.getOverlayShock(partialTick);
        float flashAlpha = HUNDRED_FLASH_ALPHA * (0.20F + (0.80F * burst)) * overlayScale;
        int flashColor = (ClientScreenOverlayGuard.capAlpha((int) (flashAlpha * 255.0F)) << 24) | 0x00F8FAFF;
        guiGraphics.fill(0, 0, screenWidth, screenHeight, flashColor);

        int edgeSize = Math.min(screenWidth, screenHeight) / 8 + Mth.floor(burst * 18.0F) + Mth.floor(cinematicShock * 12.0F);
        int edgeAlpha = ClientScreenOverlayGuard.capAlpha((int) ((26 + Mth.floor(burst * 58.0F) + Mth.floor(cinematicShock * 18.0F)) * overlayScale));
        int edgeColor = (edgeAlpha << 24) | 0x0018212F;
        guiGraphics.fill(0, 0, screenWidth, edgeSize, edgeColor);
        guiGraphics.fill(0, screenHeight - edgeSize, screenWidth, screenHeight, edgeColor);
        guiGraphics.fill(0, 0, edgeSize, screenHeight, edgeColor);
        guiGraphics.fill(screenWidth - edgeSize, 0, screenWidth, screenHeight, edgeColor);

        int tick = minecraft.player == null ? 0 : minecraft.player.tickCount;
        int bandCount = 4 + Mth.floor(burst * 3.0F);
        for (int i = 0; i < bandCount; i++) {
            int bandHeight = 5 + (i % 3) * 3;
            int bandAlpha = Mth.clamp((int) ((8 + Mth.floor((burst * 24.0F) - (i * 2.0F)) + Mth.floor(cinematicShock * 10.0F)) * overlayScale), 0, 64);
            int offset = Math.floorMod((tick * 11) + (i * 47), screenHeight + 36) - 18;
            guiGraphics.fill(0, offset, screenWidth, Math.min(screenHeight, offset + bandHeight), (bandAlpha << 24) | 0x00E0EBFF);
        }

        int centerAlpha = Mth.clamp((int) ((16 + Mth.floor((1.0F - progress) * 38.0F) + Mth.floor(cinematicShock * 16.0F)) * overlayScale), 0, 84);
        int centerHeight = Math.max(12, screenHeight / 10);
        int centerTop = (screenHeight - centerHeight) / 2;
        guiGraphics.fill(0, centerTop, screenWidth, centerTop + centerHeight, (centerAlpha << 24) | 0x00131C2A);

        float textScale = BIG_SCALE + (burst * 0.35F) + ((overlayScale - 1.0F) * 0.10F);
        renderCenteredText(guiGraphics, "100%", screenWidth, screenHeight, textScale, 0xFFF7FAFF, 0x88000000, burst * 1.4F);
    }

    private static void renderQuestionEntry(GuiGraphics guiGraphics, int screenWidth, int screenHeight, float partialTick, float overlayScale) {
        float entry = getQuestionEntryStrength(partialTick);
        float questionPhasePulse = MobCinematicEffects.getQuestionPhasePulse(partialTick);
        int wash = (Mth.clamp((int) (0.94F * entry * overlayScale * 255.0F), 0, 90) << 24) | 0x00010102;
        guiGraphics.fill(0, 0, screenWidth, screenHeight, wash);

        int edgeInset = Math.max(18, Math.min(screenWidth, screenHeight) / 11);
        int edgeAlpha = ClientScreenOverlayGuard.capAlpha((int) ((38 + Mth.floor(entry * 52.0F) + Mth.floor(questionPhasePulse * 14.0F)) * overlayScale));
        int edgeColor = (edgeAlpha << 24) | 0x00050506;
        guiGraphics.fill(0, 0, screenWidth, edgeInset, edgeColor);
        guiGraphics.fill(0, screenHeight - edgeInset, screenWidth, screenHeight, edgeColor);

        float textScale = BIG_SCALE + (entry * 0.22F) + ((overlayScale - 1.0F) * 0.08F);
        renderCenteredText(guiGraphics, "???%", screenWidth, screenHeight, textScale, 0xFFF2F2F4, 0xCC000000, entry * 0.35F);
    }
    private static void renderQuestionLayer(GuiGraphics guiGraphics, int screenWidth, int screenHeight, float partialTick, float overlayScale) {
        Minecraft minecraft = Minecraft.getInstance();
        float layerStrength = getQuestionLayerStrength(partialTick);
        float phasePulse = MobCinematicEffects.getQuestionPhasePulse(partialTick);
        MobCinematicEffects.QuestionPhaseView phaseView = MobCinematicEffects.getQuestionPhaseView();

        int darkRgb = switch (phaseView) {
            case EXTRACTION_SURGE -> 0x000A0A0B;
            case CATASTROPHIC_CONTROL -> 0x00010102;
            case AFTERMATH -> 0x00080809;
            case PRESSURE, NONE -> 0x00050506;
        };
        int ringRgb = switch (phaseView) {
            case EXTRACTION_SURGE -> 0x00121214;
            case CATASTROPHIC_CONTROL -> 0x000D0D10;
            case AFTERMATH -> 0x00101012;
            case PRESSURE, NONE -> 0x000D0D0F;
        };
        int bandRgb = switch (phaseView) {
            case EXTRACTION_SURGE -> 0x0019191C;
            case CATASTROPHIC_CONTROL -> 0x00131316;
            case AFTERMATH -> 0x00161618;
            case PRESSURE, NONE -> 0x00111113;
        };

        int alpha = Mth.clamp((int) ((QUESTION_DARK_ALPHA + (0.16F * layerStrength) + (phasePulse * 0.12F)) * overlayScale * 255.0F), 0, 90);
        guiGraphics.fill(0, 0, screenWidth, screenHeight, (alpha << 24) | darkRgb);

        int maxInset = Math.max(26, Math.min(screenWidth, screenHeight) / 6);
        int ringCount = switch (phaseView) {
            case EXTRACTION_SURGE -> 5;
            case CATASTROPHIC_CONTROL -> 6;
            case AFTERMATH -> 4;
            case PRESSURE, NONE -> 5;
        };
        for (int i = 0; i < ringCount; i++) {
            int inset = (maxInset * (i + 1)) / ringCount;
            int ringAlpha = Mth.clamp((int) ((14 + (i * 6) + Mth.floor(layerStrength * 14.0F) + Mth.floor(phasePulse * 16.0F)) * overlayScale), 0, 82);
            int color = (ringAlpha << 24) | ringRgb;
            guiGraphics.fill(0, 0, screenWidth, inset, color);
            guiGraphics.fill(0, screenHeight - inset, screenWidth, screenHeight, color);
            guiGraphics.fill(0, inset, inset, screenHeight - inset, color);
            guiGraphics.fill(screenWidth - inset, inset, screenWidth, screenHeight - inset, color);
        }

        int tick = minecraft.player == null ? 0 : minecraft.player.tickCount;
        int bandCount = switch (phaseView) {
            case EXTRACTION_SURGE -> 8;
            case CATASTROPHIC_CONTROL -> 10;
            case AFTERMATH -> 5;
            case PRESSURE, NONE -> 6;
        };
        int bandSpeed = switch (phaseView) {
            case EXTRACTION_SURGE -> 7;
            case CATASTROPHIC_CONTROL -> 10;
            case AFTERMATH -> 3;
            case PRESSURE, NONE -> 4;
        };
        for (int i = 0; i < bandCount; i++) {
            int offset = Math.floorMod((tick * bandSpeed) + (i * 61), screenHeight + 72) - 36;
            int bandHeight = 7 + (i % 2) * 4 + (phaseView == MobCinematicEffects.QuestionPhaseView.CATASTROPHIC_CONTROL && i % 3 == 0 ? 3 : 0);
            int bandAlpha = Mth.clamp((int) ((16 + (i * 4) + Mth.floor(layerStrength * 10.0F) + Mth.floor(phasePulse * 12.0F)) * overlayScale), 0, 60);
            guiGraphics.fill(0, offset, screenWidth, Math.min(screenHeight, offset + bandHeight), (bandAlpha << 24) | bandRgb);
        }

        int seamAlpha = Mth.clamp((int) ((14 + Mth.floor(layerStrength * 16.0F) + Mth.floor(phasePulse * 14.0F)) * overlayScale), 0, 64);
        int seamX = screenWidth / 2;
        guiGraphics.fill(seamX - 1, 0, seamX + 1, screenHeight, (seamAlpha << 24) | 0x001B1B1D);
        if (phaseView == MobCinematicEffects.QuestionPhaseView.CATASTROPHIC_CONTROL) {
            int seamY = screenHeight / 2;
            guiGraphics.fill(0, seamY - 1, screenWidth, seamY + 1, ((seamAlpha / 2) << 24) | 0x001B1B1D);
        }
    }
    private static void renderCenteredText(GuiGraphics guiGraphics, String text, int screenWidth, int screenHeight,
                                           float scale, int color, int shadowColor, float jitterScale) {
        Minecraft minecraft = Minecraft.getInstance();
        int tick = minecraft.player == null ? 0 : minecraft.player.tickCount;
        int textWidth = minecraft.font.width(text);
        float scaledWidth = textWidth * scale;
        float x = ((screenWidth - scaledWidth) * 0.5F) / scale;
        float y = ((screenHeight * 0.35F) / scale);
        float xJitter = Mth.sin((tick * 0.9F) + 0.6F) * jitterScale;
        float yJitter = Mth.cos((tick * 0.7F) + 1.2F) * jitterScale * 0.65F;

        guiGraphics.pose().pushPose();
        guiGraphics.pose().scale(scale, scale, 1.0F);
        guiGraphics.drawString(minecraft.font, text, (int) (x + xJitter) + 1, (int) (y + yJitter) + 1, shadowColor, false);
        guiGraphics.drawString(minecraft.font, text, (int) (x + xJitter), (int) (y + yJitter), color, false);
        guiGraphics.pose().popPose();
    }

    private static float resolveOverlayScale() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return 1.0F;
        }
        return minecraft.player.getCapability(MobCapabilities.MOB_PLAYER_DATA)
                .resolve()
                .map(data -> data.getQualityPreset().profile().scaleOverlay(1.0F))
                .orElse(1.0F);
    }

    private static float getNormalizedStrength(int ticksLeft, int totalTicks, float partialTick) {
        if (ticksLeft <= 0 || totalTicks <= 0) {
            return 0.0F;
        }
        return Mth.clamp((ticksLeft - partialTick) / Math.max(1.0F, totalTicks), 0.0F, 1.0F);
    }

    private static void reset() {
        hundredBurstTicksLeft = 0;
        hundredBurstTotalTicks = 0;
        questionEntryTicksLeft = 0;
        questionEntryTotalTicks = 0;
        questionActive = false;
        MobCinematicEffects.clearQuestionPhase();
    }
}
