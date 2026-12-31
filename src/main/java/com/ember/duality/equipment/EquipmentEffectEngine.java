package com.ember.duality.equipment;

import com.ember.duality.Duality;
import com.ember.duality.armor.DualityArmorSets;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import com.ember.duality.element.skill.controller.PlayerSkillState;
import com.ember.duality.equipment.effect.AttributeContribution;
import com.ember.duality.equipment.effect.DamageInteraction;
import com.ember.duality.equipment.effect.EffectCooldownStore;
import com.ember.duality.equipment.effect.EffectStackStore;
import com.ember.duality.equipment.effect.EffectStateStore;
import com.ember.duality.equipment.effect.EquipmentConditionRegistry;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import com.ember.duality.equipment.effect.EquipmentEffectTypeRegistry;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import com.ember.duality.equipment.effect.builtin.DebuffDurationBonusEffectType;
import com.ember.duality.equipment.effect.builtin.EffectFeedback;
import com.ember.duality.equipment.effect.builtin.ElementDamageEffectType;
import com.ember.duality.equipment.effect.builtin.ElementScope;
import com.ember.duality.equipment.effect.builtin.ChannelStabilityEffectType;
import com.ember.duality.equipment.effect.builtin.FlatMaxManaBonusEffectType;
import com.ember.duality.equipment.effect.builtin.ManaRegenBonusEffectType;
import com.ember.duality.equipment.effect.builtin.MaxManaBonusEffectType;
import com.ember.duality.item.MemoryOfTheFirstItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The unified runtime for artifact and relic behaviour.
 *
 * <p>The engine contains no content knowledge whatsoever: no item ids, no numbers, no per-item
 * branches. It diffs equipped items, reconciles their declared attribute modifiers, dispatches
 * triggers, and sums query multipliers. Everything specific lives in registered
 * {@link EquipmentEffectType}s and in profile data.
 *
 * <p>Attribute modifier ids are derived from {@code (item, effect index, slug, attribute)}. The
 * previous scheme seeded only on {@code (item, effect type)}, so an item declaring two effects of
 * the same type produced one id and the second modifier silently replaced the first.
 *
 * <p>Passive reconciliation is idempotent and runs every poll rather than only on equip change.
 * Transient modifiers do not survive the player object being rebuilt on respawn or dimension
 * change, so a diff-only approach loses them permanently; re-checking each poll self-heals within
 * one cycle regardless of what removed them.
 */
public final class EquipmentEffectEngine {

    private static final String UUID_NAMESPACE = "duality_equipment_modifier:";
    private static final Map<UUID, Set<ResourceLocation>> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, Double> APPLIED_MAX_MANA_BONUS = new ConcurrentHashMap<>();
    private static final Map<UUID, Double> APPLIED_FLAT_MAX_MANA = new ConcurrentHashMap<>();
    private static final Map<UUID, Double> APPLIED_MANA_REGEN = new ConcurrentHashMap<>();
    private static final Set<UUID> CHANNEL_STABLE_PLAYERS = ConcurrentHashMap.newKeySet();

    private EquipmentEffectEngine() {
    }

    // ===== POLL / RECONCILE =====

    /** Called once per equipment poll with the full set of items the player currently wears. */
    public static void onEquipmentPoll(@Nonnull ServerPlayer player, @Nonnull Set<ResourceLocation> equipped) {
        UUID playerId = player.getUUID();
        long gameTime = player.level().getGameTime();

        Set<ResourceLocation> managed = new HashSet<>();
        for (ResourceLocation id : equipped) {
            if (EquipmentProfileLookup.isManaged(id)) {
                managed.add(id);
            }
        }

        Set<ResourceLocation> previous = ACTIVE.getOrDefault(playerId, Collections.emptySet());
        for (ResourceLocation id : previous) {
            if (!managed.contains(id)) {
                removePassives(player, id);
            }
        }
        for (ResourceLocation id : managed) {
            reconcilePassives(player, id);
        }

        ACTIVE.put(playerId, managed);
        reconcileMaxMana(player);
        EffectCooldownStore.prune(playerId, gameTime);
        EffectStateStore.prune(playerId, gameTime);
        EffectStackStore.prune(playerId, gameTime);

        if (!managed.isEmpty()) {
            dispatch(EquipmentEffectContext.simple(player, null, EquipmentTrigger.TICK, PLACEHOLDER_SOURCE));
        }
    }

