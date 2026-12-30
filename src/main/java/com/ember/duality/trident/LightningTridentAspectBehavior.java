package com.ember.duality.trident;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;

import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.item.WeaponStacks;

/**
 * Stormcall, the third Aspect: a gated discharge identity distinct from Tideborn's incidental arc.
 *
 * <p>THE PASSIVE. Every hit — melee or thrown — applies the canonical Lightning affliction at
 * intensity 1 for the registry's own 80-tick default, through the one pipeline elemental state is
 * allowed to change through. {@code LightningBehavior} owns the periodic shock damage and
 * {@code ReactionManager} owns any reaction the application publishes (electro-charged against
 * Water, overcharge, magnetize, aurora, void current); nothing here duplicates either system.
 *
 * <p>THE DISCHARGE. Every hit also rolls a 25% chance (per-target, 40-tick cooldown) of a sudden
 * static discharge — 3.0 damage as direct magic plus an ELECTRIC_SPARK burst. The numbers are
 * deliberately not Tideborn's arc (15% / 60 ticks / 4.0): Stormcall is faster and more frequent,
 * Tideborn slower and heavier, so the two Aspects never read as the same proc with a different
 * colour. Like the arc, the discharge is server damage and server-sent particles only — never a
 * {@code LightningBolt} entity, which sets fires, breaks blocks it strikes and converts villagers.
 */
public final class LightningTridentAspectBehavior implements TridentAspectBehavior {

    public static final LightningTridentAspectBehavior INSTANCE = new LightningTridentAspectBehavior();

    public static final int LIGHTNING_INTENSITY = 1;
    public static final int LIGHTNING_DURATION_TICKS = 80;
    public static final ResourceLocation LIGHTNING_TRIDENT_ABILITY_ID =
            new ResourceLocation(com.ember.duality.Duality.MOD_ID, "primordial_trident_lightning");

    // ---- the static discharge (a gated proc on every hit) ----
    public static final String DISCHARGE_COOLDOWN_KEY = "duality_lightning_discharge";
    public static final int DISCHARGE_COOLDOWN_TICKS = 40;
    public static final float DISCHARGE_CHANCE = 0.25f;
    public static final float DISCHARGE_DAMAGE = 3.0f;

    private LightningTridentAspectBehavior() {}

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target) {
        onHit(owner, target, false);
    }

    @Override
    public void onHit(ServerPlayer owner, LivingEntity target, boolean awakened) {
        long now = owner.serverLevel().getGameTime();

        ElementAPI.apply(ElementApplication.fromAbility(
                target, ElementIds.LIGHTNING, awakened ? 2 : LIGHTNING_INTENSITY,
                awakened ? 120 : LIGHTNING_DURATION_TICKS,
                owner, LIGHTNING_TRIDENT_ABILITY_ID));

        float chance = awakened ? 0.35f : DISCHARGE_CHANCE;
        int cd = awakened ? 30 : DISCHARGE_COOLDOWN_TICKS;
        if (WeaponStacks.stacks(target, DISCHARGE_COOLDOWN_KEY, owner.getUUID(), now) == 0
                && owner.getRandom().nextFloat() < chance) {
            WeaponStacks.add(target, DISCHARGE_COOLDOWN_KEY, owner.getUUID(), now, 1, cd);
            staticDischarge(owner, target, awakened);
        }
    }

    // ------------------------------------------------------------------
    // internals
    // ------------------------------------------------------------------

    private static void staticDischarge(ServerPlayer owner, LivingEntity target, boolean awakened) {
        ServerLevel level = owner.serverLevel();
        float dmg = awakened ? 5.5f : DISCHARGE_DAMAGE;
        DualityDamageTypes.through(target, target.damageSources().indirectMagic(owner, owner), dmg);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                target.getX(), target.getBbHeight() * 0.75 + target.getY(), target.getZ(),
                6, 0.3, 0.4, 0.3, 0.12);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.6f, awakened ? 1.35f : 1.2f);
        TridentImpactVfxPacket.send(level, target.getX(), target.getY() + target.getBbHeight() * 0.5,
                target.getZ(), TridentAspectRegistry.LIGHTNING.accentColor(),
                TridentImpactVfxPacket.STYLE_LIGHTNING, awakened);
    }
}
