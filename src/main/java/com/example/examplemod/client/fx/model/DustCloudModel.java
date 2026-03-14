package com.example.examplemod.client.fx.model;

import com.example.examplemod.Determinant;
import com.example.examplemod.entity.vfx.DeathRefusalVfxEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class DustCloudModel extends GeoModel<DeathRefusalVfxEntity> {

    private final boolean variant2;

    public DustCloudModel(boolean variant2) {
        this.variant2 = variant2;
    }

    @Override
    public ResourceLocation getModelResource(DeathRefusalVfxEntity animatable) {
        return new ResourceLocation(
                Determinant.MODID,
                variant2 ? "geo/entity/dustcloud2.geo.json" : "geo/entity/dustcloud.geo.json"
        );
    }

    @Override
    public ResourceLocation getTextureResource(DeathRefusalVfxEntity animatable) {
        return new ResourceLocation(
                Determinant.MODID,
                variant2 ? "textures/entity/deathrefusal/dustcloud2.png" : "textures/entity/deathrefusal/dustcloud.png"
        );
    }

    @Override
    public ResourceLocation getAnimationResource(DeathRefusalVfxEntity animatable) {
        // If your dust cloud has no animation file, you can return a dummy or reuse another.
        // If you do have one, point it here.
        return new ResourceLocation(Determinant.MODID, "animations/entity/dustcloud.animation.json");
    }
}
