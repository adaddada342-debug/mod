package com.example.examplemod.client.dialogue;

import com.example.examplemod.Determinant;
import com.example.examplemod.registry.ModSounds;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientOverheadDialogue {

    private static final Map<Integer, DialogueState> ACTIVE = new HashMap<>();
    private static final RandomSource RNG = RandomSource.create();

    private record DialogueState(String text, int ticksPerChar, int tick, int lastChar) {}

    public static void start(int entityId, String text) {
        if (text == null || text.isEmpty()) return;
        ACTIVE.put(entityId, new DialogueState(text, 1, 0, 0));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        ACTIVE.replaceAll((id, st) ->
                new DialogueState(st.text, st.ticksPerChar, st.tick + 1, st.lastChar)
        );
    }

    @SubscribeEvent
    public static void onRenderLiving(RenderLivingEvent.Post<?, ?> e) {
        int id = e.getEntity().getId();
        DialogueState st = ACTIVE.get(id);
        if (st == null) return;

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;

        int chars = Math.min(st.text.length(), st.tick / st.ticksPerChar);
        if (chars <= 0) return;

        String shown = st.text.substring(0, chars);

        // play Undertale beep for new chars
        if (chars > st.lastChar) {
            char c = shown.charAt(chars - 1);
            if (!Character.isWhitespace(c)) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(
                        ModSounds.TALK_BEEP.get(),
                        0.80f + RNG.nextFloat() * 0.1f,
                        0.6f
                ));
            }
            ACTIVE.put(id, new DialogueState(st.text, st.ticksPerChar, st.tick, chars));
        }

        PoseStack pose = e.getPoseStack();
        pose.pushPose();

        double y = e.getEntity().getBbHeight() + 0.6;
        pose.translate(0.0, y, 0.0);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(-0.025f, -0.025f, 0.025f);

        float w = font.width(shown) / 2f;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        font.drawInBatch(
                shown,
                -w,
                0,
                0xE0B00000
                ,
                false,
                pose.last().pose(),
                buffers,
                Font.DisplayMode.NORMAL,
                0,
                0x00F000F0
        );
        buffers.endBatch();

        pose.popPose();

        // auto-remove after finished
        if (chars >= st.text.length() && st.tick > st.text.length() * st.ticksPerChar + 60) {
            ACTIVE.remove(id);
        }
    }
}
