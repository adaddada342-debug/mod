package com.example.examplemod.client.hud;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.character.ClientCharacterState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.Deque;

@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RealKnifeStyleHud {

    private static float style = 0f;
    private static float mult = 1.0f;
    private static int lastGainTicks = 0;
    private static int showTicks = 0;

    private static final int GRACE_TICKS = 60; // 3 seconds

    private static final float BASE_DECAY = 0.6f;
    private static final float FAST_DECAY = 2.8f;

    private static final Deque<Popup> popups = new ArrayDeque<>();

    private RealKnifeStyleHud() {}

    public static void addStyle(int points, String reason) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!ClientCharacterState.isChara()) {
            reset();
            return;
        }

        lastGainTicks = 0;
        showTicks = 80;

        mult = Math.min(4.0f, mult + 0.15f);
        style += points * mult;

        popups.addFirst(new Popup("+" + (int)(points * mult) + " " + reason, 30));
        while (popups.size() > 4) popups.removeLast();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (Minecraft.getInstance().player == null) return;
        if (!ClientCharacterState.isChara()) {
            reset();
            return;
        }

        if (showTicks > 0) showTicks--;
        popups.removeIf(p -> --p.ticks <= 0);

        lastGainTicks++;

        // --- DECAY LOGIC ---
        float decay;

        if (lastGainTicks <= GRACE_TICKS) {
            decay = BASE_DECAY;
        } else {
            float t = (lastGainTicks - GRACE_TICKS) / 20f;
            decay = BASE_DECAY + FAST_DECAY * (t * t);
        }

        style -= decay;

        // multiplier bleeds out
        if (lastGainTicks > GRACE_TICKS / 2) {
            mult = Math.max(1.0f, mult - 0.05f);
        }

        // --- HARD RESET ---
        if (style <= 0f) {
            style = 0f;
            mult = 1.0f;
            lastGainTicks = 0;
            showTicks = 0;
            popups.clear();
        }
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (style <= 0f && showTicks <= 0) return;
        if (Minecraft.getInstance().player == null) return;
        if (!ClientCharacterState.isChara()) return;

        GuiGraphics gg = event.getGuiGraphics();
        int w = Minecraft.getInstance().getWindow().getGuiScaledWidth();

        int right = w - 10;
        int top = 10;

        Rank rank = getRank(style);

        gg.fill(right - 180, top, right, top + 72, 0x33000000);

        gg.drawString(Minecraft.getInstance().font,
                Component.literal(rank.label),
                right - 170, top + 8, rank.color, true);

        gg.drawString(Minecraft.getInstance().font,
                Component.literal((int)style + " STYLE"),
                right - 170, top + 22, 0xFFFFFF, true);

        gg.drawString(Minecraft.getInstance().font,
                Component.literal("x" + String.format("%.2f", mult)),
                right - 170, top + 36, 0xFFDD55, true);
    }

    private static Rank getRank(float s) {
        if (s >= 2500) return Rank.SSS;
        if (s >= 1700) return Rank.SS;
        if (s >= 1100) return Rank.S;
        if (s >= 700)  return Rank.A;
        if (s >= 420)  return Rank.B;
        if (s >= 200)  return Rank.C;
        return Rank.D;
    }

    private enum Rank {
        D("DULL", 0xFFAAAAAA),
        C("CRUELTY", 0xFF88FF88),
        B("BLOODLUST", 0xFFFF6666),
        A("ANARCHY", 0xFFFFAA33),
        S("SLAUGHTER", 0xFFFF3333),
        SS("SADISM", 0xFFFF55FF),
        SSS("SOVEREIGN OF VIOLENCE", 0xFFFF0000);

        final String label;
        final int color;

        Rank(String label, int color) {
            this.label = label;
            this.color = color;
        }
    }

    private static final class Popup {
        final String text;
        int ticks;
        Popup(String t, int ticks) { this.text = t; this.ticks = ticks; }
    }

    public static void reset() {
        style = 0f;
        mult = 1.0f;
        lastGainTicks = 0;
        showTicks = 0;
        popups.clear();
    }
}
