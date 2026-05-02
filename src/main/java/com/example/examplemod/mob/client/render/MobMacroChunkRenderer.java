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
    private static final int MAX_RENDER_BUDGET = 320;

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
        float spin = getSpin(entity, partialTick, profile.massRoot(), profile.archetype());
        float tick = entity.tickCount + partialTick;
        float holdPulse = entity.isHeldState() ? (0.018F + (profile.massRoot() * 0.002F)) * Mth.sin((tick * 0.08F) + entity.getId()) : 0.0F;
        float launchLean = entity.getMacroMode() == com.example.examplemod.mob.entity.MobMacroChunkMode.LAUNCH
                ? Math.min(16.0F, (float) entity.getDeltaMovement().length() * 9.0F)
                : 0.0F;
        float verticalStretch = entity.getMacroMode() == com.example.examplemod.mob.entity.MobMacroChunkMode.RISE ? 0.04F : 0.0F;

        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() * 0.30D, 0.0D);
        poseStack.mulPose(Axis.YP.rotationDegrees((spin * profile.yawFactor()) + launchLean));
        poseStack.mulPose(Axis.ZP.rotationDegrees((spin * profile.rollFactor()) + (holdPulse * 16.0F)));
        poseStack.mulPose(Axis.XP.rotationDegrees((spin * profile.pitchFactor()) + (launchLean * 0.45F)));
        poseStack.scale(profile.overallScale() * (1.0F + holdPulse), profile.overallScale() * (1.0F + verticalStretch), profile.overallScale() * (1.0F + holdPulse));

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

                    double jitter = cell.surface() ? profile.jitter() : profile.jitter() * 0.45D;
                    poseStack.pushPose();
                    poseStack.translate(
                            offsetX + (x * profile.spacing()) + (sampleNoise(entity, x, y, z, 11) * jitter),
                            offsetY + (y * profile.spacing()) + (sampleNoise(entity, x, y, z, 17) * jitter * 0.52D),
                            offsetZ + (z * profile.spacing()) + (sampleNoise(entity, x, y, z, 23) * jitter)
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
        VisualArchetype archetype = resolveArchetype(entity, massRoot);

        double xMultiplier = switch (archetype) {
            case DEBRIS -> 0.72D;
            case HEAVY_CHUNK -> 0.84D;
            case SLAB -> 0.92D;
            case COLUMN -> 0.62D;
            case ROOTED_LANDMASS -> 0.98D;
        };
        double yMultiplier = switch (archetype) {
            case DEBRIS -> 0.82D;
            case HEAVY_CHUNK -> 0.88D;
            case SLAB -> 0.58D;
            case COLUMN -> 0.98D;
            case ROOTED_LANDMASS -> 0.82D;
        };
        double zMultiplier = switch (archetype) {
            case DEBRIS -> 0.72D;
            case HEAVY_CHUNK -> 0.84D;
            case SLAB -> 0.88D;
            case COLUMN -> 0.62D;
            case ROOTED_LANDMASS -> 0.96D;
        };

        int cellsX = Mth.clamp((int) Math.ceil(entity.getLogicalSizeX() * xMultiplier), 1, 18);
        int cellsY = Mth.clamp((int) Math.ceil(entity.getLogicalSizeY() * yMultiplier), 1, 14);
        int cellsZ = Mth.clamp((int) Math.ceil(entity.getLogicalSizeZ() * zMultiplier), 1, 18);

        int targetBudgetBase = 18
                + Mth.floor(massRoot * 20.0F)
                + Mth.floor(entity.getLogicalMaxSpan() * 2.0F)
                + switch (archetype) {
                    case SLAB -> 16;
                    case COLUMN -> 14;
                    case ROOTED_LANDMASS -> 30;
                    default -> 0;
                };
        int targetBudget = preset.profile().scaleRenderCells(targetBudgetBase, MIN_RENDER_BUDGET, MAX_RENDER_BUDGET);
        int totalCells = cellsX * cellsY * cellsZ;
        if (totalCells > targetBudget) {
            double reduction = Math.cbrt(targetBudget / (double) totalCells);
            cellsX = Mth.clamp((int) Math.round(cellsX * reduction), 1, 18);
            cellsY = Mth.clamp((int) Math.round(cellsY * reduction), 1, 14);
            cellsZ = Mth.clamp((int) Math.round(cellsZ * reduction), 1, 18);
        }

        float spacing = switch (archetype) {
            case DEBRIS -> 0.78F;
            case HEAVY_CHUNK -> 0.82F;
            case SLAB -> 0.88F;
            case COLUMN -> 0.84F;
            case ROOTED_LANDMASS -> 0.90F;
        };
        spacing += Math.min(0.18F, entity.getLogicalMaxSpan() * 0.013F);

        float overallScale = switch (archetype) {
            case DEBRIS -> 0.96F;
            case HEAVY_CHUNK -> 1.06F;
            case SLAB -> 1.18F;
            case COLUMN -> 1.10F;
            case ROOTED_LANDMASS -> 1.28F;
        };
        overallScale += Math.min(1.55F, (massRoot * 0.10F) + (entity.getLogicalMaxSpan() * 0.028F));

        float jitter = switch (archetype) {
            case DEBRIS -> entity.isAutonomous() ? 0.10F : 0.08F;
            case HEAVY_CHUNK -> entity.isAutonomous() ? 0.08F : 0.06F;
            case SLAB -> entity.isAutonomous() ? 0.07F : 0.05F;
            case COLUMN -> entity.isAutonomous() ? 0.06F : 0.04F;
            case ROOTED_LANDMASS -> entity.isAutonomous() ? 0.07F : 0.05F;
        };

        float yawFactor = switch (archetype) {
            case DEBRIS -> 1.00F;
            case HEAVY_CHUNK -> 0.84F;
            case SLAB -> 0.62F;
            case COLUMN -> 0.48F;
            case ROOTED_LANDMASS -> 0.56F;
        };
        float rollFactor = switch (archetype) {
            case DEBRIS -> entity.isAutonomous() ? 0.24F : 0.18F;
            case HEAVY_CHUNK -> entity.isAutonomous() ? 0.18F : 0.12F;
            case SLAB -> entity.isAutonomous() ? 0.12F : 0.08F;
            case COLUMN -> entity.isAutonomous() ? 0.10F : 0.06F;
            case ROOTED_LANDMASS -> entity.isAutonomous() ? 0.16F : 0.09F;
        };
        float pitchFactor = switch (archetype) {
            case DEBRIS -> entity.isAutonomous() ? 0.18F : 0.14F;
            case HEAVY_CHUNK -> entity.isAutonomous() ? 0.14F : 0.10F;
            case SLAB -> entity.isAutonomous() ? 0.08F : 0.06F;
            case COLUMN -> entity.isAutonomous() ? 0.07F : 0.05F;
            case ROOTED_LANDMASS -> entity.isAutonomous() ? 0.12F : 0.08F;
        };

        return new RenderProfile(cellsX, cellsY, cellsZ, spacing, overallScale, jitter, massRoot, archetype, yawFactor, rollFactor, pitchFactor);
    }

    private static CellProfile evaluateCell(MobMacroChunkEntity entity, int x, int y, int z, RenderProfile profile) {
        double nx = normalizeAxis(x, profile.cellsX());
        double ny = normalizeAxis(y, profile.cellsY());
        double nz = normalizeAxis(z, profile.cellsZ());
        double horizontal = (nx * nx) + (nz * nz);
        double noise = sampleNoise(entity, x, y, z, 0) * 0.08D;

        return switch (profile.archetype()) {
            case DEBRIS -> evaluateDebrisCell(entity, profile, x, y, z, nx, ny, nz, horizontal, noise);
            case HEAVY_CHUNK -> evaluateHeavyChunkCell(entity, profile, x, y, z, nx, ny, nz, horizontal, noise);
            case SLAB -> evaluateSlabCell(entity, profile, x, y, z, nx, ny, nz, horizontal, noise);
            case COLUMN -> evaluateColumnCell(entity, profile, x, y, z, nx, ny, nz, horizontal, noise);
            case ROOTED_LANDMASS -> evaluateRootedCell(entity, profile, x, y, z, nx, ny, nz, horizontal, noise);
        };
    }

    private static CellProfile evaluateDebrisCell(MobMacroChunkEntity entity,
                                                  RenderProfile profile,
                                                  int x,
                                                  int y,
                                                  int z,
                                                  double nx,
                                                  double ny,
                                                  double nz,
                                                  double horizontal,
                                                  double noise) {
        double radial = horizontal + (ny * ny * 1.12D) - noise;
        if (radial > 1.08D) {
            return CellProfile.HIDDEN;
        }
        boolean core = radial <= 0.88D;
        int shellHash = Math.floorMod((x * 31) + (y * 17) + (z * 13) + entity.getId(), entity.isAutonomous() ? 4 : 5);
        if (!core && shellHash == 0) {
            return CellProfile.HIDDEN;
        }
        boolean surface = !core || radial > 0.74D || isBoundary(x, y, z, profile);
        boolean topSurface = surface && y >= Math.max(0, profile.cellsY() - 2);
        return new CellProfile(true, surface, topSurface);
    }

    private static CellProfile evaluateHeavyChunkCell(MobMacroChunkEntity entity,
                                                      RenderProfile profile,
                                                      int x,
                                                      int y,
                                                      int z,
                                                      double nx,
                                                      double ny,
                                                      double nz,
                                                      double horizontal,
                                                      double noise) {
        double upper = Math.max(0.0D, ny + 0.08D);
        double lower = Math.max(0.0D, -(ny + 0.08D));
        double body = (horizontal * 0.90D) + (upper * upper * 0.86D) + (lower * lower * 1.02D) - noise;
        if (body > 1.12D) {
            return CellProfile.HIDDEN;
        }
        boolean core = body <= 0.92D;
        boolean surface = !core || body > 0.76D || isBoundary(x, y, z, profile);
        boolean topSurface = surface && y >= Math.max(0, profile.cellsY() - 2);
        return new CellProfile(true, surface, topSurface);
    }

    private static CellProfile evaluateSlabCell(MobMacroChunkEntity entity,
                                                RenderProfile profile,
                                                int x,
                                                int y,
                                                int z,
                                                double nx,
                                                double ny,
                                                double nz,
                                                double horizontal,
                                                double noise) {
        double upper = Math.max(0.0D, ny + 0.16D);
        double lower = Math.max(0.0D, -(ny + 0.02D));
        double slab = (horizontal * 0.76D) + (upper * upper * 0.70D) + (lower * lower * 1.75D) - noise;
        boolean hangingTooth = y < (profile.cellsY() / 2) && horizontal < 0.42D && lower < 1.18D
                && Math.abs(nx) + Math.abs(nz) < 1.08D
                && sampleNoise(entity, x, y, z, 29) > -0.25D;
        if (slab > 1.06D && !hangingTooth) {
            return CellProfile.HIDDEN;
        }
        boolean core = slab <= 0.88D && !hangingTooth;
        boolean surface = !core || y >= Math.max(0, profile.cellsY() - 2) || y <= 1 || isBoundary(x, y, z, profile);
        boolean topSurface = y >= Math.max(0, profile.cellsY() - 2);
        return new CellProfile(true, surface, topSurface);
    }

    private static CellProfile evaluateColumnCell(MobMacroChunkEntity entity,
                                                  RenderProfile profile,
                                                  int x,
                                                  int y,
                                                  int z,
                                                  double nx,
                                                  double ny,
                                                  double nz,
                                                  double horizontal,
                                                  double noise) {
        double shaft = (horizontal * 1.42D) + (ny * ny * 0.48D) - noise;
        boolean cap = y >= Math.max(0, profile.cellsY() - 2) && horizontal <= 0.95D;
        boolean flare = y <= 1 && horizontal <= 0.92D;
        if (shaft > 1.04D && !cap && !flare) {
            return CellProfile.HIDDEN;
        }
        boolean core = shaft <= 0.82D && !cap && !flare;
        boolean surface = !core || isBoundary(x, y, z, profile);
        boolean topSurface = cap || y >= Math.max(0, profile.cellsY() - 2);
        return new CellProfile(true, surface, topSurface);
    }

    private static CellProfile evaluateRootedCell(MobMacroChunkEntity entity,
                                                  RenderProfile profile,
                                                  int x,
                                                  int y,
                                                  int z,
                                                  double nx,
                                                  double ny,
                                                  double nz,
                                                  double horizontal,
                                                  double noise) {
        double upper = Math.max(0.0D, ny + 0.18D);
        double lower = Math.max(0.0D, -(ny + 0.02D));
        double crown = (horizontal * 0.68D) + (upper * upper * 0.82D) + (lower * lower * 1.18D) - noise;
        boolean root = y < (profile.cellsY() / 2)
                && lower < 1.12D
                && (((Math.abs(nx) < 0.26D) && (Math.abs(nz) < 0.88D))
                || ((Math.abs(nz) < 0.26D) && (Math.abs(nx) < 0.88D)))
                && sampleNoise(entity, x, y, z, 41) > -0.38D;
        if (crown > 1.10D && !root) {
            return CellProfile.HIDDEN;
        }
        boolean core = crown <= 0.90D && !root;
        boolean surface = !core || root || y >= Math.max(0, profile.cellsY() - 2) || y <= 1 || isBoundary(x, y, z, profile);
        boolean topSurface = y >= Math.max(0, profile.cellsY() - 2);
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

    private static VisualArchetype resolveArchetype(MobMacroChunkEntity entity, float massRoot) {
        if (entity.getMassBlockCount() <= 18 || entity.getLogicalMaxSpan() <= 2) {
            return VisualArchetype.DEBRIS;
        }

        double horizontal = (entity.getLogicalSizeX() + entity.getLogicalSizeZ()) * 0.5D;
        double vertical = entity.getLogicalSizeY();
        if (entity.isAutonomous() && (massRoot >= 4.2F || horizontal >= 6.0D)) {
            return VisualArchetype.ROOTED_LANDMASS;
        }
        if (vertical >= horizontal * 1.18D) {
            return VisualArchetype.COLUMN;
        }
        if (horizontal >= vertical * 1.65D) {
            return massRoot >= 4.6F || horizontal >= 7.0D ? VisualArchetype.ROOTED_LANDMASS : VisualArchetype.SLAB;
        }
        if (massRoot >= 4.8F || entity.getLogicalMaxSpan() >= 7) {
            return entity.isAutonomous() ? VisualArchetype.ROOTED_LANDMASS : VisualArchetype.HEAVY_CHUNK;
        }
        return VisualArchetype.HEAVY_CHUNK;
    }

    private static float getSpin(MobMacroChunkEntity entity, float partialTick, float massRoot, VisualArchetype archetype) {
        float tick = entity.tickCount + partialTick;
        float baseRate = switch (archetype) {
            case DEBRIS -> entity.isAutonomous() ? 0.26F : 0.34F;
            case HEAVY_CHUNK -> entity.isAutonomous() ? 0.20F : 0.26F;
            case SLAB -> entity.isAutonomous() ? 0.13F : 0.18F;
            case COLUMN -> entity.isAutonomous() ? 0.10F : 0.14F;
            case ROOTED_LANDMASS -> entity.isAutonomous() ? 0.16F : 0.19F;
        };
        float damping = Mth.clamp(1.16F - (massRoot * 0.08F), 0.36F, 1.12F);
        return tick * baseRate * damping * 18.0F;
    }

    private static boolean isBoundary(int x, int y, int z, RenderProfile profile) {
        return x == 0 || y == 0 || z == 0
                || x == (profile.cellsX() - 1)
                || y == (profile.cellsY() - 1)
                || z == (profile.cellsZ() - 1);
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

    private enum VisualArchetype {
        DEBRIS,
        HEAVY_CHUNK,
        SLAB,
        COLUMN,
        ROOTED_LANDMASS
    }

    private record RenderProfile(int cellsX,
                                 int cellsY,
                                 int cellsZ,
                                 float spacing,
                                 float overallScale,
                                 float jitter,
                                 float massRoot,
                                 VisualArchetype archetype,
                                 float yawFactor,
                                 float rollFactor,
                                 float pitchFactor) {}

    private record CellProfile(boolean render, boolean surface, boolean topSurface) {
        private static final CellProfile HIDDEN = new CellProfile(false, false, false);
    }
}
