package com.example.examplemod.client;

import com.example.examplemod.Determinant;
import com.example.examplemod.client.fx.render.DeathRefusalVfxRenderer;
import com.example.examplemod.client.render.*;
import com.example.examplemod.registry.ModEntities;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {

    private ClientSetup() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {

            EntityRenderers.register(ModEntities.SPECIAL_HELL_ZONE.get(),
                    (net.minecraft.client.renderer.entity.EntityRendererProvider.Context ctx) -> new SpecialHellZoneRenderer(ctx));

            EntityRenderers.register(ModEntities.RIFT_SEAM.get(),
                    (net.minecraft.client.renderer.entity.EntityRendererProvider.Context ctx) -> new RiftSeamRenderer(ctx));

            EntityRenderers.register(ModEntities.VOID_RING.get(),
                    (net.minecraft.client.renderer.entity.EntityRendererProvider.Context ctx) -> new VoidRingRenderer(ctx));

            EntityRenderers.register(ModEntities.KNIFE_ACTOR.get(),
                    (net.minecraft.client.renderer.entity.EntityRendererProvider.Context ctx) -> new KnifeActorRenderer(ctx));

            EntityRenderers.register(ModEntities.GRAB_ANCHOR.get(),
                    (net.minecraft.client.renderer.entity.EntityRendererProvider.Context ctx) -> new GrabAnchorRenderer(ctx));

            // 🔪 Slash VFX
            EntityRenderers.register(ModEntities.KNIFE_SLASH_VFX.get(),
                    (net.minecraft.client.renderer.entity.EntityRendererProvider.Context ctx) -> new KnifeSlashVfxRenderer(ctx));

            // Death refusal VFX
            EntityRenderers.register(ModEntities.DEATH_REFUSAL_VFX.get(),
                    (net.minecraft.client.renderer.entity.EntityRendererProvider.Context ctx) -> new DeathRefusalVfxRenderer(ctx));
        });
    }
}
