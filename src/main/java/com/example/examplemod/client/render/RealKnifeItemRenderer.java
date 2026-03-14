package com.example.examplemod.client.render;

import com.example.examplemod.client.model.RealKnifeItemModel;
import com.example.examplemod.common.item.RealKnifeItem;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public class RealKnifeItemRenderer extends GeoItemRenderer<RealKnifeItem> {

    public RealKnifeItemRenderer() {
        super(new RealKnifeItemModel());
    }
}
