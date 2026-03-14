package com.example.examplemod.mob.client.render;

import com.example.examplemod.mob.entity.MobDebrisEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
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

        poseStack.pushPose();
        poseStack.translate(0.0D, 0.5D, 0.0D);

        float spin = (entity.tickCount + partialTick) * (entity.getDebrisMode().getId() == 0 ? 4.0F : 11.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.mulPose(Axis.XP.rotationDegrees(spin * 0.60F));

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
