package com.example.examplemod.client.fx.render.layer;

import com.example.examplemod.Determinant;
import com.example.examplemod.entity.vfx.DeathRefusalVfxEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

public class EnergySpikeLayer extends GeoRenderLayer<DeathRefusalVfxEntity> {

    private final GeoModel<DeathRefusalVfxEntity> model = new SimpleStaticModel(
            "geo/entity/energyspike.geo.json",
            "textures/entity/deathrefusal/energyspike.png",
            "animations/entity/energyspike.animation.json"
    );

    public EnergySpikeLayer(GeoEntityRenderer<DeathRefusalVfxEntity> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, DeathRefusalVfxEntity entity, BakedGeoModel bakedModel,
                       RenderType renderType, MultiBufferSource bufferSource,
                       com.mojang.blaze3d.vertex.VertexConsumer buffer,
                       float partialTick, int packedLight, int packedOverlay) {

        // spikes during leak + stabilize (they add depth), stop after discard anyway
        poseStack.pushPose();

        float t = entity.getAge() + partialTick;
        float micro = (float)Math.sin(t * 0.22f) * 0.02f;
        poseStack.scale(1.0f + micro, 1.0f + micro, 1.0f + micro);

        ResourceLocation tex = model.getTextureResource(entity);
        RenderType type = RenderType.entityTranslucent(tex);

        getRenderer().reRender(
                model.getBakedModel(model.getModelResource(entity)),
                poseStack,
                bufferSource,
                entity,
                type,
                bufferSource.getBuffer(type),
                partialTick,
                packedLight,
                packedOverlay,
                1f, 1f, 1f, 1f
        );

        poseStack.popPose();
    }

    private static final class SimpleStaticModel extends GeoModel<DeathRefusalVfxEntity> {
        private final ResourceLocation geo, tex, anim;
        private SimpleStaticModel(String g, String t, String a) {
            geo = new ResourceLocation(Determinant.MODID, g);
            tex = new ResourceLocation(Determinant.MODID, t);
            anim = new ResourceLocation(Determinant.MODID, a);
        }
        @Override public ResourceLocation getModelResource(DeathRefusalVfxEntity e) { return geo; }
        @Override public ResourceLocation getTextureResource(DeathRefusalVfxEntity e) { return tex; }
        @Override public ResourceLocation getAnimationResource(DeathRefusalVfxEntity e) { return anim; }
    }
}
