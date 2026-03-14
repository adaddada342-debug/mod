package com.example.examplemod.client.render;

import com.example.examplemod.client.model.KnifeActorModel;
import com.example.examplemod.entity.KnifeActorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class KnifeActorRenderer extends GeoEntityRenderer<KnifeActorEntity> {

    public KnifeActorRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new KnifeActorModel());
        this.shadowRadius = 0.0f;
    }

    @Override
    protected void applyRotations(KnifeActorEntity entity, PoseStack poseStack, float ageInTicks, float rotationYaw, float partialTick) {
        // Reset to a known baseline, then apply entity yaw.
        // The "180 - yaw" pattern matches MC's renderer conventions.
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entity.getYRot()));

        // Optional: if you want it to pitch up/down with the camera:
        // poseStack.mulPose(Axis.XP.rotationDegrees(entity.getXRot()));
    }
}
