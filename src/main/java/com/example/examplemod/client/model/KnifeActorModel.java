package com.example.examplemod.client.model;

import com.example.examplemod.Determinant;
import com.example.examplemod.entity.KnifeActorEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

public class KnifeActorModel extends DefaultedEntityGeoModel<KnifeActorEntity> {

    public KnifeActorModel() {
        // This automatically maps to:
        // geo/knife_actor.geo.json
        // animations/knife_actor.animation.json
        super(new ResourceLocation(Determinant.MODID, "knife_actor"));
    }

    @Override
    public ResourceLocation getTextureResource(KnifeActorEntity animatable) {
        return new ResourceLocation(Determinant.MODID, "textures/entity/knife_actor.png");
    }
}
