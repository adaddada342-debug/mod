package com.example.examplemod.mob.client.render;

import com.example.examplemod.mob.entity.MobDebrisEntity;
import com.example.examplemod.mob.entity.MobDebrisMode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

public class MobDebrisRenderer extends EntityRenderer<MobDebrisEntity> {

    private final BlockRenderDispatcher blockRenderer;

    public MobDebrisRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blockRenderer = context.getBlockRenderDispatcher();
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(MobDebrisEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        BlockState state = entity.getStoredBlockState();
        if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) {
            return;
        }

        MobDebrisMode mode = entity.getDebrisMode();
        float tick = entity.tickCount + partialTick;
        float speed = (float) entity.getDeltaMovement().length();
        float spin = tick * switch (mode) {
            case ORBIT -> 4.2F;
            case SUSPEND -> 2.6F;
            case LAUNCH -> 12.5F;
            case FALL -> 7.2F;
        };
        float scale = switch (mode) {
            case ORBIT -> 0.92F + (0.04F * Mth.sin((tick * 0.12F) + entity.getId()));
            case SUSPEND -> 1.04F + (0.06F * Mth.sin((tick * 0.08F) + entity.getId()));
            case LAUNCH -> 0.98F + Math.min(0.18F, speed * 0.18F);
            case FALL -> 0.94F;
        };

        poseStack.pushPose();
        poseStack.translate(0.0D, 0.5D, 0.0D);
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.mulPose(Axis.XP.rotationDegrees(spin * (mode == MobDebrisMode.SUSPEND ? 0.34F : 0.60F)));
        poseStack.mulPose(Axis.ZP.rotationDegrees(spin * (mode == MobDebrisMode.LAUNCH ? 0.48F : 0.22F)));
        poseStack.scale(scale, scale, scale);

        poseStack.translate(-0.5D, -0.5D, -0.5D);
        blockRenderer.renderSingleBlock(state, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(MobDebrisEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}