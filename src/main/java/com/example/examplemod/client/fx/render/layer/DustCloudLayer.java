package com.example.examplemod.client.fx.render.layer;

import com.example.examplemod.Determinant;
import com.example.examplemod.entity.vfx.DeathRefusalVfxEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

public class DustCloudLayer extends GeoRenderLayer<DeathRefusalVfxEntity> {

    private final boolean alt;
    private final GeoModel<DeathRefusalVfxEntity> model;

    private final float orbitRadius;
    private final float orbitHeight;
    private final float orbitSpeed;
    private final float phase;

    public DustCloudLayer(GeoEntityRenderer<DeathRefusalVfxEntity> renderer, boolean alt) {
        this(renderer, alt, 1.8f, 0.18f, 3.2f, alt ? 1.6f : 0f);
    }

    public DustCloudLayer(GeoEntityRenderer<DeathRefusalVfxEntity> renderer,
                          boolean alt,
                          float orbitRadius,
                          float orbitHeight,
                          float orbitSpeed,
                          float phase) {
        super(renderer);
        this.alt = alt;
        this.orbitRadius = orbitRadius;
        this.orbitHeight = orbitHeight;
        this.orbitSpeed = orbitSpeed;
        this.phase = phase;

        this.model = new SimpleStaticModel(
                alt ? "geo/entity/dustcloud2.geo.json" : "geo/entity/dustcloud.geo.json",
                alt ? "textures/entity/deathrefusal/dustcloud2.png" : "textures/entity/deathrefusal/dustcloud.png",
                "animations/entity/dustcloud.animation.json"
        );
    }

    @Override
    public void render(PoseStack poseStack, DeathRefusalVfxEntity entity, BakedGeoModel bakedModel,
                       RenderType renderType, MultiBufferSource bufferSource,
                       com.mojang.blaze3d.vertex.VertexConsumer buffer,
                       float partialTick, int packedLight, int packedOverlay) {

        if (entity.getState() == DeathRefusalVfxEntity.STATE_STABILIZE) return;

        poseStack.pushPose();

        float t = entity.getAge() + partialTick;
        float dir = alt ? -1f : 1f;

        float ang = (t * orbitSpeed * dir) + phase;
        poseStack.mulPose(Axis.YP.rotationDegrees(ang));
        poseStack.translate(orbitRadius, orbitHeight, 0.0);

        float bob = (float) Math.sin(t * 0.08f + phase) * 0.03f;
        poseStack.translate(0.0, bob, 0.0);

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
