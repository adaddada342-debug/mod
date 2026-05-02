package com.example.examplemod.client.dialogue;

import com.example.examplemod.Determinant;
import com.example.examplemod.network.CharaDialogueS2CPacket;
import com.example.examplemod.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CharaDialogueOverlay {

    private static String text = "";
    private static int ticksPerChar = 1;
    private static int durationTicks = 0;
    private static int age = 0;
    private static int mode = CharaDialogueS2CPacket.MODE_SUBTITLE_BOX;
    private static int lastCharCount = 0;
    private static final RandomSource RNG = RandomSource.create();

    private CharaDialogueOverlay() {}

    public static void show(String incomingText, int incomingTicksPerChar, int incomingDurationTicks, int incomingMode) {
        text = incomingText == null ? "" : incomingText;
        ticksPerChar = Math.max(1, incomingTicksPerChar);
        durationTicks = Math.max(1, incomingDurationTicks);
        age = 0;
        mode = Math.max(0, Math.min(3, incomingMode));
        lastCharCount = 0;

        Minecraft mc = Minecraft.getInstance();
        if (mode == CharaDialogueS2CPacket.MODE_ACTIONBAR && mc.player != null) {
            mc.gui.setOverlayMessage(Component.literal(text), false);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (durationTicks <= 0) return;
        age++;
        if (age >= durationTicks) {
            durationTicks = 0;
            text = "";
            lastCharCount = 0;
        }
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (durationTicks <= 0 || text.isEmpty()) return;
        if (mode == CharaDialogueS2CPacket.MODE_ACTIONBAR) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        int chars = Math.min(text.length(), age / ticksPerChar);
        if (chars <= 0) return;
        String shown = text.substring(0, chars);
        playBeep(mc, shown, chars);

        GuiGraphics gui = event.getGuiGraphics();
        int w = event.getWindow().getGuiScaledWidth();
        int h = event.getWindow().getGuiScaledHeight();

        if (mode == CharaDialogueS2CPacket.MODE_TITLE_CARD) {
            int y = h / 2 + 34;
            int boxW = Math.min(w - 40, mc.font.width(shown) + 42);
            int x0 = (w - boxW) / 2;
            gui.fill(x0, y - 10, x0 + boxW, y + 18, 0xD9000000);
            gui.fill(x0, y - 10, x0 + boxW, y - 8, 0xFFFF2020);
            drawCentered(gui, mc, shown, w / 2, y, 0xFFFFFFFF);
            return;
        }

        int boxW = Math.min(w - 28, Math.max(190, mc.font.width(shown) + 28));
        int x = (w - boxW) / 2;
        int y = h - 76;
        gui.fill(x, y, x + boxW, y + 31, 0xD9000000);
        gui.fill(x, y, x + 3, y + 31, 0xFFFF2020);
        if (((age / 6) & 1) == 0) {
            gui.fill(x + 6, y + 4, x + boxW - 8, y + 5, 0x22FF2020);
        }
        gui.drawString(mc.font, Component.literal(shown), x + 12, y + 11, 0xFFFFFFFF, false);
    }

    private static void playBeep(Minecraft mc, String shown, int chars) {
        if (chars <= lastCharCount) return;
        char c = shown.charAt(chars - 1);
        if (!Character.isWhitespace(c) && c != '.' && c != ',' && c != '\'' && c != '"') {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(
                    ModSounds.TALK_BEEP.get(),
                    0.76f + RNG.nextFloat() * 0.12f,
                    0.42f
            ));
        }
        lastCharCount = chars;
    }

    private static void drawCentered(GuiGraphics gui, Minecraft mc, String value, int x, int y, int color) {
        gui.drawString(mc.font, Component.literal(value), x - mc.font.width(value) / 2, y, color, false);
    }
}
