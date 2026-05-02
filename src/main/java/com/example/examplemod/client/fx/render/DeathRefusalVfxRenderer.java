package com.example.examplemod.client.fx.render;

import com.example.examplemod.client.fx.model.DeathRefusalSphereModel;
import com.example.examplemod.client.fx.render.layer.DustCloudLayer;
import com.example.examplemod.client.fx.render.layer.EnergySpikeLayer;
import com.example.examplemod.client.fx.render.layer.ExplosionPillarLayer;
import com.example.examplemod.client.fx.render.layer.ShockWaveLayer;
import com.example.examplemod.entity.vfx.DeathRefusalVfxEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class DeathRefusalVfxRenderer extends GeoEntityRenderer<DeathRefusalVfxEntity> {

    private static final double MAX_RENDER_DISTANCE = 512.0;

    // Model compensation
    private static final float GLOBAL_SCALE = 4.0f;

    // 4 * 12.5 ≈ 50 blocks
    private static final float MAX_ENTITY_SCALE = 12.5f;

    public DeathRefusalVfxRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DeathRefusalSphereModel());

        this.addRenderLayer(new ExplosionPillarLayer(this));
        this.addRenderLayer(new EnergySpikeLayer(this));
        this.addRenderLayer(new DustCloudLayer(this, false));
        this.addRenderLayer(new DustCloudLayer(this, true, 2.7f, 0.42f, 2.1f, 1.3f));
        this.addRenderLayer(new ShockWaveLayer(this));
    }

    @Override
    public void render(DeathRefusalVfxEntity entity,
                       float entityYaw,
                       float partialTick,
                       PoseStack poseStack,
                       MultiBufferSource bufferSource,
                       int packedLight) {

        poseStack.pushPose();

        // Base model scale
        poseStack.scale(GLOBAL_SCALE, GLOBAL_SCALE, GLOBAL_SCALE);

        // Controlled expansion
        float s = Math.min(entity.getScale(), MAX_ENTITY_SCALE);
        poseStack.scale(s, s, s);

        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);

        poseStack.popPose();
    }

    @Override
    public RenderType getRenderType(DeathRefusalVfxEntity entity,
                                    ResourceLocation texture,
                                    MultiBufferSource bufferSource,
                                    float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public boolean shouldRender(DeathRefusalVfxEntity entity, Frustum frustum,
                                double camX, double camY, double camZ) {
        double max = MAX_RENDER_DISTANCE;
        return entity.distanceToSqr(camX, camY, camZ) <= (max * max);
    }
}
