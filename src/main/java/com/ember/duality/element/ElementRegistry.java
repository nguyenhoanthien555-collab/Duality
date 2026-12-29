package com.ember.duality.element;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Registry storing all registered {@link ElementDefinition}s in Duality.
 * Registered on Mod Event Bus to populate built-in elements and freeze during FMLCommonSetupEvent.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ElementRegistry {

    private static final Map<ResourceLocation, ElementDefinition> REGISTRY = new LinkedHashMap<>();
    private static boolean frozen = false;

    /** Custom property key carrying an element's Light/Dark/Neutral alignment (Design Bible 17 section 2). */
    public static final String ALIGNMENT_KEY = "alignment";
    public static final String ALIGNMENT_LIGHT = "light";
    public static final String ALIGNMENT_DARK = "dark";
    public static final String ALIGNMENT_NEUTRAL = "neutral";

    private ElementRegistry() {}

    public static synchronized void register(ElementDefinition definition) {
        if (frozen) {
            throw new IllegalStateException("Cannot register element '" + definition.getId() + "' after ElementRegistry is frozen!");
        }
        if (REGISTRY.containsKey(definition.getId())) {
            throw new IllegalArgumentException("Duplicate element registration attempt for ID: " + definition.getId());
        }
        REGISTRY.put(definition.getId(), definition);
    }

    @Nullable
    public static ElementDefinition get(ResourceLocation id) {
        return REGISTRY.get(id);
    }

    public static boolean contains(ResourceLocation id) {
        return id != null && REGISTRY.containsKey(id);
    }

    /** Canonical built-in element alignments shared by registry setup and headless lookups. */
    private static final Map<ResourceLocation, String> BUILT_IN_ALIGNMENTS = Map.of(
            ElementIds.FIRE, ALIGNMENT_DARK,
            ElementIds.ICE, ALIGNMENT_DARK,
            ElementIds.DARKNESS, ALIGNMENT_DARK,
            ElementIds.WATER, ALIGNMENT_LIGHT,
            ElementIds.EARTH, ALIGNMENT_LIGHT,
            ElementIds.NATURE, ALIGNMENT_LIGHT,
            ElementIds.LIGHTNING, ALIGNMENT_LIGHT,
            ElementIds.LIGHT, ALIGNMENT_LIGHT,
            ElementIds.WIND, ALIGNMENT_NEUTRAL
    );

    /**
     * Returns the Light/Dark/Neutral alignment of an element.
     * Falls back to the canonical built-in alignment when queried before {@link #onCommonSetup}
     * (e.g. headless unit tests), and to neutral for unknown elements.
     */
    public static String getAlignment(@Nullable ResourceLocation id) {
        if (id == null) return ALIGNMENT_NEUTRAL;
        ElementDefinition def = REGISTRY.get(id);
        if (def != null) {
            String alignment = def.getProperty(ALIGNMENT_KEY);
            return alignment != null ? alignment : ALIGNMENT_NEUTRAL;
        }
        return BUILT_IN_ALIGNMENTS.getOrDefault(id, ALIGNMENT_NEUTRAL);
    }

    public static Collection<ElementDefinition> getAll() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    public static int size() {
        return REGISTRY.size();
    }

    public static boolean isFrozen() {
        return frozen;
    }

    public static synchronized void freeze() {
        frozen = true;
    }

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            registerBuiltInElements();
            com.ember.duality.element.tick.ElementBehaviorRegistry.registerBuiltInBehaviors();
            freeze();
            com.ember.duality.element.reaction.BuiltInReactionRegistrar.registerAll();
            com.ember.duality.element.reaction.chain.BuiltInChainRegistrar.registerAll();
            com.ember.duality.element.reaction.chain.ChainReactionRegistry.freeze();
            com.ember.duality.element.skill.circle.BuiltInSpellCircles.registerAll();
            com.ember.duality.compat.ElementCompatManager.init();
        });
    }

    private static void registerBuiltInElements() {
        if (!REGISTRY.isEmpty()) return; // Avoid re-registering if already populated

        ResourceLocation tagOffensive = new ResourceLocation(Duality.MOD_ID, "offensive");
        ResourceLocation tagElemental = new ResourceLocation(Duality.MOD_ID, "elemental");
        ResourceLocation tagStatus = new ResourceLocation(Duality.MOD_ID, "status");
        ResourceLocation tagUtility = new ResourceLocation(Duality.MOD_ID, "utility");
        ResourceLocation tagSupport = new ResourceLocation(Duality.MOD_ID, "support");
        ResourceLocation tagDivine = new ResourceLocation(Duality.MOD_ID, "divine");
        ResourceLocation tagCorrupt = new ResourceLocation(Duality.MOD_ID, "corrupt");

        // Fire (5s = 100t) - STACK up to 5 (ramping burn DoT + Ignition burst at 5 stacks)
        register(ElementDefinition.builder(ElementIds.FIRE)
                .displayNameKey("element.duality.fire")
                .color(0xFFFF4500)
                .defaultDuration(100)
                .maxStacks(5)
                .maxIntensity(10)
                .stackingBehavior(StackingBehavior.STACK)
                .priority(10)
                .addTag(tagOffensive)
                .addTag(tagElemental)
                .property(ALIGNMENT_KEY, ALIGNMENT_DARK)
                .build());

        // Water (7s = 140t) - REFRESH (Soaked/Conductive status)
        register(ElementDefinition.builder(ElementIds.WATER)
                .displayNameKey("element.duality.water")
                .color(0xFF1E90FF)
                .defaultDuration(140)
                .maxStacks(5)
                .maxIntensity(10)
                .stackingBehavior(StackingBehavior.REFRESH)
                .priority(5)
                .addTag(tagElemental)
                .addTag(tagUtility)
                .property(ALIGNMENT_KEY, ALIGNMENT_LIGHT)
                .build());

        // Lightning (4s = 80t) - REFRESH (4 crisp 20t shock ticks + arc-jump)
        register(ElementDefinition.builder(ElementIds.LIGHTNING)
                .displayNameKey("element.duality.lightning")
                .color(0xFFFFD700)
                .defaultDuration(80)
                .maxStacks(5)
                .maxIntensity(10)
                .stackingBehavior(StackingBehavior.REFRESH)
                .priority(12)
                .addTag(tagOffensive)
                .addTag(tagElemental)
                .property(ALIGNMENT_KEY, ALIGNMENT_LIGHT)
                .build());

        // Ice (5s = 100t) - STACK up to 5 (Chill slow + Brittle vulnerability)
        register(ElementDefinition.builder(ElementIds.ICE)
                .displayNameKey("element.duality.ice")
                .color(0xFF00FFFF)
                .defaultDuration(100)
                .maxStacks(5)
                .maxIntensity(10)
                .stackingBehavior(StackingBehavior.STACK)
                .priority(8)
                .addTag(tagStatus)
                .addTag(tagElemental)
                .property(ALIGNMENT_KEY, ALIGNMENT_DARK)
                .build());

        // Earth (5s = 100t) - INTENSIFY (poise/KB resist on allies; gravity/poise-break on hostiles)
        register(ElementDefinition.builder(ElementIds.EARTH)
                .displayNameKey("element.duality.earth")
                .color(0xFF8B4513)
                .defaultDuration(100)
                .maxStacks(5)
                .maxIntensity(10)
                .stackingBehavior(StackingBehavior.INTENSIFY)
                .priority(6)
                .addTag(tagElemental)
                .addTag(tagStatus)
                .property(ALIGNMENT_KEY, ALIGNMENT_LIGHT)
                .build());

        // Wind (3s = 60t) - REFRESH (catalyst + ally haste + hostile KB amp)
        register(ElementDefinition.builder(ElementIds.WIND)
                .displayNameKey("element.duality.wind")
                .color(0xFF87CEEB)
                .defaultDuration(60)
                .maxStacks(5)
                .maxIntensity(10)
                .stackingBehavior(StackingBehavior.REFRESH)
                .priority(4)
                .addTag(tagUtility)
                .addTag(tagElemental)
                .property(ALIGNMENT_KEY, ALIGNMENT_NEUTRAL)
                .build());

        // Nature (5s = 100t) - REFRESH (entangle on hostiles + Thorn Sap)
        register(ElementDefinition.builder(ElementIds.NATURE)
                .displayNameKey("element.duality.nature")
                .color(0xFF3CB371)
                .defaultDuration(100)
                .maxStacks(5)
                .maxIntensity(10)
                .stackingBehavior(StackingBehavior.REFRESH)
                .priority(3)
                .addTag(tagSupport)
                .addTag(tagElemental)
                .property(ALIGNMENT_KEY, ALIGNMENT_LIGHT)
                .build());

        // Light (5s = 100t) - INTENSIFY (Illuminated on all enemies, cleanse on allies)
        register(ElementDefinition.builder(ElementIds.LIGHT)
                .displayNameKey("element.duality.light")
                .color(0xFFFFF8DC)
                .defaultDuration(100)
                .maxStacks(5)
                .maxIntensity(10)
                .stackingBehavior(StackingBehavior.INTENSIFY)
                .priority(15)
                .addTag(tagDivine)
                .addTag(tagSupport)
                .property(ALIGNMENT_KEY, ALIGNMENT_LIGHT)
                .build());

        // Darkness (5s = 100t) - STACK up to 5 (hybrid flat + % armor shred + healing cut)
        register(ElementDefinition.builder(ElementIds.DARKNESS)
                .displayNameKey("element.duality.darkness")
                .color(0xFF4B0082)
                .defaultDuration(100)
                .maxStacks(5)
                .maxIntensity(10)
                .stackingBehavior(StackingBehavior.STACK)
                .priority(15)
                .addTag(tagCorrupt)
                .addTag(tagOffensive)
                .property(ALIGNMENT_KEY, ALIGNMENT_DARK)
                .build());
    }
}
