package com.ember.duality.wardendragon.client;

import com.ember.duality.Duality;
import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/**
 * Asset bindings for the Warden Dragon.
 *
 * <p>{@link DefaultedEntityGeoModel} derives all three paths from the single id below, which is why the
 * generated animation file was written to exactly that location rather than somewhere more convenient:
 *
 * <ul>
 *   <li>{@code assets/duality/geo/entity/warden_dragon.geo.json} - <b>does not exist yet (blocker B1)</b></li>
 *   <li>{@code assets/duality/textures/entity/warden_dragon.png} - does not exist yet, and cannot be
 *       painted before the model, because the UV layout comes from cube box-mapping</li>
 *   <li>{@code assets/duality/animations/entity/warden_dragon.animation.json} - <b>exists</b>, 43 clips,
 *       156 timeline events, generated from the locked E4 {@code .blend}</li>
 * </ul>
 *
 * <p>Two of the three are missing, and the one that is present is the one that could be generated: the
 * Blender source is 76 poly meshes and GeckoLib's {@code BakedModelFactory} iterates cubes only, so the
 * geometry has to be authored in Blockbench against the 111 bone names the animations already reference.
 * Head tracking is left off - {@code turnsHead} would rotate a bone this model does not yet declare.
 *
 * === DESIGN BIBLE REFERENCE ===
 * docs/WardenDragon/EXPORT_MAPPING.md §11.1-§11.2 - why the model and texture are hand-authored
 */
public class WardenDragonModel extends DefaultedEntityGeoModel<WardenDragonEntity> {

    public WardenDragonModel() {
        super(new ResourceLocation(Duality.MOD_ID, "warden_dragon"), false);
    }
}