    /**
     * Reconciles flat + milestone + percentage Max Mana, Mana Regen bonus, and Anti-Interrupt
     * Channel Stability strictly from {@link PlayerSkillState#BASE_MAX_MANA} so equip/unequip
     * cycles never drift and permanent milestone mana bonuses are never overwritten.
     */
    private static void reconcileMaxMana(@Nonnull ServerPlayer player) {
        UUID playerId = player.getUUID();
        double nextBonus = sanitizeFinite(passiveBonusOfType(player, MaxManaBonusEffectType.ID));
        double nextFlat = Math.max(0.0, sanitizeFinite(passiveBonusOfType(player, FlatMaxManaBonusEffectType.ID)));
        double nextRegenPerSec = Math.max(0.0, sanitizeFinite(passiveBonusOfType(player, ManaRegenBonusEffectType.ID)));
        boolean stable = passiveBonusOfType(player, ChannelStabilityEffectType.ID) >= 1.0 - 1.0e-6;
        if (stable) CHANNEL_STABLE_PLAYERS.add(playerId);
        else CHANNEL_STABLE_PLAYERS.remove(playerId);

        double prevBonus = APPLIED_MAX_MANA_BONUS.getOrDefault(playerId, 0.0);
        double prevFlat = APPLIED_FLAT_MAX_MANA.getOrDefault(playerId, 0.0);
        double prevRegen = APPLIED_MANA_REGEN.getOrDefault(playerId, 0.0);
        PlayerSkillState state = PlayerSkillController.getState(player);
        double milestoneFlat = state.getMilestoneMaxManaBonus();
        double nextMax = Math.max(1.0, (PlayerSkillState.BASE_MAX_MANA + nextFlat + milestoneFlat) * (1.0 + nextBonus));
        if (Math.abs(nextBonus - prevBonus) <= 1.0e-6
                && Math.abs(nextFlat - prevFlat) <= 1.0e-6
                && Math.abs(nextRegenPerSec - prevRegen) <= 1.0e-6
                && Math.abs(state.getMaxMana() - nextMax) <= 1.0e-6) {
            return;
        }
        state.setFlatMaxManaBonus(nextFlat);
        state.setMaxManaMultiplierBonus(nextBonus);
        state.setManaRegenBonusPerTick(nextRegenPerSec / 20.0);
        state.recomputeMaxMana();
        if (Math.abs(nextBonus) <= 1.0e-6) APPLIED_MAX_MANA_BONUS.remove(playerId);
        else APPLIED_MAX_MANA_BONUS.put(playerId, nextBonus);
        if (Math.abs(nextFlat) <= 1.0e-6) APPLIED_FLAT_MAX_MANA.remove(playerId);
        else APPLIED_FLAT_MAX_MANA.put(playerId, nextFlat);
        if (Math.abs(nextRegenPerSec) <= 1.0e-6) APPLIED_MANA_REGEN.remove(playerId);
        else APPLIED_MANA_REGEN.put(playerId, nextRegenPerSec);
        PlayerSkillController.syncToClient(player);
    }

    /** True when the player wears any equipment granting {@code duality:channel_stability}. */
    public static boolean hasChannelStability(@Nonnull ServerPlayer player) {
        return CHANNEL_STABLE_PLAYERS.contains(player.getUUID());
    }

    private static double sanitizeFinite(double value) {
        return Double.isFinite(value) ? value : 0.0;
    }

    /**
     * Ensures every attribute modifier the item declares is present, adding only what is missing.
     * Avoids remove-then-add churn so max-health style attributes never dip mid-reconcile.
     */
    private static void reconcilePassives(@Nonnull ServerPlayer player, @Nonnull ResourceLocation itemId) {
        forEachContribution(itemId, (uuid, contribution) -> {
            AttributeInstance instance = player.getAttribute(contribution.attribute());
            if (instance == null || instance.getModifier(uuid) != null) {
                return;
            }
            instance.addTransientModifier(new AttributeModifier(
                    uuid,
                    "Duality:" + itemId.getPath() + ":" + contribution.slug(),
                    contribution.value(),
                    contribution.operation()));
        });
    }

