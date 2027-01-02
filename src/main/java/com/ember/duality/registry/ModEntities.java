package com.ember.duality.registry;

import com.ember.duality.Duality;
import com.ember.duality.element.projectile.SkillProjectile;
import com.ember.duality.element.reaction.entity.BloomCore;
import com.ember.duality.element.reaction.entity.FrostSpore;
import com.ember.duality.element.reaction.entity.MagmaPuddle;
import com.ember.duality.element.reaction.entity.SporeBattery;
import com.ember.duality.element.reaction.entity.StormCell;
import com.ember.duality.element.reaction.entity.VaporCloud;
import com.ember.duality.trident.TridentStrikeEntity;
import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registry for mod entity types, including the universal {@link SkillProjectile},
 * the stationary {@link BloomCore} spawned by the Bloom reaction, and the
 * {@link WardenDragonEntity} boss.
 */
public class ModEntities {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Duality.MOD_ID);

    public static final RegistryObject<EntityType<SkillProjectile>> SKILL_PROJECTILE =
            ENTITY_TYPES.register("skill_projectile", () ->
                    EntityType.Builder.<SkillProjectile>of(SkillProjectile::new, MobCategory.MISC)
                            .sized(0.5f, 0.5f)
                            .clientTrackingRange(64)
                            .updateInterval(1)
                            .build("skill_projectile")
            );

    /**
     * Bloom Core. Never moves, so the update interval only gates position packets - its synched
     * remaining-tick counter still propagates promptly.
     */
    public static final RegistryObject<EntityType<BloomCore>> BLOOM_CORE =
            ENTITY_TYPES.register("bloom_core", () ->
                    EntityType.Builder.<BloomCore>of(BloomCore::new, MobCategory.MISC)
                            .sized(0.4f, 0.4f)
                            .clientTrackingRange(32)
                            .updateInterval(4)
                            .build("bloom_core")
            );

    /**
     * Storm Cell. Drifts only a little between position packets, and its synched remaining-tick
     * counter is what the client animates against, so Bloom Core's relaxed interval suits it too.
     */
    public static final RegistryObject<EntityType<StormCell>> STORM_CELL =
            ENTITY_TYPES.register("storm_cell", () ->
                    EntityType.Builder.<StormCell>of(StormCell::new, MobCategory.MISC)
                            .sized(0.4f, 0.4f)
                            .clientTrackingRange(32)
                            .updateInterval(4)
                            .build("storm_cell")
            );

    /**
     * Magma Puddle. Never moves, so the update interval only gates position packets - its synched
     * remaining-tick counter still propagates promptly. The box is flat and wide like the pool it
     * bounds, which keeps the tracking cull honest about where the hazard actually is.
     */
    public static final RegistryObject<EntityType<MagmaPuddle>> MAGMA_PUDDLE =
            ENTITY_TYPES.register("magma_puddle", () ->
                    EntityType.Builder.<MagmaPuddle>of(MagmaPuddle::new, MobCategory.MISC)
                            .sized(0.8f, 0.3f)
                            .clientTrackingRange(32)
                            .updateInterval(4)
                            .build("magma_puddle")
            );

    /**
     * Vapor Cloud. Hangs in place for its whole life; the same relaxed update interval as the other
     * reaction hazards, with a taller box than the puddle because the steam column rises.
     */
    public static final RegistryObject<EntityType<VaporCloud>> VAPOR_CLOUD =
            ENTITY_TYPES.register("vapor_cloud", () ->
                    EntityType.Builder.<VaporCloud>of(VaporCloud::new, MobCategory.MISC)
                            .sized(0.9f, 0.9f)
                            .clientTrackingRange(32)
                            .updateInterval(4)
                            .build("vapor_cloud")
            );

    /**
     * Frost Spore. A flat creeping patch, so the box is wide and low like the puddle's; never
     * moves, and the synched remaining-tick counter is what the client animates against.
     */
    public static final RegistryObject<EntityType<FrostSpore>> FROST_SPORE =
            ENTITY_TYPES.register("frost_spore", () ->
                    EntityType.Builder.<FrostSpore>of(FrostSpore::new, MobCategory.MISC)
                            .sized(0.9f, 0.3f)
                            .clientTrackingRange(32)
                            .updateInterval(4)
                            .build("frost_spore")
            );

    /**
     * Spore Battery. A hovering charging seed like Bloom Core, so it takes Bloom Core's box and
     * the relaxed update interval the whole hazard family shares.
     */
    public static final RegistryObject<EntityType<SporeBattery>> SPORE_BATTERY =
            ENTITY_TYPES.register("spore_battery", () ->
                    EntityType.Builder.<SporeBattery>of(SporeBattery::new, MobCategory.MISC)
                            .sized(0.4f, 0.4f)
                            .clientTrackingRange(32)
                            .updateInterval(4)
                            .build("spore_battery")
            );

    /**
     * The Warden Dragon. Registered as {@code duality:warden_dragon} and not {@code duality:warden},
     * which is already taken by the vanilla-Warden boss profile.
     *
     * <p>The dimensions are a torso-sized collision box, not the creature's visual size: the Blender
     * source stands about 37.9 m tall and runs about 75 m long, and a hitbox of that size would
     * swallow an arena. The visual is scaled to meet the box instead - both renderers draw at
     * {@link WardenDragonEntity#RENDER_SCALE}, which brings the art down to roughly this box's
     * height - so the number to change if the creature's proportions ever move is that constant,
     * beside the box it has to agree with.
     *
     * <p>Client tracking is wide because a boss has to remain visible from across its arena, and the
     * update interval is 1 because animation triggers and position have to arrive promptly during a
     * fight rather than three ticks after the impact they belong to.
     */
    public static final RegistryObject<EntityType<WardenDragonEntity>> WARDEN_DRAGON =
            ENTITY_TYPES.register("warden_dragon", () ->
                    EntityType.Builder.<WardenDragonEntity>of(WardenDragonEntity::new, MobCategory.MONSTER)
                            .sized(7.5f, 7.5f)
                            .clientTrackingRange(128)
                            .updateInterval(1)
                            .build("warden_dragon")
            );

    /**
     * The thrown Primordial Trident: a {@code ThrownTrident} subclass whose flight, damage and
     * pickup are vanilla's, wearing the weapon's own GeckoLib body. One entity per throw — never
     * one per prong — carrying whichever of the nine Aspects' stacks left the wielder's hand.
     *
     * <p>{@code MobCategory.MISC} like every vanilla projectile. The sizing and tracking match the
     * vanilla trident: arrows are client-simulated between position packets, so the update
     * interval is 20 (per-tick updates would flood the channel for no fidelity), and the wide
     * tracking range keeps a full-power throw visible across its whole flight.
     */
    public static final RegistryObject<EntityType<TridentStrikeEntity>> TRIDENT_STRIKE =
            ENTITY_TYPES.register("trident_strike", () ->
                    EntityType.Builder.<TridentStrikeEntity>of(TridentStrikeEntity::new, MobCategory.MISC)
                            .sized(0.5f, 0.5f)
                            .clientTrackingRange(64)
                            .updateInterval(20)
                            .build("trident_strike")
            );

    /**
     * The Arbiter's B2 proxy body (doc 09 §3.3: the real form is a custom GeckoLib entity; the
     * proxy exists so the fight logic is testable before the art — decision D3). Hitbox follows the
     * design's four-times-player-height humanoid; tracking and update cadence match the Warden
     * Dragon's, for the same reasons.
     *
     * <p>{@code MobCategory.MISC} is the no-natural-spawn category — the plan's B2 criterion is
     * "no spawn egg, no mob spawn table, no {@code MobRarity}", and MISC is in none of the natural
     * spawner's tables. The only way this entity enters a world is
     * {@link com.ember.duality.boss.ArbiterBossHandler}'s manifest route.
     */
    public static final RegistryObject<EntityType<com.ember.duality.boss.ArbiterProxyEntity>> ARBITER =
            ENTITY_TYPES.register("arbiter", () ->
                    EntityType.Builder.<com.ember.duality.boss.ArbiterProxyEntity>of(
                                    com.ember.duality.boss.ArbiterProxyEntity::new, MobCategory.MISC)
                            .sized(1.6f, 7.2f)
                            .clientTrackingRange(128)
                            .updateInterval(1)
                            .fireImmune()
                            .build("arbiter")
            );

    /**
     * Real traveling horizontal Sword-Qi slash fired by the v3.1.0 Eclipse Blade (Tiers 1, 2, 3
     * and Stage III Tier 3 Song Ảnh echo). Ephemeral — never saved to disk.
     */
    public static final RegistryObject<EntityType<com.ember.duality.eclipse.EclipseSwordQiEntity>> ECLIPSE_SWORD_QI =
            ENTITY_TYPES.register("eclipse_sword_qi", () ->
                    EntityType.Builder.<com.ember.duality.eclipse.EclipseSwordQiEntity>of(
                                    com.ember.duality.eclipse.EclipseSwordQiEntity::new, MobCategory.MISC)
                            .sized(0.5f, 0.5f)
                            .clientTrackingRange(64)
                            .updateInterval(1)
                            .fireImmune()
                            .build("eclipse_sword_qi")
            );

    // ===== v4.0.0 — Dawn & Equinox Expansion Entities =====
    public static final RegistryObject<EntityType<com.ember.duality.entity.mob.ElementalWispEntity>> ELEMENTAL_WISP =
            ENTITY_TYPES.register("elemental_wisp", () ->
                    EntityType.Builder.<com.ember.duality.entity.mob.ElementalWispEntity>of(
                                    com.ember.duality.entity.mob.ElementalWispEntity::new, MobCategory.MONSTER)
                            .sized(0.7f, 0.9f)
                            .clientTrackingRange(48)
                            .updateInterval(1)
                            .build("elemental_wisp"));

    public static final RegistryObject<EntityType<com.ember.duality.entity.mob.UmbralStalkerEntity>> UMBRAL_STALKER =
            ENTITY_TYPES.register("umbral_stalker", () ->
                    EntityType.Builder.<com.ember.duality.entity.mob.UmbralStalkerEntity>of(
                                    com.ember.duality.entity.mob.UmbralStalkerEntity::new, MobCategory.MONSTER)
                            .sized(0.8f, 2.1f)
                            .clientTrackingRange(48)
                            .updateInterval(1)
                            .build("umbral_stalker"));

    public static final RegistryObject<EntityType<com.ember.duality.entity.mob.SolarSentinelEntity>> SOLAR_SENTINEL =
            ENTITY_TYPES.register("solar_sentinel", () ->
                    EntityType.Builder.<com.ember.duality.entity.mob.SolarSentinelEntity>of(
                                    com.ember.duality.entity.mob.SolarSentinelEntity::new, MobCategory.MONSTER)
                            .sized(1.1f, 2.4f)
                            .clientTrackingRange(48)
                            .updateInterval(1)
                            .build("solar_sentinel"));

    public static final RegistryObject<EntityType<com.ember.duality.entity.mob.AstralAcolyteEntity>> ASTRAL_ACOLYTE =
            ENTITY_TYPES.register("astral_acolyte", () ->
                    EntityType.Builder.<com.ember.duality.entity.mob.AstralAcolyteEntity>of(
                                    com.ember.duality.entity.mob.AstralAcolyteEntity::new, MobCategory.MONSTER)
                            .sized(0.7f, 2.0f)
                            .clientTrackingRange(48)
                            .updateInterval(1)
                            .build("astral_acolyte"));

    public static final RegistryObject<EntityType<com.ember.duality.dawnseraph.DawnSeraphEntity>> DAWN_SERAPH =
            ENTITY_TYPES.register("dawn_seraph", () ->
                    EntityType.Builder.<com.ember.duality.dawnseraph.DawnSeraphEntity>of(
                                    com.ember.duality.dawnseraph.DawnSeraphEntity::new, MobCategory.MONSTER)
                            .sized(1.8f, 4.2f)
                            .clientTrackingRange(128)
                            .updateInterval(1)
                            .fireImmune()
                            .build("dawn_seraph"));

    public static final RegistryObject<EntityType<com.ember.duality.dawnseraph.SolarPylonEntity>> SOLAR_PYLON =
            ENTITY_TYPES.register("solar_pylon", () ->
                    EntityType.Builder.<com.ember.duality.dawnseraph.SolarPylonEntity>of(
                                    com.ember.duality.dawnseraph.SolarPylonEntity::new, MobCategory.MISC)
                            .sized(0.9f, 2.2f)
                            .clientTrackingRange(96)
                            .updateInterval(2)
                            .fireImmune()
                            .build("solar_pylon"));

    public static final RegistryObject<EntityType<com.ember.duality.wardendragon.SculkSonicResonatorEntity>> SCULK_SONIC_RESONATOR =
            ENTITY_TYPES.register("sculk_sonic_resonator", () ->
                    EntityType.Builder.<com.ember.duality.wardendragon.SculkSonicResonatorEntity>of(
                                    com.ember.duality.wardendragon.SculkSonicResonatorEntity::new, MobCategory.MISC)
                            .sized(0.9f, 1.9f)
                            .clientTrackingRange(96)
                            .updateInterval(2)
                            .fireImmune()
                            .build("sculk_sonic_resonator"));

    public static final RegistryObject<EntityType<com.ember.duality.wardendragon.GlacialSculkCrystalEntity>> GLACIAL_SCULK_CRYSTAL =
            ENTITY_TYPES.register("glacial_sculk_crystal", () ->
                    EntityType.Builder.<com.ember.duality.wardendragon.GlacialSculkCrystalEntity>of(
                                    com.ember.duality.wardendragon.GlacialSculkCrystalEntity::new, MobCategory.MISC)
                            .sized(1.8f, 2.8f)
                            .clientTrackingRange(96)
                            .updateInterval(2)
                            .build("glacial_sculk_crystal"));

    public static void register(IEventBus eventBus) {
        ENTITY_TYPES.register(eventBus);
    }
}
