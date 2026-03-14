package com.example.examplemod.client.fx.render.layer;

import com.example.examplemod.Determinant;
import com.example.examplemod.entity.vfx.DeathRefusalVfxEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

public class ExplosionPillarLayer extends GeoRenderLayer<DeathRefusalVfxEntity> {

    private final GeoModel<DeathRefusalVfxEntity> model = new SimpleStaticModel(
            "geo/entity/explosionpillar.geo.json",
            "textures/entity/deathrefusal/explosionpillar.png",
            "animations/entity/explosionpillar.animation.json"
    );

    // Make it WAY taller (you can crank this higher)
    private static final float PILLAR_Y_SCALE = 8.0f;

    public ExplosionPillarLayer(GeoEntityRenderer<DeathRefusalVfxEntity> renderer) {
        super(renderer);
    }

    @Override
    @SuppressWarnings({"removal", "deprecation"})
    public void render(PoseStack poseStack,
                       DeathRefusalVfxEntity entity,
                       BakedGeoModel bakedModel,
                       RenderType renderType,
                       MultiBufferSource bufferSource,
                       com.mojang.blaze3d.vertex.VertexConsumer buffer,
                       float partialTick,
                       int packedLight,
                       int packedOverlay) {

        // Stop rendering once stabilize starts (containment vibe)
        if (entity.getState() == DeathRefusalVfxEntity.STATE_STABILIZE) return;

        poseStack.pushPose();

        // Pull pillar down so its base starts below the player (anchors it)
        poseStack.translate(0.0, -1.2, 0.0);

        float t = entity.getAge() + partialTick;

        // Pulse (0..1) based on time (no dependency on new entity methods)
        float pulse = 0.5f + 0.5f * (float) Math.sin(t * 0.42f);

        // Beam thickness pulse (ONLY X/Z pulse, Y stays controlled by PILLAR_Y_SCALE)
        float width = Mth.lerp(pulse, 0.85f, 1.25f);

        // Slow spin so it feels like energy rising
        poseStack.mulPose(Axis.YP.rotationDegrees(t * 1.6f));

        // Apply pulse width and height
        poseStack.scale(1.15f * width, PILLAR_Y_SCALE, 1.15f * width);

        // Slight alpha pulsing (optional but looks sick)
        float alpha = Mth.lerp(pulse, 0.55f, 1.0f);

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
                1f, 1f, 1f, alpha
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

        @Override
        public ResourceLocation getModelResource(DeathRefusalVfxEntity e) {
            return geo;
        }

        @Override
        public ResourceLocation getTextureResource(DeathRefusalVfxEntity e) {
            return tex;
        }

        @Override
        public ResourceLocation getAnimationResource(DeathRefusalVfxEntity e) {
            return anim;
        }
    }
}
