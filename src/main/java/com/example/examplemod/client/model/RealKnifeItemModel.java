package com.example.examplemod.client.model;

import com.example.examplemod.Determinant;
import com.example.examplemod.common.item.RealKnifeItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class RealKnifeItemModel extends GeoModel<RealKnifeItem> {

    @Override
    public ResourceLocation getModelResource(RealKnifeItem animatable) {
        return new ResourceLocation(Determinant.MODID, "geo/real_knife.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(RealKnifeItem animatable) {
        return new ResourceLocation(Determinant.MODID, "textures/item/real_knife.png");
    }

    @Override
    public ResourceLocation getAnimationResource(RealKnifeItem animatable) {
        return new ResourceLocation(Determinant.MODID, "animations/real_knife.animation.json");
    }
}
