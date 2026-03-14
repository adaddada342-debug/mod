package com.example.examplemod.client.fx.render.layer;

import com.example.examplemod.client.fx.model.ShockWaveModel;
import com.example.examplemod.entity.vfx.DeathRefusalVfxEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * ONE spotlight shockwave sphere:
 * expands to hundreds of blocks, fades out over time.
 *
 * IMPORTANT: We cancel out the base entity scale so stabilize() collapsing
 * doesn't make the shockwave microscopic.
 */
public class ShockWaveLayer extends GeoRenderLayer<DeathRefusalVfxEntity> {

    private final ShockWaveModel shockModel = new ShockWaveModel();

    public ShockWaveLayer(GeoRenderer<DeathRefusalVfxEntity> renderer) {
        super(renderer);
    }

    @Override
    @SuppressWarnings({"removal", "deprecation"})
    public void render(
            PoseStack poseStack,
            DeathRefusalVfxEntity animatable,
            BakedGeoModel bakedModel,
            RenderType baseRenderType,
            MultiBufferSource bufferSource,
            VertexConsumer baseBuffer,
            float partialTick,
            int packedLight,
            int packedOverlay
    ) {
        if (!animatable.isShockwaveActive()) return;

        float t = animatable.getShockwaveProgress(partialTick);

        // Ease-out expansion (Special Hell style: feels cinematic, not linear)
        float eased = 1f - (float) Math.pow(1f - t, 3f);

        // Target "world scale" (what you actually WANT)
        float targetScale = Mth.lerp(eased, 2f, DeathRefusalVfxEntity.SHOCKWAVE_MAX_SCALE);

        // Cancel out base entity scale so stabilize() can't shrink the wave
        float baseScale = Math.max(0.001f, animatable.getScale());
        float finalScale = targetScale / baseScale;

        // Fade out
        float alpha = 1f - t;

        poseStack.pushPose();

        // If your shockwave geo is authored tiny, bump MODEL_FIX to 10f.
        final float MODEL_FIX = 1.0f;
        poseStack.scale(finalScale * MODEL_FIX, finalScale * MODEL_FIX, finalScale * MODEL_FIX);

        RenderType type = RenderType.entityTranslucent(shockModel.getTextureResource(animatable));
        BakedGeoModel shockBaked = shockModel.getBakedModel(shockModel.getModelResource(animatable));

        getRenderer().reRender(
                shockBaked,
                poseStack,
                bufferSource,
                animatable,
                type,
                bufferSource.getBuffer(type),
                partialTick,
                packedLight,
                packedOverlay,
                1f, 0f, 0f, alpha
        );

        poseStack.popPose();
    }
}
