package com.example.examplemod.client;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.fx.render.DeathRefusalVfxRenderer;
import com.example.examplemod.client.render.*;
import com.example.examplemod.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientModEvents {
    private ClientModEvents() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            EntityRenderers.register(ModEntities.SPECIAL_HELL_ZONE.get(), SpecialHellZoneRenderer::new);
            EntityRenderers.register(ModEntities.KNIFE_ACTOR.get(), KnifeActorRenderer::new);
            EntityRenderers.register(ModEntities.GRAB_ANCHOR.get(), GrabAnchorRenderer::new);
            EntityRenderers.register(ModEntities.RIFT_SEAM.get(), RiftSeamRenderer::new);
            EntityRenderers.register(ModEntities.VOID_RING.get(), VoidRingRenderer::new);

            EntityRenderers.register(ModEntities.KNIFE_SLASH_VFX.get(), KnifeSlashVfxRenderer::new);
            EntityRenderers.register(ModEntities.DEATH_REFUSAL_VFX.get(), DeathRefusalVfxRenderer::new);

            Determinant.LOGGER.info("Client renderers registered for {}", Determinant.MODID);
            Determinant.LOGGER.info("Minecraft user >> {}", Minecraft.getInstance().getUser().getName());
        });
    }
}
