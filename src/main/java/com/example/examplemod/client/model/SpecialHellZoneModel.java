package com.example.examplemod.client.model;

import com.example.examplemod.Determinant;
import com.example.examplemod.entity.SpecialHellZoneEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class SpecialHellZoneModel extends GeoModel<SpecialHellZoneEntity> {

    private static final ResourceLocation MODEL =
            new ResourceLocation(Determinant.MODID, "geo/special_hell_zone.geo.json");
    private static final ResourceLocation TEXTURE =
            new ResourceLocation(Determinant.MODID, "textures/particle/hell_circle_r3.png");
    private static final ResourceLocation ANIM =
            new ResourceLocation(Determinant.MODID, "animations/special_hell_zone.animation.json");

    @Override
    public ResourceLocation getModelResource(SpecialHellZoneEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(SpecialHellZoneEntity animatable) {
        return TEXTURE; // ✅ your circle texture
    }

    @Override
    public ResourceLocation getAnimationResource(SpecialHellZoneEntity animatable) {
        return ANIM;
    }
}
