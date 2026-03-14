package com.example.examplemod.client.render;

import com.example.examplemod.client.model.VoidRingModel;
import com.example.examplemod.entity.VoidRingEntity;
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

public class VoidRingRenderer extends GeoEntityRenderer<VoidRingEntity> {

    // ===== Effect targets (in blocks) =====
    private static final float CIRCLE_DIAMETER_BLOCKS = 2.0f;  // at start
    private static final float LINE_LENGTH_BLOCKS = 12.0f;     // at end
    private static final float LINE_THICKNESS_BLOCKS = 1.4f;   // sideways thickness
    private static final float Y_THICKNESS = 0.60f;            // give it volume so it doesn't read as paper

    // ===== Timing =====
    private static final float EXTEND_END = 0.60f;  // finishes extending by here
    private static final float FLASH_END  = 0.78f;  // optional flash window

    // ===== Model scale assumption =====
    private static final float MODEL_BLOCKS = 2.0f; // if the model is "bigger", increase this; if smaller, reduce it

    // ===== Critical: orientation correction =====
    // Your “\ shape” means the plane is tilted. These corrections are NOT animation.
    // Start with these defaults; they are common for bedrock/geo exports.
    private static final float FIX_ROT_X_DEG = 90.0f;   // lays upright planes flat
    private static final float FIX_ROT_Z_DEG = 45.0f;   // kills the “\” tilt (adjust if needed)
    private static final float FIX_ROT_Y_DEG = 0.0f;    // keep 0 unless the model is sideways

    public VoidRingRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new VoidRingModel());
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(VoidRingEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {

        poseStack.pushPose();
        poseStack.translate(0.0, 0.02, 0.0);

        float t = clamp01(entity.getProgress(partialTick));
        float boom = Math.max(1.0f, entity.getBoomMult());

        // Extend progress 0..1
        float extendU = (t < EXTEND_END) ? (t / EXTEND_END) : 1.0f;
        extendU = easeOutCubic(clamp01(extendU));

        // Start: circle (uniform XZ)
        float startXZ = CIRCLE_DIAMETER_BLOCKS / MODEL_BLOCKS;

        // End: line extends forward (we'll use Z as forward)
        float endZ = LINE_LENGTH_BLOCKS / MODEL_BLOCKS;
        float endX = LINE_THICKNESS_BLOCKS / MODEL_BLOCKS;

        float xScale = lerp(startXZ, endX, extendU);
        float zScale = lerp(startXZ, endZ, extendU);

        // Flash pulse (optional)
        float flash = 0.0f;
        if (t >= EXTEND_END && t < FLASH_END) {
            float u = (t - EXTEND_END) / (FLASH_END - EXTEND_END);
            flash = (float) Math.sin(clamp01(u) * Math.PI);
        }

        float alpha = 1.0f;
        if (t >= FLASH_END) {
            float u = (t - FLASH_END) / (1.0f - FLASH_END);
            alpha = 1.0f - easeOutCubic(clamp01(u));
        } else if (flash > 0.0f) {
            alpha = 0.92f + 0.08f * flash;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);

        poseStack.pushPose();

        // Glue to ground
        poseStack.translate(0.0, 0.005, 0.0);

        // Face “forward” with entity yaw (so it extends where you spawn it facing)
        // If you don't set yaw on spawn, this doesn't matter much.
        poseStack.mulPose(Axis.YP.rotationDegrees(-entityYaw));

        // **Hard orientation fix** to stop the \ tilt + stop circles reading as lines
        // Order matters.
        poseStack.mulPose(Axis.XP.rotationDegrees(FIX_ROT_X_DEG));
        if (FIX_ROT_Z_DEG != 0.0f) poseStack.mulPose(Axis.ZP.rotationDegrees(FIX_ROT_Z_DEG));
        if (FIX_ROT_Y_DEG != 0.0f) poseStack.mulPose(Axis.YP.rotationDegrees(FIX_ROT_Y_DEG));

        // Anchor: grow forward (positive Z) from the start instead of stretching both ways
        poseStack.translate(0.0, 0.0, (zScale * 0.5f) - (startXZ * 0.5f));

        // Flash swell
        float swell = 1.0f + flash * (0.35f * boom);

        // Scale: ONE instance only
        poseStack.scale(xScale * swell, Y_THICKNESS * (1.0f + 0.10f * flash), zScale * swell);

        super.render(entity, 0.0F, partialTick, poseStack, bufferSource, packedLight);

        poseStack.popPose();

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        poseStack.popPose();
    }

    @Override
    public boolean shouldRender(VoidRingEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        return frustum.isVisible(entity.getBoundingBox().inflate(128.0));
    }

    @Override
    protected int getBlockLightLevel(VoidRingEntity entity, BlockPos pos) { return 15; }

    @Override
    protected int getSkyLightLevel(VoidRingEntity entity, BlockPos pos) { return 15; }

    @Override
    public @Nullable RenderType getRenderType(VoidRingEntity animatable, ResourceLocation texture,
                                              @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float easeOutCubic(float x) {
        float p = 1.0f - x;
        return 1.0f - (p * p * p);
    }

    private static float clamp01(float v) {
        if (v < 0f) return 0f;
        if (v > 1f) return 1f;
        return v;
    }
}
