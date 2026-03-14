package com.example.examplemod.client.render;

import com.example.examplemod.entity.GrabAnchorEntity;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

public class GrabAnchorRenderer extends EntityRenderer<GrabAnchorEntity> {

    public GrabAnchorRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(GrabAnchorEntity entity) {
        // Never used because we render nothing, but must be non-null.
        return new ResourceLocation("minecraft", "textures/misc/white.png");
    }

    // No render override needed in 1.20.1 if you just want nothing;
    // EntityRenderer's default render does basically nothing unless you draw.
}
