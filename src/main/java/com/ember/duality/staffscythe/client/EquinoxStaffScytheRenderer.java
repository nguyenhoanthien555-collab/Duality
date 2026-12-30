package com.ember.duality.staffscythe.client;

import com.ember.duality.staffscythe.EquinoxStaffScytheItem;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class EquinoxStaffScytheRenderer extends GeoItemRenderer<EquinoxStaffScytheItem> {

    public EquinoxStaffScytheRenderer() {
        super(new EquinoxStaffScytheGeoModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }
}
