package com.ember.duality.wardendragon.g1;

import com.ember.duality.wardendragon.poc2.RealMeshMultiPocEntity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** Inert development entity for pre-activation G1 weighted-mesh validation. */
public final class WardenDragonG1PreviewEntity extends RealMeshMultiPocEntity {
    public WardenDragonG1PreviewEntity(
            EntityType<? extends WardenDragonG1PreviewEntity> type, Level level) {
        super(type, level);
    }
}
