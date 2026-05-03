package com.example.examplemod.client.hud;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.character.ClientCharacterState;
import com.example.examplemod.client.gui.ClientScreenOverlayGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CharaHudOverlay {

    private CharaHudOverlay() {}

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        ClientCharacterState.tick();
    }

    @SubscribeEvent
    public static void onPreOverlay(RenderGuiOverlayEvent.Pre event) {
        if (!ClientCharacterState.isChara() || ClientCharacterState.absoluteTicks() <= 0) return;
        String path = event.getOverlay().id().getPath();
        if (path.contains("player_health") || path.contains("armor") || path.contains("food")
                || path.contains("experience") || path.contains("air_level")) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !ClientCharacterState.isChara()) return;
        GuiGraphics gui = event.getGuiGraphics();

        if (ClientCharacterState.absoluteIntroTicks() > 0) {
            renderAbsoluteIntro(gui, mc, event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight());
        }
        renderCharaHud(gui, mc);
    }

    private static void renderCharaHud(GuiGraphics gui, Minecraft mc) {
        int x = 10;
        int y = 10;
        int w = 178;
        int h = ClientCharacterState.absoluteTicks() > 0 ? 72 : 52;
        gui.fill(x, y, x + w, y + h, 0x78000000);
        gui.fill(x, y, x + w, y + 1, 0xFFFF2020);
        gui.fill(x, y + h - 1, x + w, y + h, 0xFF661010);
        gui.fill(x, y, x + 1, y + h, 0xFF661010);
        gui.fill(x + w - 1, y, x + w, y + h, 0xFF661010);

        int determination = ClientCharacterState.determination();
        String label = determination >= 100 ? "DETERMINATION: OVERRIDE" : "DETERMINATION";
        int pulse = determination >= 80 ? ((mc.player.tickCount / 5) & 1) * 0x00202020 : 0;
        gui.drawString(mc.font, Component.literal(label), x + 9, y + 8, 0xFFFFFFFF | pulse, false);

        int barX = x + 9;
        int barY = y + 25;
        int barW = w - 18;
        gui.fill(barX, barY, barX + barW, barY + 7, 0xFF1A1A1A);
        int fill = (barW * determination) / 100;
        gui.fill(barX, barY, barX + fill, barY + 7, determination >= 100 ? 0xFFFFFFFF : 0xFFFF2020);

        String reason = ClientCharacterState.lastDeterminationReason();
        if (!reason.isEmpty()) {
            gui.drawString(mc.font, Component.literal("+" + reason), x + 9, y + 37, 0xFFFF7777, false);
        } else {
            gui.drawString(mc.font, Component.literal(determination + " / 100"), x + 9, y + 37, 0xFFB8B8B8, false);
        }

        int absolute = ClientCharacterState.absoluteTicks();
        if (absolute > 0) {
            int seconds = (absolute + 19) / 20;
            String time = String.format("%02d:%02d", seconds / 60, seconds % 60);
            gui.drawString(mc.font, Component.literal("OVERRIDE"), x + 9, y + 52, 0xFFFF4040, false);
            gui.drawString(mc.font, Component.literal("CORRECTION WINDOW: " + time), x + 9, y + 62, 0xFFFFFFFF, false);
        }
    }

    private static void renderAbsoluteIntro(GuiGraphics gui, Minecraft mc, int width, int height) {
        int alpha = ClientScreenOverlayGuard.capAlpha(55 + ClientCharacterState.absoluteIntroTicks());
        if (!ClientScreenOverlayGuard.disableAllScreenOverlays) {
            gui.fill(0, 0, width, height, (alpha << 24));
        }
        drawCentered(gui, mc, "Chara Dreemurr.", width / 2, height / 2 - 28, 0xFFFFFFFF);
        drawCentered(gui, mc, "ATK ???   DEF ???   HP !!!", width / 2, height / 2 - 8, 0xFFFF3030);
        drawCentered(gui, mc, "The first fallen human, and the last fallen demon.", width / 2, height / 2 + 14, 0xFFE8E8E8);
    }

    private static void drawCentered(GuiGraphics gui, Minecraft mc, String text, int x, int y, int color) {
        gui.drawString(mc.font, Component.literal(text), x - mc.font.width(text) / 2, y, color, false);
    }
}
