package com.example.examplemod.client.model;

import com.example.examplemod.Determinant;
import com.example.examplemod.entity.VoidRingEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class VoidRingModel extends GeoModel<VoidRingEntity> {

    @Override
    public ResourceLocation getModelResource(VoidRingEntity animatable) {
        return new ResourceLocation(Determinant.MODID, "geo/void_ring.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(VoidRingEntity animatable) {
        return new ResourceLocation(Determinant.MODID, "textures/entity/void_ring.png");
    }

    @Override
    public ResourceLocation getAnimationResource(VoidRingEntity animatable) {
        return null; // we scale in code
    }
}
