package com.example.examplemod.mob.client.render;

import com.example.examplemod.mob.entity.MobMacroChunkEntity;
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

public class MobMacroChunkRenderer extends EntityRenderer<MobMacroChunkEntity> {

    private final BlockRenderDispatcher blockRenderer;

    public MobMacroChunkRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blockRenderer = context.getBlockRenderDispatcher();
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(MobMacroChunkEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        BlockState primary = entity.getPrimaryBlockState();
        if (primary.isAir() || primary.getRenderShape() != RenderShape.MODEL) {
            return;
        }

        BlockState secondary = entity.getSecondaryBlockState();
        BlockState accent = entity.getAccentBlockState();
        int cellsX = Mth.clamp((int) Math.ceil(entity.getLogicalSizeX() / 2.5D), 1, 4);
        int cellsY = Mth.clamp((int) Math.ceil(entity.getLogicalSizeY() / 2.25D), 1, 4);
        int cellsZ = Mth.clamp((int) Math.ceil(entity.getLogicalSizeZ() / 2.5D), 1, 4);
        float spacing = 0.90F;
        float overallScale = 0.92F + Math.min(1.25F, (float) Math.cbrt(entity.getMassBlockCount()) * 0.10F);
        float spin = (entity.tickCount + partialTick) * (entity.isAutonomous() ? 0.6F : 1.2F);

        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() * 0.35D, 0.0D);
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.mulPose(Axis.XP.rotationDegrees(spin * 0.4F));
        poseStack.scale(overallScale, overallScale, overallScale);

        float offsetX = -((cellsX - 1) * spacing) * 0.5F;
        float offsetY = -((cellsY - 1) * spacing) * 0.5F;
        float offsetZ = -((cellsZ - 1) * spacing) * 0.5F;

        for (int y = 0; y < cellsY; y++) {
            for (int x = 0; x < cellsX; x++) {
                for (int z = 0; z < cellsZ; z++) {
                    BlockState renderState = selectBlockState(entity, primary, secondary, accent, x, y, z);
                    if (renderState.isAir() || renderState.getRenderShape() != RenderShape.MODEL) {
                        continue;
                    }

                    poseStack.pushPose();
                    poseStack.translate(offsetX + (x * spacing), offsetY + (y * spacing), offsetZ + (z * spacing));
                    poseStack.translate(-0.5D, -0.5D, -0.5D);
                    blockRenderer.renderSingleBlock(renderState, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY);
                    poseStack.popPose();
                }
            }
        }

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(MobMacroChunkEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }

    private static BlockState selectBlockState(MobMacroChunkEntity entity, BlockState primary,
                                               BlockState secondary, BlockState accent,
                                               int x, int y, int z) {
        int hash = Math.floorMod((x * 31) + (y * 17) + (z * 13) + entity.getId(), 11);
        if (!accent.isAir() && hash == 0) {
            return accent;
        }
        if (!secondary.isAir() && hash <= 3) {
            return secondary;
        }
        return primary;
    }
}
