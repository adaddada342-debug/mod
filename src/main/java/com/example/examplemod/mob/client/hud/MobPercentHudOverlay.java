package com.example.examplemod.mob.client.hud;

import com.example.examplemod.Determinant;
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
public final class MobPercentHudOverlay {

    private static final float BASE_LERP = 0.22f;
    private static final float FAST_LERP = 0.34f;
    private static final float SNAP_EPSILON = 0.05f;
    private static final float SCALE = 2.0f;
    private static final int COLOR = 0xF4F7FF;
    private static final int SHADOW_COLOR = 0x66000000;
    private static final int TOP_MARGIN = 18;

    private static boolean visible;
    private static boolean questionMode;
    private static boolean initialized;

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

        previousDisplayPercent = displayPercent;

        LazyOptional<com.example.examplemod.mob.capability.IMobPlayerData> optional =
                mc.player.getCapability(MobCapabilities.MOB_PLAYER_DATA);

        if (!optional.isPresent()) {
            reset();
            return;
        }

        optional.ifPresent(data -> {
            visible = data.isMobActive();
            questionMode = data.getMode() == MobPowerMode.QUESTION;

            if (!visible) {
                initialized = false;
                return;
            }

            if (questionMode) {
                initialized = true;
                return;
            }

            float target = data.getPercent();
            if (!initialized) {
                displayPercent = target;
                previousDisplayPercent = target;
                initialized = true;
                return;
            }

            float delta = Math.abs(target - displayPercent);
            float lerp = delta >= 15.0f ? FAST_LERP : BASE_LERP;
            displayPercent = Mth.lerp(lerp, displayPercent, target);

            if (Math.abs(target - displayPercent) <= SNAP_EPSILON) {
                displayPercent = target;
            }
        });
    }

    public static void render(GuiGraphics guiGraphics, float partialTick, int screenWidth) {
        if (!visible) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }

        String text;
        if (questionMode) {
            text = "???%";
        } else {
            float smoothPercent = Mth.lerp(partialTick, previousDisplayPercent, displayPercent);
            text = Math.max(0, Math.round(smoothPercent)) + "%";
        }

        int textWidth = mc.font.width(text);
        float scaledWidth = textWidth * SCALE;
        float drawX = (screenWidth - scaledWidth) * 0.5f / SCALE;
        float drawY = TOP_MARGIN / SCALE;

        guiGraphics.pose().pushPose();
        guiGraphics.pose().scale(SCALE, SCALE, 1.0f);

        guiGraphics.drawString(mc.font, text, (int) drawX + 1, (int) drawY + 1, SHADOW_COLOR, false);
        guiGraphics.drawString(mc.font, text, (int) drawX, (int) drawY, COLOR, false);

        guiGraphics.pose().popPose();
    }

    private static void reset() {
        visible = false;
        questionMode = false;
        initialized = false;
        previousDisplayPercent = 0.0f;
        displayPercent = 0.0f;
    }

    @Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {

        private Registration() {}

        @SubscribeEvent
        public static void registerOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("mob_percent",
                    (gui, guiGraphics, partialTick, screenWidth, screenHeight) ->
                            MobPercentHudOverlay.render(guiGraphics, partialTick, screenWidth)
            );
        }
    }
}
