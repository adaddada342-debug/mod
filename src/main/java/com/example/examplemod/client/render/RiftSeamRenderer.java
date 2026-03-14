package com.example.examplemod.client.render;

import com.example.examplemod.entity.RiftSeamEntity;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

public class RiftSeamRenderer extends EntityRenderer<RiftSeamEntity> {

    public RiftSeamRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(RiftSeamEntity entity) {
        return new ResourceLocation("minecraft", "textures/misc/white.png");
    }
}
