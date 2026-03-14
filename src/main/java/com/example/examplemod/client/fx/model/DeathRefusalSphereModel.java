package com.example.examplemod.client.fx.model;

import com.example.examplemod.Determinant;
import com.example.examplemod.entity.vfx.DeathRefusalVfxEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class DeathRefusalSphereModel extends GeoModel<DeathRefusalVfxEntity> {

    @Override
    public ResourceLocation getModelResource(DeathRefusalVfxEntity animatable) {
        return new ResourceLocation(Determinant.MODID, "geo/entity/deathrefusalexplosion.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(DeathRefusalVfxEntity animatable) {
        return new ResourceLocation(Determinant.MODID, "textures/entity/deathrefusalexplosion.png");
    }

    @Override
    public ResourceLocation getAnimationResource(DeathRefusalVfxEntity animatable) {
        // sphere is code-scaled; no animation needed
        return null;
    }
}