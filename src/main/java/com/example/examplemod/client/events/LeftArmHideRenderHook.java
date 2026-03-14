package com.example.examplemod.client.events;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.ClientLeftArmHide;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class LeftArmHideRenderHook {

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) return;
        if (!player.equals(net.minecraft.client.Minecraft.getInstance().player)) return;

        if (!ClientLeftArmHide.shouldHide()) return;

        PlayerModel<?> model = event.getRenderer().getModel();

        // ✅ Hide LEFT arm + sleeve
        model.leftArm.visible = false;
        model.leftSleeve.visible = false;
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) return;
        if (!player.equals(net.minecraft.client.Minecraft.getInstance().player)) return;

        // restore visibility so other renders aren’t affected
        PlayerModel<?> model = event.getRenderer().getModel();
        model.leftArm.visible = true;
        model.leftSleeve.visible = true;
    }
}
