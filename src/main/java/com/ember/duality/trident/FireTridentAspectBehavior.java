package com.ember.duality.trident;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.item.WeaponStacks;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/**
 * Emberheart — applies Fire and unleashes <b>Molten Impale</b> on every 3rd hit or direct thrown
 * impact (+5.0 Fire damage through i-frames + 2.5-block splash ignite).
 */
public final class FireTridentAspectBehavior implements TridentAspectBehavior {

    public static final FireTridentAspectBehavior INSTANCE = new FireTridentAspectBehavior();

    public static final int FIRE_INTENSITY = 1;
    public static final int FIRE_DURATION_TICKS = 100;
    public static final String MOLTEN_STACK_KEY = "duality_fire_molten";
    public static final int MOLTEN_HITS = 3;
    public static final int MOLTEN_WINDOW_TICKS = 200;
    public static final float MOLTEN_DAMAGE = 5.0f;
    public static final double MOLTEN_RADIUS = 2.5D;
    public static final ResourceLocation FIRE_TRIDENT_ABILITY_ID =
            new ResourceLocation(Duality.MOD_ID, "primordial_trident_fire");

    private FireTridentAspectBehavior() {}

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target) {
        onHit(owner, target, false);
    }

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target, boolean awakened) {
        long now = owner.serverLevel().getGameTime();
        ElementAPI.apply(ElementApplication.fromAbility(
                target,
                ElementIds.FIRE,
                awakened ? 2 : FIRE_INTENSITY,
                awakened ? 140 : FIRE_DURATION_TICKS,
                owner,
                FIRE_TRIDENT_ABILITY_ID));

        int stacks = WeaponStacks.stacks(target, MOLTEN_STACK_KEY, owner.getUUID(), now);
        if (stacks + 1 >= MOLTEN_HITS) {
            WeaponStacks.clear(target, MOLTEN_STACK_KEY, owner.getUUID());
            triggerMoltenImpale(owner, target, awakened);
        } else {
            WeaponStacks.add(target, MOLTEN_STACK_KEY, owner.getUUID(), now, MOLTEN_HITS, MOLTEN_WINDOW_TICKS);
        }
    }

    /** Triggers Molten Impale (+5.0/+8.0 Fire through i-frames + 2.5/3.5-block splash ignite). */
    public static void triggerMoltenImpale(ServerPlayer owner, LivingEntity target, boolean awakened) {
        ServerLevel level = owner.serverLevel();
        float dmg = awakened ? 8.0f : MOLTEN_DAMAGE;
        double rad = awakened ? 3.5D : MOLTEN_RADIUS;
        DualityDamageTypes.through(target, target.damageSources().indirectMagic(owner, owner), dmg);
        AABB box = target.getBoundingBox().inflate(rad);
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> EclipseBladeItem.isDetonatableTarget(owner, e))) {
            near.setSecondsOnFire(awakened ? 5 : 3);
            if (near != target) {
                ElementAPI.apply(ElementApplication.fromAbility(
                        near, ElementIds.FIRE, awakened ? 2 : FIRE_INTENSITY, awakened ? 80 : 60,
                        owner, FIRE_TRIDENT_ABILITY_ID));
            }
        }
        level.sendParticles(ParticleTypes.FLAME,
                target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                6, 0.4, 0.35, 0.4, 0.06);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.7f, awakened ? 1.05f : 0.9f);
        TridentImpactVfxPacket.send(level, target.getX(), target.getY() + 0.35D, target.getZ(),
                TridentAspectRegistry.FIRE.accentColor(), TridentImpactVfxPacket.STYLE_FIRE, awakened);
    }
}
