package com.ember.duality.registry;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementIds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * Deferred register for all 9 built-in elemental MobEffects in Duality.
 * Bridges Duality's elemental states directly into Minecraft's vanilla status-effect / potion HUD system.
 */
public final class ModMobEffects {

    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, Duality.MOD_ID);

    public static final RegistryObject<MobEffect> FIRE = MOB_EFFECTS.register("fire",
            () -> new ElementalMobEffect(ElementIds.FIRE, MobEffectCategory.HARMFUL, 0xFFFF4500));

    public static final RegistryObject<MobEffect> WATER = MOB_EFFECTS.register("water",
            () -> new ElementalMobEffect(ElementIds.WATER, MobEffectCategory.NEUTRAL, 0xFF1E90FF));

    public static final RegistryObject<MobEffect> LIGHTNING = MOB_EFFECTS.register("lightning",
            () -> new ElementalMobEffect(ElementIds.LIGHTNING, MobEffectCategory.HARMFUL, 0xFFFFD700));

    public static final RegistryObject<MobEffect> ICE = MOB_EFFECTS.register("ice",
            () -> new ElementalMobEffect(ElementIds.ICE, MobEffectCategory.HARMFUL, 0xFF00FFFF));

    public static final RegistryObject<MobEffect> EARTH = MOB_EFFECTS.register("earth",
            () -> new ElementalMobEffect(ElementIds.EARTH, MobEffectCategory.BENEFICIAL, 0xFF8B4513));

    public static final RegistryObject<MobEffect> WIND = MOB_EFFECTS.register("wind",
            () -> new ElementalMobEffect(ElementIds.WIND, MobEffectCategory.NEUTRAL, 0xFF98FB98));

    public static final RegistryObject<MobEffect> NATURE = MOB_EFFECTS.register("nature",
            () -> new ElementalMobEffect(ElementIds.NATURE, MobEffectCategory.BENEFICIAL, 0xFF228B22));

    public static final RegistryObject<MobEffect> LIGHT = MOB_EFFECTS.register("light",
            () -> new ElementalMobEffect(ElementIds.LIGHT, MobEffectCategory.BENEFICIAL, 0xFFFFFACD));

    public static final RegistryObject<MobEffect> DARKNESS = MOB_EFFECTS.register("darkness",
            () -> new ElementalMobEffect(ElementIds.DARKNESS, MobEffectCategory.HARMFUL, 0xFF4B0082));

    private static final Map<ResourceLocation, RegistryObject<MobEffect>> BY_ELEMENT = new HashMap<>();

    static {
        BY_ELEMENT.put(ElementIds.FIRE, FIRE);
        BY_ELEMENT.put(ElementIds.WATER, WATER);
        BY_ELEMENT.put(ElementIds.LIGHTNING, LIGHTNING);
        BY_ELEMENT.put(ElementIds.ICE, ICE);
        BY_ELEMENT.put(ElementIds.EARTH, EARTH);
        BY_ELEMENT.put(ElementIds.WIND, WIND);
        BY_ELEMENT.put(ElementIds.NATURE, NATURE);
        BY_ELEMENT.put(ElementIds.LIGHT, LIGHT);
        BY_ELEMENT.put(ElementIds.DARKNESS, DARKNESS);
    }

    private ModMobEffects() {}

    public static void register(IEventBus eventBus) {
        MOB_EFFECTS.register(eventBus);
    }

    /**
     * Resolves the MobEffect associated with the given elemental resource ID.
     */
    @Nullable
    public static MobEffect getForElement(ResourceLocation elementId) {
        if (elementId == null) return null;
        RegistryObject<MobEffect> ro = BY_ELEMENT.get(elementId);
        return (ro != null && ro.isPresent()) ? ro.get() : null;
    }

    /**
     * Resolves the element ID from an ElementalMobEffect.
     */
    @Nullable
    public static ResourceLocation getElementForEffect(MobEffect effect) {
        if (effect instanceof ElementalMobEffect elemental) {
            return elemental.getElementId();
        }
        return null;
    }

    /**
     * Synchronizes a living entity's vanilla MobEffectInstance with an active Duality elemental state.
     * Maps elemental intensity (1..10) to potion amplifier (0..9).
     */
    public static void syncMobEffect(LivingEntity entity, ResourceLocation elementId, int durationTicks, int intensity) {
        if (entity == null || entity.level().isClientSide() || elementId == null) return;
        MobEffect effect = getForElement(elementId);
        if (effect == null) return;

        int amplifier = Math.max(0, intensity - 1);
        int duration = Math.max(1, durationTicks);

        MobEffectInstance current = entity.getEffect(effect);
        if (current == null || current.getAmplifier() != amplifier || Math.abs(current.getDuration() - duration) > 5) {
            entity.addEffect(new MobEffectInstance(effect, duration, amplifier, false, false, true));
        }
    }

    /**
     * Removes the elemental MobEffect from the entity when an elemental state is removed or expires.
     */
    public static void removeMobEffect(LivingEntity entity, ResourceLocation elementId) {
        if (entity == null || entity.level().isClientSide() || elementId == null) return;
        MobEffect effect = getForElement(elementId);
        if (effect != null && entity.hasEffect(effect)) {
            entity.removeEffect(effect);
        }
    }

    /**
     * Clears all elemental MobEffects from an entity.
     */
    public static void clearMobEffects(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide()) return;
        for (RegistryObject<MobEffect> ro : BY_ELEMENT.values()) {
            if (ro.isPresent() && entity.hasEffect(ro.get())) {
                entity.removeEffect(ro.get());
            }
        }
    }
}
