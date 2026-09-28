package com.ember.duality.wardendragon.poc;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The entity half of the real-mesh proof of concept
 * (docs/WardenDragon/REAL_MODEL_PRESERVATION_AUDIT.md, section 15).
 *
 * <p>WHAT THIS CLASS IS. A deliberately inert mob whose only job is to give
 * {@link RealMeshPocModel} something to render and an animation controller
 * something to drive: it plays ONE existing production clip in a loop so the
 * horn's real mesh can be seen following the real {@code DEF_Horn*} bones.
 * No goals, no combat, no state - every one of those would be code written
 * to be deleted, because the POC answers exactly one question: can the
 * production poly mesh reach the screen through the stock renderer.
 *
 * <p>WHY {@code WD_PRIMORDIAL_ROAR}. The POC must prove the mesh follows an
 * <em>existing</em> GeckoLib animation, and no clip animates a horn bone
 * directly (measured across all 43 clips: zero keyframes on any
 * {@code DEF_Horn*} bone). The horn chain hangs off {@code DEF_Head}, and
 * this clip swings the head by 14 degrees - the largest head motion of any
 * loopable action short of the charge impacts - so the horn's silhouette
 * visibly sweeps every pass. The clip is looped so the motion repeats
 * without a second summon; looping a roar is a POC convenience, not a
 * production decision.
 *
 * <p>ISOLATION. The entity lives in the {@code duality} namespace like every
 * other entity, but its model, geometry and texture live in the separate
 * {@code duality_poc} asset namespace that
 * {@link RealMeshPocModelFactory} owns - nothing in the production Warden
 * Dragon path reads, writes or depends on any of it. Removing the POC is
 * deleting this package, the registration lines and the asset folder.
 */
public class RealMeshPocEntity extends PathfinderMob implements GeoEntity {

    /** One controller, named after the POC so log lines are attributable. */
    public static final String CONTROLLER = "real_mesh_poc";

    /**
     * An existing production clip, referenced by name only. If the animation
     * file ever renames it, GeckoLib logs a missing-animation error at play
     * time and the POC visibly stops moving - which is the fail-loud
     * behaviour wanted here, not a silent fallback.
     */
    private static final RawAnimation ROAR = RawAnimation.begin().thenLoop("WD_PRIMORDIAL_ROAR");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public RealMeshPocEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    public static net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder createAttributes() {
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