    private static void removePassives(@Nonnull ServerPlayer player, @Nonnull ResourceLocation itemId) {
        forEachContribution(itemId, (uuid, contribution) -> {
            AttributeInstance instance = player.getAttribute(contribution.attribute());
            if (instance != null) {
                instance.removeModifier(uuid);
            }
        });
    }

    /**
     * Returns whether an effect may contribute unconditional attribute modifiers.
     * Conditional effects (such as {@code dragon_ascendant} / {@code origin_judgement} windows)
     * must never leak into permanent attributes.
     */
    public static boolean shouldCollectAttributes(@Nonnull EquipmentEffect effect) {
        return effect.conditions().isEmpty();
    }

    /** Walks every unconditional attribute contribution an item declares, with its deterministic modifier id. */
    private static void forEachContribution(@Nonnull ResourceLocation itemId,
                                            @Nonnull ContributionVisitor visitor) {
        List<EquipmentEffect> effects = EquipmentProfileLookup.effectsOf(itemId);
        for (int index = 0; index < effects.size(); index++) {
            EquipmentEffect effect = effects.get(index);
            if (!shouldCollectAttributes(effect)) {
                continue;
            }
            EquipmentEffectType type = EquipmentEffectTypeRegistry.get(effect.typeId());
            if (type == null) {
                continue;
            }
            final int effectIndex = index;
            type.collectAttributes(effect.params(),
                    contribution -> visitor.visit(modifierId(itemId, effectIndex, contribution), contribution));
        }
    }

