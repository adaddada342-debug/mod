package com.example.examplemod.client.render;

import com.example.examplemod.client.model.SpecialHellZoneModel;
import com.example.examplemod.entity.SpecialHellZoneEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class SpecialHellZoneRenderer extends GeoEntityRenderer<SpecialHellZoneEntity> {

    private static final float BASE_SCALE = 38.0F;

    // performance-safe tube
    private static final float LAYER_SPACING = 0.55F;
    private static final int MAX_LAYERS = 36;

    public SpecialHellZoneRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new SpecialHellZoneModel());
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(SpecialHellZoneEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {

        poseStack.pushPose();
        poseStack.translate(0.0, 0.03, 0.0);

        float time = entity.tickCount + partialTick;
        float angle = (time * 90.0F) / 20.0F;

        float a = clamp01(entity.getAlpha());
        if (a <= 0.001f) {
            poseStack.popPose();
            return;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, a);

        // Base circle (always full size, never shrinks)
        poseStack.pushPose();
        poseStack.scale(BASE_SCALE, 1.0F, BASE_SCALE);
        poseStack.mulPose(Axis.YP.rotationDegrees(angle));
        super.render(entity, 0.0F, partialTick, poseStack, bufferSource, packedLight);
        poseStack.popPose();

        // Tube
        if (entity.isTubeActive()) {
            float height = Math.max(0.0f, entity.getTubeHeight());
            int layers = Math.min(MAX_LAYERS, (int) Math.floor(height / LAYER_SPACING));

            for (int i = 1; i <= layers; i++) {
                poseStack.pushPose();
                poseStack.translate(0.0, i * LAYER_SPACING, 0.0);
                poseStack.scale(BASE_SCALE, 1.0F, BASE_SCALE);
                poseStack.mulPose(Axis.YP.rotationDegrees(angle + i * 6.0f));
                super.render(entity, 0.0F, partialTick, poseStack, bufferSource, packedLight);
                poseStack.popPose();
            }
        }

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        poseStack.popPose();
    }

    @Override
    public boolean shouldRender(SpecialHellZoneEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        return frustum.isVisible(entity.getBoundingBox().inflate(128.0));
    }

    @Override
    protected int getBlockLightLevel(SpecialHellZoneEntity entity, BlockPos pos) { return 15; }

    @Override
    protected int getSkyLightLevel(SpecialHellZoneEntity entity, BlockPos pos) { return 15; }

    @Override
    public @Nullable RenderType getRenderType(SpecialHellZoneEntity animatable, ResourceLocation texture,
                                              @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    private static float clamp01(float v) {
        if (v < 0f) return 0f;
        if (v > 1f) return 1f;
        return v;
    }
}
