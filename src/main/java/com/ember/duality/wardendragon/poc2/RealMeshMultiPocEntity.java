package com.ember.duality.wardendragon.poc2;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The entity half of the complexity POC - POC1's {@code RealMeshPocEntity}
 * with the same deliberate inertness, looping the same existing production
 * clip.
 *
 * <p>WHY {@code WD_PRIMORDIAL_ROAR} again: measured across all 43 clips,
 * every single one animates both DEF_Head and the DEF_Tail_01/05/10/16
 * chain - the roar is the loopable one POC1 already proved, it swings the
 * head (driving the skull, jaw, and both horn chains through the
 * parent-child hierarchy) and whips the tail chain (driving the scutes and
 * crystal). One clip therefore exercises hierarchical propagation, head
 * movement, and tail movement across all seven selected meshes at once.
 *
 * <p>ISOLATION: model/geometry/texture live in {@code duality_poc2}, owned
 * by {@code RealMeshMultiPocModelFactory}. Nothing production reads, writes
 * or depends on any of it; removing the POC is deleting this package, the
 * registration lines and the asset folder.
 */
public class RealMeshMultiPocEntity extends PathfinderMob implements GeoEntity {

    /** One controller, named after the POC so log lines are attributable. */
    public static final String CONTROLLER = "real_mesh_multi_poc";

    /**
     * An existing production clip, referenced by name only - if the file
     * ever renames it, GeckoLib errors at play time and the POC visibly
     * stops moving (fail-loud, not silent).
     */
    private static final RawAnimation ROAR = RawAnimation.begin().thenLoop("WD_PRIMORDIAL_ROAR");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public RealMeshMultiPocEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes();
    }

    @Override
    protected void registerGoals() {
        // Intentionally empty: the POC stands still and roars on repeat.
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, CONTROLLER, 5,
                state -> state.setAndContinue(ROAR)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
