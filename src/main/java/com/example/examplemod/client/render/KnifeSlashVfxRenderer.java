package com.example.examplemod.client.render;

import com.example.examplemod.Determinant;
import com.example.examplemod.entity.KnifeSlashVfxEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

public class KnifeSlashVfxRenderer extends EntityRenderer<KnifeSlashVfxEntity> {

    private static final ResourceLocation[] FRAMES = new ResourceLocation[] {
            new ResourceLocation(Determinant.MODID, "textures/vfx/knife_slash1.png"),
            new ResourceLocation(Determinant.MODID, "textures/vfx/knife_slash2.png"),
            new ResourceLocation(Determinant.MODID, "textures/vfx/knife_slash3.png"),
            new ResourceLocation(Determinant.MODID, "textures/vfx/knife_slash4.png"),
            new ResourceLocation(Determinant.MODID, "textures/vfx/knife_slash5.png")
    };

    public KnifeSlashVfxRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(KnifeSlashVfxEntity e, float entityYaw, float partialTick,
                       PoseStack pose, MultiBufferSource buffer, int packedLight) {

        // lifetime progress 0..1
        float t = (e.getAge() + partialTick) / (float) KnifeSlashVfxEntity.LIFETIME;
        if (t < 0f) t = 0f;
        if (t > 1f) t = 1f;

        // Fade out near the end (looks nicer, still very visible)
        float alpha = (t < 0.85f) ? 1.0f : (1.0f - ((t - 0.85f) / 0.15f));
        if (alpha < 0f) alpha = 0f;

        pose.pushPose();

        // Billboard to camera
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        pose.mulPose(cam.rotation());

        // Push slightly toward camera to avoid z-fighting
        pose.translate(0.0, 0.0, -0.1);

        // Roll around billboard plane
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(e.getRollDeg()));

        // Scale (still huge for now, tune later)
        float s = e.getScale();
        pose.scale(s, s, s);

        ResourceLocation tex = getTextureLocation(e);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityTranslucent(tex));
        Matrix4f m = pose.last().pose();

        // Big quad (tune later)
        float half = 2.5f;

        // Fullbright so it pops anywhere
        int light = 0xF000F0;

        float r = 1f, g = 1f, b = 1f;

        vc.vertex(m, -half, -half, 0.0f).color(r, g, b, alpha).uv(0f, 1f)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(0, 1, 0).endVertex();
        vc.vertex(m,  half, -half, 0.0f).color(r, g, b, alpha).uv(1f, 1f)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(0, 1, 0).endVertex();
        vc.vertex(m,  half,  half, 0.0f).color(r, g, b, alpha).uv(1f, 0f)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(0, 1, 0).endVertex();
        vc.vertex(m, -half,  half, 0.0f).color(r, g, b, alpha).uv(0f, 0f)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(0, 1, 0).endVertex();

        pose.popPose();

        super.render(e, entityYaw, partialTick, pose, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(KnifeSlashVfxEntity e) {
        int idx = e.getFrameIndex();
        if (idx < 0) idx = 0;
        if (idx >= FRAMES.length) idx = FRAMES.length - 1;
        return FRAMES[idx];
    }

    @Override
    public boolean shouldRender(KnifeSlashVfxEntity entity, Frustum frustum, double x, double y, double z) {
        return true;
    }
}
