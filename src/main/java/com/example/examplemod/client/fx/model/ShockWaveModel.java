package com.example.examplemod.client.fx.model;

import com.example.examplemod.Determinant;
import com.example.examplemod.entity.vfx.DeathRefusalVfxEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class ShockWaveModel extends GeoModel<DeathRefusalVfxEntity> {

    @Override
    public ResourceLocation getModelResource(DeathRefusalVfxEntity animatable) {
        return new ResourceLocation(Determinant.MODID, "geo/entity/shockwave.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(DeathRefusalVfxEntity animatable) {
        return new ResourceLocation(Determinant.MODID, "textures/entity/deathrefusal/shockwave.png");
    }

    @Override
    public ResourceLocation getAnimationResource(DeathRefusalVfxEntity animatable) {
        return new ResourceLocation(Determinant.MODID, "animations/entity/shockwave.animation.json");
    }
}
