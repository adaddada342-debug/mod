package com.example.examplemod.mob.client.render;

import com.example.examplemod.mob.capability.MobCapabilities;
import com.example.examplemod.mob.entity.MobMacroChunkEntity;
import com.example.examplemod.mob.quality.MobQualityPreset;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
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

    private static final int MIN_RENDER_BUDGET = 18;
    private static final int MAX_RENDER_BUDGET = 220;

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
        RenderProfile profile = buildProfile(entity, resolveQualityPreset());
        float spin = getSpin(entity, partialTick, profile.massRoot());

        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() * 0.30D, 0.0D);
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.mulPose(Axis.ZP.rotationDegrees(spin * (entity.isAutonomous() ? 0.20F : 0.14F)));
        poseStack.mulPose(Axis.XP.rotationDegrees(spin * (entity.isAutonomous() ? 0.14F : 0.18F)));
        poseStack.scale(profile.overallScale(), profile.overallScale(), profile.overallScale());

        float offsetX = -((profile.cellsX() - 1) * profile.spacing()) * 0.5F;
        float offsetY = -((profile.cellsY() - 1) * profile.spacing()) * 0.5F;
        float offsetZ = -((profile.cellsZ() - 1) * profile.spacing()) * 0.5F;
        int rendered = 0;

        for (int y = 0; y < profile.cellsY(); y++) {
            for (int x = 0; x < profile.cellsX(); x++) {
                for (int z = 0; z < profile.cellsZ(); z++) {
                    CellProfile cell = evaluateCell(entity, x, y, z, profile);
                    if (!cell.render()) {
                        continue;
                    }

                    BlockState renderState = selectBlockState(entity, primary, secondary, accent, x, y, z, cell.surface(), cell.topSurface());
                    if (renderState.isAir() || renderState.getRenderShape() != RenderShape.MODEL) {
                        continue;
                    }

                    poseStack.pushPose();
                    poseStack.translate(
                            offsetX + (x * profile.spacing()) + (sampleNoise(entity, x, y, z, 11) * profile.jitter()),
                            offsetY + (y * profile.spacing()) + (sampleNoise(entity, x, y, z, 17) * profile.jitter() * 0.55D),
                            offsetZ + (z * profile.spacing()) + (sampleNoise(entity, x, y, z, 23) * profile.jitter())
                    );
                    poseStack.translate(-0.5D, -0.5D, -0.5D);
                    blockRenderer.renderSingleBlock(renderState, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY);
                    poseStack.popPose();
                    rendered++;
                }
            }
        }

        if (rendered <= 0) {
            poseStack.pushPose();
            poseStack.translate(-0.5D, -0.5D, -0.5D);
            blockRenderer.renderSingleBlock(primary, poseStack, buffer, packedLight, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(MobMacroChunkEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }

    private static RenderProfile buildProfile(MobMacroChunkEntity entity, MobQualityPreset preset) {
        float massRoot = (float) Math.cbrt(Math.max(1, entity.getMassBlockCount()));
        int cellsX = Mth.clamp((int) Math.ceil(entity.getLogicalSizeX() * 0.72D), 1, 14);
        int cellsY = Mth.clamp((int) Math.ceil(entity.getLogicalSizeY() * 0.82D), 1, 11);
        int cellsZ = Mth.clamp((int) Math.ceil(entity.getLogicalSizeZ() * 0.72D), 1, 14);

        int targetBudgetBase = 18 + Mth.floor(massRoot * 18.0F) + Mth.floor(entity.getLogicalMaxSpan() * 1.4F);
        int targetBudget = preset.profile().scaleRenderCells(targetBudgetBase, MIN_RENDER_BUDGET, MAX_RENDER_BUDGET);
        int totalCells = cellsX * cellsY * cellsZ;
        if (totalCells > targetBudget) {
            double reduction = Math.cbrt(targetBudget / (double) totalCells);
            cellsX = Mth.clamp((int) Math.round(cellsX * reduction), 1, 14);
            cellsY = Mth.clamp((int) Math.round(cellsY * reduction), 1, 11);
            cellsZ = Mth.clamp((int) Math.round(cellsZ * reduction), 1, 14);
        }

        float spacing = 0.78F + Math.min(0.18F, entity.getLogicalMaxSpan() * 0.014F);
        float overallScale = 0.92F + Math.min(1.60F, (massRoot * 0.09F) + (entity.getLogicalMaxSpan() * 0.032F));
        float jitter = entity.isAutonomous() ? 0.11F : 0.08F;
        return new RenderProfile(cellsX, cellsY, cellsZ, spacing, overallScale, jitter, massRoot);
    }

    private static CellProfile evaluateCell(MobMacroChunkEntity entity, int x, int y, int z, RenderProfile profile) {
        double nx = normalizeAxis(x, profile.cellsX());
        double ny = normalizeAxis(y, profile.cellsY()) * 1.12D;
        double nz = normalizeAxis(z, profile.cellsZ());
        double radial = (nx * nx) + (ny * ny * 1.08D) + (nz * nz);
        double fillNoise = sampleNoise(entity, x, y, z, 0);
        double shellNoise = sampleNoise(entity, x, y, z, 5);
        boolean core = radial <= (0.92D + (fillNoise * 0.12D));
        boolean shell = radial <= (1.08D + (shellNoise * 0.09D));
        if (!shell) {
            return CellProfile.HIDDEN;
        }

        int shellHash = Math.floorMod((x * 31) + (y * 17) + (z * 13) + entity.getId(), entity.isAutonomous() ? 4 : 5);
        boolean render = core || shellHash != 0;
        if (!render) {
            return CellProfile.HIDDEN;
        }

        boolean surface = !core || radial > 0.78D || x == 0 || y == 0 || z == 0
                || x == (profile.cellsX() - 1) || y == (profile.cellsY() - 1) || z == (profile.cellsZ() - 1);
        boolean topSurface = surface && y >= Math.max(0, profile.cellsY() - 2);
        return new CellProfile(true, surface, topSurface);
    }

    private static MobQualityPreset resolveQualityPreset() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return MobQualityPreset.MEDIUM;
        }
        return minecraft.player.getCapability(MobCapabilities.MOB_PLAYER_DATA)
                .resolve()
                .map(data -> data.getQualityPreset())
                .orElse(MobQualityPreset.MEDIUM);
    }

    private static float getSpin(MobMacroChunkEntity entity, float partialTick, float massRoot) {
        float tick = entity.tickCount + partialTick;
        float baseRate = entity.isAutonomous() ? 0.24F : 0.34F;
        float damping = Mth.clamp(1.18F - (massRoot * 0.08F), 0.45F, 1.15F);
        return tick * baseRate * damping * 18.0F;
    }

    private static double normalizeAxis(int index, int cellCount) {
        if (cellCount <= 1) {
            return 0.0D;
        }
        return ((index / (double) (cellCount - 1)) * 2.0D) - 1.0D;
    }

    private static double sampleNoise(MobMacroChunkEntity entity, int x, int y, int z, int salt) {
        int hash = entity.getId();
        hash = (hash * 31) + (x * 7349);
        hash = (hash * 31) + (y * 1933);
        hash = (hash * 31) + (z * 9151);
        hash = (hash * 31) + salt;
        hash ^= (hash >>> 13);
        hash *= 1274126177;
        return ((hash & 1023) / 511.5D) - 1.0D;
    }

    private static BlockState selectBlockState(MobMacroChunkEntity entity, BlockState primary,
                                               BlockState secondary, BlockState accent,
                                               int x, int y, int z, boolean surface, boolean topSurface) {
        int hash = Math.floorMod((x * 31) + (y * 17) + (z * 13) + entity.getId(), 11);
        if (!accent.isAir() && topSurface && hash <= 3) {
            return accent;
        }
        if (!secondary.isAir() && (surface || hash <= 2)) {
            return secondary;
        }
        return primary;
    }

    private record RenderProfile(int cellsX,
                                 int cellsY,
                                 int cellsZ,
                                 float spacing,
                                 float overallScale,
                                 float jitter,
                                 float massRoot) {}

    private record CellProfile(boolean render, boolean surface, boolean topSurface) {
        private static final CellProfile HIDDEN = new CellProfile(false, false, false);
    }
}