    private static UUID modifierId(@Nonnull ResourceLocation itemId,
                                   int effectIndex,
                                   @Nonnull AttributeContribution contribution) {
        ResourceLocation attributeKey = ForgeRegistries.ATTRIBUTES.getKey(contribution.attribute());
        String seed = UUID_NAMESPACE + itemId + "#" + effectIndex
                + ":" + contribution.slug()
                + ":" + (attributeKey != null ? attributeKey : "unknown");
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8));
    }

    @FunctionalInterface
    private interface ContributionVisitor {
        void visit(UUID modifierId, AttributeContribution contribution);
    }

    // ===== TRIGGER DISPATCH =====

    /**
     * Runs every equipped effect bound to the context's trigger whose conditions pass and whose
     * cooldown has elapsed.
     *
     * <p>The source id on the passed context is a placeholder; each effect is re-bound to the item
     * that actually declared it before it runs.
     */
    public static void dispatch(@Nonnull EquipmentEffectContext context) {
        ServerPlayer player = context.wearer();
        Set<ResourceLocation> equipped = ACTIVE.get(player.getUUID());
        if (equipped == null || equipped.isEmpty()) {
            return;
        }
        UUID playerId = player.getUUID();
        long gameTime = player.level().getGameTime();

        for (ResourceLocation itemId : equipped) {
            List<EquipmentEffect> effects = EquipmentProfileLookup.effectsOf(itemId);
            for (int index = 0; index < effects.size(); index++) {
                EquipmentEffect effect = effects.get(index);
                if (effect.trigger() != context.trigger()) {
                    continue;
                }
                EquipmentEffectType type = EquipmentEffectTypeRegistry.get(effect.typeId());
                if (type == null) {
                    Duality.LOGGER.warn("Unknown equipment effect type {} on {}", effect.typeId(), itemId);
                    continue;
                }
                if (!EffectCooldownStore.isReady(playerId, itemId, index, gameTime)) {
                    continue;
                }
                EquipmentEffectContext scoped = context.withSource(itemId);
                if (!EquipmentConditionRegistry.allPass(effect, scoped)) {
                    continue;
                }
                if (type.execute(scoped, effect.params())) {
                    EffectCooldownStore.arm(playerId, itemId, index, gameTime, effect.cooldownTicks());
                }
            }
        }
    }

    // ===== QUERIES =====

    /**
     * Sums every equipped contribution for a query trigger. Callers apply the result as
     * {@code base * (1 + result)}.
     *
     * @param elementId element of the skill being resolved, or null for non-elemental queries
     */
    public static double multiplierFor(@Nonnull ServerPlayer player,
                                       @Nonnull EquipmentTrigger trigger,
                                       @Nullable ResourceLocation elementId) {
        Set<ResourceLocation> equipped = ACTIVE.get(player.getUUID());
        if (equipped == null || equipped.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (ResourceLocation itemId : equipped) {
            List<EquipmentEffect> effects = EquipmentProfileLookup.effectsOf(itemId);
            for (EquipmentEffect effect : effects) {
                if (effect.trigger() != trigger) {
                    continue;
                }
                EquipmentEffectType type = EquipmentEffectTypeRegistry.get(effect.typeId());
                if (type == null) {
                    continue;
                }
                EquipmentEffectContext context =
                        EquipmentEffectContext.skill(player, null, trigger, itemId, elementId);
                if (!EquipmentConditionRegistry.allPass(effect, context)) {
                    continue;
                }
                total += type.contributeMultiplier(context, effect.params());
            }
        }
        return total;
    }

    /**
     * Convenience for the Element Skill damage path.
     *
     * <p>Accepts any {@link LivingEntity} because skills are also cast by mobs; a non-player caster
     * carries no equipment and contributes nothing. Keeping the check here means damage sites call
     * one method instead of each repeating an {@code instanceof} guard.
     *
     * <p>Duality armour is summed in here rather than inside {@link #multiplierFor} on purpose.
     * {@code multiplierFor} early-returns when the player's ACTIVE equipment set is empty, which is the
     * correct shortcut for artifacts and relics but would silently skip armour for any player not also
     * wearing a Curio. Adding armour at this seam also means both existing call sites — the resistance
     * manager and the skill damage effect — pick it up unchanged, so this method stays the single place
     * gameplay asks "what does my gear give me for this element".
     *
     * @return the summed bonus, applied by callers as {@code damage * (1 + bonus)}
     */
    public static double skillDamageBonus(@Nullable LivingEntity caster, @Nullable ResourceLocation elementId) {
        if (!(caster instanceof ServerPlayer player)) {
            return 0.0;
        }
        double mastery = MemoryOfTheFirstItem.hasMemoryMastery(player)
                ? MemoryOfTheFirstItem.MASTERY_DAMAGE_BONUS
                : 0.0;
        return multiplierFor(player, EquipmentTrigger.SKILL_DAMAGE, elementId)
                + DualityArmorSets.damageBonus(player, elementId)
                + mastery;
    }

    /**
     * Sums active conditional universal {@link ElementDamageEffectType} bonuses for melee hits.
     * Unconditional universal bonuses are already applied via {@code ATTACK_DAMAGE} attributes;
     * conditional ones (e.g. {@code dragon_ascendant}, {@code origin_judgement}, {@code harmony})
     * are excluded from {@link #forEachContribution} and evaluated live here instead.
     */
    public static double conditionalUniversalMeleeBonus(@Nonnull ServerPlayer attacker,
                                                        @Nullable LivingEntity victim) {
        Set<ResourceLocation> equipped = ACTIVE.get(attacker.getUUID());
        if (equipped == null || equipped.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (ResourceLocation itemId : equipped) {
            for (EquipmentEffect effect : EquipmentProfileLookup.effectsOf(itemId)) {
                if (effect.trigger() != EquipmentTrigger.SKILL_DAMAGE
                        || effect.conditions().isEmpty()
                        || !ElementDamageEffectType.ID.equals(effect.typeId())) {
                    continue;
                }
                if (!ElementScope.isUniversal(effect.params().getString("element", ""))) {
                    continue;
                }
                EquipmentEffectContext context = EquipmentEffectContext.skill(
                        attacker, victim, EquipmentTrigger.SKILL_DAMAGE, itemId, null);
                if (!EquipmentConditionRegistry.allPass(effect, context)) {
                    continue;
                }
                total += effect.params().getDouble("value", 0.0);
            }
        }
        return total;
    }

    /** Sums passive query bonuses declared by a single {@link EquipmentEffectType}. */
    public static double passiveBonusOfType(@Nonnull ServerPlayer player, @Nonnull ResourceLocation typeId) {
        Set<ResourceLocation> equipped = ACTIVE.get(player.getUUID());
        if (equipped == null || equipped.isEmpty()) {
            return 0.0;
        }
        EquipmentEffectType type = EquipmentEffectTypeRegistry.get(typeId);
        if (type == null) {
            return 0.0;
        }
        double total = 0.0;
        for (ResourceLocation itemId : equipped) {
            for (EquipmentEffect effect : EquipmentProfileLookup.effectsOf(itemId)) {
                if (effect.trigger() != EquipmentTrigger.PASSIVE || !typeId.equals(effect.typeId())) {
                    continue;
                }
                EquipmentEffectContext context = EquipmentEffectContext.simple(
                        player, null, EquipmentTrigger.PASSIVE, itemId);
                if (!EquipmentConditionRegistry.allPass(effect, context)) {
                    continue;
                }
                total += type.contributeMultiplier(context, effect.params());
            }
        }
        return total;
    }

    /** Fractional duration bonus applied to harmful mob effects inflicted by {@code wearer}. */
    public static double debuffDurationBonus(@Nonnull ServerPlayer wearer) {
        return passiveBonusOfType(wearer, DebuffDurationBonusEffectType.ID);
    }

    /**
     * Convenience for the elemental resistance path — the incoming counterpart to
     * {@link #skillDamageBonus}.
     *
     * <p>Accepts any {@link LivingEntity} because resistance is resolved for every entity that takes
     * elemental damage; only a player carries equipment, so everything else contributes nothing.
     *
     * <p>Returns a signed fraction where negative means weakened resistance. Callers apply it as
     * {@code multiplier * (1 - bonus)}: a -0.10 contribution raises the incoming damage multiplier
     * by 10%, which is what "-10% Light Resistance" means to a player reading the tooltip.
     *
     * <p>Duality armour is summed in here for the reason given on {@link #skillDamageBonus}.
     *
     * @return the summed resistance modifier, 0.0 when the entity wears nothing relevant
     */
    public static double resistanceModifier(@Nullable LivingEntity entity, @Nullable ResourceLocation elementId) {
        if (!(entity instanceof ServerPlayer player)) {
            return 0.0;
        }
        return multiplierFor(player, EquipmentTrigger.ELEMENT_RESISTANCE, elementId)
                + DualityArmorSets.resistanceBonus(player, elementId);
    }

    // ===== COMBAT ENTRY POINTS =====

    /**
     * Runs a damage-related trigger and returns the possibly-modified amount.
     *
     * @return the amount after every effect has had its say
     */
    public static float dispatchDamage(@Nonnull ServerPlayer player,
                                       @Nullable LivingEntity other,
                                       @Nonnull EquipmentTrigger trigger,
                                       float amount) {
        return dispatchDamage(player, other, trigger, amount, null);
    }

    public static float dispatchDamage(@Nonnull ServerPlayer player,
                                       @Nullable LivingEntity other,
                                       @Nonnull EquipmentTrigger trigger,
                                       float amount,
                                       @Nullable DamageSource damageSource) {
        Set<ResourceLocation> equipped = ACTIVE.get(player.getUUID());
        if (equipped == null || equipped.isEmpty()) {
            return amount;
        }
        DamageInteraction interaction =
                new DamageInteraction(amount, trigger == EquipmentTrigger.DAMAGE_TAKEN);
        dispatch(EquipmentEffectContext.combat(
                player, other, trigger, PLACEHOLDER_SOURCE, interaction, damageSource));
        return interaction.amount();
    }

    // ===== LIFECYCLE =====

    public static void clearPlayer(@Nonnull UUID playerId) {
        ACTIVE.remove(playerId);
        APPLIED_MAX_MANA_BONUS.remove(playerId);
        APPLIED_FLAT_MAX_MANA.remove(playerId);
        APPLIED_MANA_REGEN.remove(playerId);
        CHANNEL_STABLE_PLAYERS.remove(playerId);
        EffectCooldownStore.clear(playerId);
        EffectStateStore.clear(playerId);
        EffectStackStore.clear(playerId);
        EffectFeedback.clearFor(playerId);
    }

    /** Exposed for diagnostics and for systems that need to know what the engine is tracking. */
    @Nonnull
    public static Set<ResourceLocation> activeEquipment(@Nonnull UUID playerId) {
        return Collections.unmodifiableSet(ACTIVE.getOrDefault(playerId, Collections.emptySet()));
    }

    /**
     * Stand-in source id used when building a context before the owning item is known. Every
     * dispatch re-binds the context to the real item via
     * {@link EquipmentEffectContext#withSource}, so no effect ever observes this value.
     *
     * <p>Package-visible so {@link EquipmentEventBridge} uses this one rather than declaring its own.
     */
    static final ResourceLocation PLACEHOLDER_SOURCE =
            new ResourceLocation(Duality.MOD_ID, "engine");
}
