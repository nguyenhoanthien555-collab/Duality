package com.ember.duality.element.monster;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossAPI;
import com.ember.duality.element.ElementConfig;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementalMonsterCapability;
import com.ember.duality.element.network.ElementSyncManager;
import com.ember.duality.element.skill.ElementSkillCooldownManager;
import com.ember.duality.mob.rarity.MobRarity;
import com.ember.duality.mob.rarity.MobRarityManager;
import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

/**
 * Lifecycle wiring for the Elemental Monster system: capability attachment, element assignment at spawn,
 * the per-tick advance, and cleanup on death.
 *
 * <p>Composes with the existing mob pipeline rather than replacing any part of it. Element assignment runs at
 * {@link EventPriority#LOWEST} on the same {@link MobSpawnEvent.FinalizeSpawn} that
 * {@link com.ember.duality.mob.rarity.MobRarityEvents} handles at {@code LOW}, so the rarity roll has already
 * been written and can be read as truth here instead of being duplicated or re-rolled.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ElementalMonsterEvents {

    /** Capability key. Distinct from the rarity NBT keys, which stay owned by MobRarityManager. */
    public static final ResourceLocation CAPABILITY_KEY =
            new ResourceLocation(Duality.MOD_ID, "elemental_monster");

    /**
     * Persistent tag {@link com.ember.duality.element.combat.ElementMatchupCalculator} already reads when
     * resolving a non-player entity's alignment. Nothing wrote it before, so a monster's declared element
     * was invisible to the alignment matchup; writing it here connects the two without changing either.
     */
    public static final String ELEMENT_NBT_KEY = "duality:element";

    private static final Set<Class<?>> EXCLUDED_TYPES = Set.of(
            EnderDragon.class, WitherBoss.class, Warden.class, WardenDragonEntity.class);

    /** Fallbacks mirroring the values declared in {@link ElementConfig}, used when config is unregistered. */
    private static final MobRarity DEFAULT_MINIMUM_RARITY = MobRarity.UNCOMMON;
    private static final double DEFAULT_SPAWN_CHANCE = 0.25;
    private static final int DEFAULT_CAST_INTERVAL_TICKS = 180;

    /** Assignment order for the built-in elements, indexed by the spawn roll. */
    private static final List<ResourceLocation> ASSIGNABLE_ELEMENTS = List.copyOf(ElementIds.getBuiltInElements());

    private ElementalMonsterEvents() {}

    // ===== CAPABILITY ATTACHMENT =====

    /**
     * Attaches the capability to every {@link Mob}.
     *
     * <p>Attachment is deliberately wider than eligibility: a mob that was never given an element simply
     * carries an empty capability, which costs one object and keeps the decision of <i>who becomes a
     * monster</i> in one place — the spawn handler — instead of splitting it across two events that could
     * disagree after a config change.
     */
    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (!(event.getObject() instanceof Mob mob)) return;
        if (event.getCapabilities().containsKey(CAPABILITY_KEY)) return;
        ElementalMonsterProvider provider = new ElementalMonsterProvider(mob);
        event.addCapability(CAPABILITY_KEY, provider);
        event.addListener(provider::invalidate);
    }

    // ===== SPAWN =====

    /**
     * Gives an eligible mob its element, spellcaster status and distance scaling.
     *
     * <p>Runs after the rarity roll and reads the result rather than re-rolling it, so a monster's tier, its
     * spellcasting permission and its stats all derive from the one roll MobRarityEvents already made.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onMobFinalizeSpawn(MobSpawnEvent.FinalizeSpawn event) {
        if (!isEnabled()) return;
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Mob mob)) return;
        if (!isEligible(mob)) return;
        if (event.getSpawnType() == MobSpawnType.COMMAND) return;

        ElementalMonsterCapability cap = ElementalMonsterApi.get(mob).orElse(null);
        if (cap == null) return;

        // Already elemental: a chunk reload restored the capability, so re-apply the position-dependent
        // part only. Re-rolling here would give the same mob a new element every time it loaded.
        if (cap.hasElement()) {
            MonsterDistanceScaling.apply(mob);
            ElementSyncManager.markMonsterDirty(mob);
            return;
        }

        MobRarity rarity = MobRarityManager.getRarity(mob);
        if (!rarity.isAtLeast(minimumRarity())) return;
        if (mob.getRandom().nextDouble() >= spawnChance()) return;

        ResourceLocation elementId = rollElement(mob);
        boolean spellcaster = ElementalMonsterApi.hasSpellcastingRarity(mob);

        ElementalMonsterApi.declareElement(mob, elementId, intensityFor(rarity), spellcaster);
        float tierMult = tierCooldownMultiplier(rarity);
        float baseMult = ElementalMonsterSpellcaster.configuredCooldownMultiplier();
        cap.setCooldownMultiplier(Math.max(baseMult, tierMult));
        mob.getPersistentData().putString(ELEMENT_NBT_KEY, elementId.toString());

        double multiplier = MonsterDistanceScaling.apply(mob);
        ElementSyncManager.markMonsterDirty(mob);

        Duality.LOGGER.debug("[ElementalMonster] {} spawned element={} rarity={} spellcaster={} scaling={}",
                mob.getType().getDescriptionId(), elementId, rarity, spellcaster, multiplier);
    }

    /**
     * Re-applies the persistent-NBT element tag after a chunk reload.
     *
     * <p>The capability serializes itself, but the alignment tag lives in the entity's persistent data for
     * {@code ElementMatchupCalculator} to read, and the two are written by different systems. Restoring it
     * here keeps a reloaded monster's alignment the same as a freshly spawned one's.
     */
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof Mob mob)) return;

        ElementalMonsterApi.get(mob).ifPresent(cap -> {
            cap.bindEntity(mob);
            ResourceLocation elementId = cap.getElementId();
            if (elementId != null) {
                if (!mob.getPersistentData().contains(ELEMENT_NBT_KEY)) {
                    mob.getPersistentData().putString(ELEMENT_NBT_KEY, elementId.toString());
                }
                MonsterDistanceScaling.apply(mob);
            }
        });
    }

    // ===== TICK =====

    /**
     * Advances the capability's timers.
     *
     * <p>Server-side only, and gated on the mob actually being elemental so a world full of ordinary mobs
     * costs one capability lookup per tick and nothing else.
     *
     * <p>This used to drive a cast attempt every {@link #castIntervalTicks()} ticks. Hostile mobs are no
     * longer permitted to cast player Elemental Skills, so {@code ElementalMonsterSpellcaster.tryCast} can
     * only ever return {@code NO_SPELLCASTING_PERMISSION} now and the call has been removed rather than left
     * to run nine validations per interval per monster and throw the answer away. The permission itself is
     * refused at {@code ElementSkillUser.isMonsterSkillUser}, which is the authority; removing this call is
     * a performance and clarity change, not the enforcement.
     */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) return;
        if (!(entity instanceof Mob mob)) return;
        if (!isEnabled()) return;

        ElementalMonsterCapability cap = ElementalMonsterApi.get(mob).orElse(null);
        if (cap == null || !cap.hasElement()) return;

        if (cap.tick()) {
            ElementSyncManager.markMonsterDirty(mob);
        }
    }

    // ===== DEATH =====

    /**
     * Releases the monster's cooldown entries.
     *
     * <p>{@link ElementSkillCooldownManager} is keyed by UUID and has no owner lifecycle of its own, so
     * without this a world that has killed thousands of monsters keeps a map entry for every one of them.
     */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) return;
        if (entity instanceof Player) return;

        ElementalMonsterApi.get(entity).ifPresent(cap -> {
            if (cap.hasElement()) {
                ElementSkillCooldownManager.clearEntity(entity.getUUID());
            }
        });
    }

    // ===== HELPERS =====

    private static boolean isEnabled() {
        return ElementConfig.enableElementalMonsters == null || ElementConfig.enableElementalMonsters.get();
    }

    // Config reads are individually null-guarded rather than guarded once at the top. ForgeConfigSpec fields
    // are only populated after registration, so an unregistered field is null in a headless context; falling
    // back to the same value the spec declares keeps these helpers total and keeps the class unit-testable.

    /** Configured minimum rarity, or the spec default when config is unavailable. */
    @Nonnull
    public static MobRarity minimumRarity() {
        return ElementConfig.minimumElementalRarity == null
                ? DEFAULT_MINIMUM_RARITY
                : ElementConfig.minimumElementalRarity.get();
    }

    /** Configured spawn chance, or the spec default when config is unavailable. */
    public static double spawnChance() {
        return ElementConfig.elementalMonsterChance == null
                ? DEFAULT_SPAWN_CHANCE
                : ElementConfig.elementalMonsterChance.get();
    }

    /**
     * Monotonic cooldown multiplier by rarity so higher-tier mobs NEVER cast faster than lower-tier mobs.
     *
     * <p>Replaces the old inverted switch where Legendary had 2.0x while Epic had 2.5x.
     */
    public static float tierCooldownMultiplier(@Nonnull MobRarity rarity) {
        return switch (rarity) {
            case GODLIKE -> 3.5f;
            case LEGENDARY -> 3.0f;
            case EPIC -> 2.5f;
            default -> 2.5f;
        };
    }

    /** Configured cast interval in ticks, or the spec default when config is unavailable. */
    public static int castIntervalTicks() {
        return ElementConfig.monsterCastIntervalTicks == null
                ? DEFAULT_CAST_INTERVAL_TICKS
                : ElementConfig.monsterCastIntervalTicks.get();
    }

    /**
     * Whether a mob may be given an element.
     *
     * <p>Mirrors {@code MobRarityEvents.isEligible}: hostile, not a player, not a vanilla boss with its own
     * fight structure. Kept as a local check rather than a call into that class so the rarity system's own
     * eligibility rule stays private to it.
     */
    public static boolean isEligible(@Nullable LivingEntity entity) {
        if (entity == null || entity instanceof Player) return false;
        if (!(entity instanceof Enemy)) return false;
        if (BossAPI.isBoss(entity)) return false;
        for (Class<?> excluded : EXCLUDED_TYPES) {
            if (excluded.isInstance(entity)) return false;
        }
        return entity.isAlive();
    }

    /** Picks one of the nine built-in elements using the mob's own RNG, so spawns stay world-seeded. */
    private static ResourceLocation rollElement(Mob mob) {
        return ASSIGNABLE_ELEMENTS.get(mob.getRandom().nextInt(ASSIGNABLE_ELEMENTS.size()));
    }

    /**
     * Intensity from rarity: 1 through 3, rising every two tiers.
     *
     * <p>Bounded deliberately. {@code ElementManager.applyElement} clamps intensity itself, and handing it a
     * value it would only clamp back would make the two disagree about what a monster's intensity is.
     */
    public static int intensityFor(@Nonnull MobRarity rarity) {
        return Math.max(1, Math.min(3, 1 + rarity.ordinal() / 2));
    }
}
