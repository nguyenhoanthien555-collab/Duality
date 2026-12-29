package com.ember.duality.element.combat;

import com.ember.duality.Duality;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.element.AfflictionSnapshot;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.ElementRegistry;
import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Elemental Alignment Matchup Engine.
 *
 * <p>Combat Matchup Rules:
 * <ul>
 *   <li><b>LIGHT vs DARK:</b> 2.0x multiplier</li>
 *   <li><b>DARK vs LIGHT:</b> 2.0x multiplier</li>
 *   <li><b>LIGHT vs LIGHT:</b> 1.0x multiplier</li>
 *   <li><b>DARK vs DARK:</b> 1.0x multiplier</li>
 *   <li><b>NEUTRAL vs Any:</b> 1.0x multiplier</li>
 * </ul>
 */
public final class ElementMatchupCalculator {

    public enum Alignment {
        LIGHT,
        DARK,
        NEUTRAL
    }

    private ElementMatchupCalculator() {}

    // ===== ELEMENT-PAIR MATCHUP =====
    //
    // Additive, and read only by the Elemental Monster damage path. The alignment matchup above is what
    // the global combat handler uses, and it is left untouched on purpose: changing it would move every
    // existing damage number in the mod. These are the element-against-element values the Elemental
    // Monster specification asks for, expressed once here — inside the mod's matchup authority — rather
    // than copied into the monster code. Reactions are a different system and stay in ReactionRules;
    // nothing here reproduces or overrides them.

    /** Attacking with the element the defender already is: half damage. */
    public static final float SAME_ELEMENT_MULTIPLIER = 0.5f;

    /** Attacking with an element the defender is opposed to: double damage. */
    public static final float OPPOSED_ELEMENT_MULTIPLIER = 2.0f;

    /** The opposed pairs, stored symmetrically so lookup needs no ordering rule. */
    private static final Map<ResourceLocation, ResourceLocation> OPPOSED_ELEMENTS = Map.of(
            ElementIds.FIRE, ElementIds.ICE,
            ElementIds.ICE, ElementIds.FIRE,
            ElementIds.LIGHT, ElementIds.DARKNESS,
            ElementIds.DARKNESS, ElementIds.LIGHT
    );

    /**
     * Damage multiplier for attacking {@code defenderElement} with {@code attackElement}.
     *
     * <p>Same element halves the damage, an opposed pair doubles it, and everything else is neutral. Either
     * argument being null is neutral too: an unknown element is not a matchup.
     */
    public static float getElementPairMultiplier(@Nullable ResourceLocation attackElement,
                                                 @Nullable ResourceLocation defenderElement) {
        if (attackElement == null || defenderElement == null) return 1.0f;
        if (attackElement.equals(defenderElement)) return SAME_ELEMENT_MULTIPLIER;
        return defenderElement.equals(OPPOSED_ELEMENTS.get(attackElement))
                ? OPPOSED_ELEMENT_MULTIPLIER
                : 1.0f;
    }

    /** Whether the two elements are an opposed pair, in either direction. */
    public static boolean areOpposed(@Nullable ResourceLocation a, @Nullable ResourceLocation b) {
        return a != null && b != null && b.equals(OPPOSED_ELEMENTS.get(a));
    }

    /** The element opposed to {@code elementId}, or null when it has no opposite. */
    @Nullable
    public static ResourceLocation getOpposedElement(@Nullable ResourceLocation elementId) {
        return elementId == null ? null : OPPOSED_ELEMENTS.get(elementId);
    }

    // ===== AURA VULNERABILITY =====
    //
    // A burning target takes Water harder; a soaked target takes Fire harder. Sections C1 and C2 of the
    // combat pass ask for exactly this, and it is what gives the FIRE I-V and WET I-III ladders a reason to
    // exist beyond a number on a tooltip: the intensity is the size of the opening.
    //
    // Deliberately NOT added to OPPOSED_ELEMENTS above. That table is binary and doubles damage, and it
    // encodes the elements' declared opposites -- Fire against Ice, Light against Darkness. Fire and Water
    // are not opposites in this mod's design; they are a reaction pair (Steam). Putting them in the opposed
    // table would have given a flat 2.0x that ignores intensity, contradicted Ice as Fire's stated opposite,
    // and stacked on top of Steam for the same hit.
    //
    // This scales instead, and modestly. Steam remains the loud consequence of Fire meeting Water; this is
    // the quiet one, and the two trigger on different things -- a reaction needs both auras present, a
    // vulnerability needs one aura and an incoming hit of its counter-element. Nothing here reads or
    // duplicates ReactionRules.

    /** How much each level of an aura opens the entity to its counter-element. */
    public static final float VULNERABILITY_PER_INTENSITY = 0.08f;

    /**
     * Ceiling on the opening one aura can create.
     *
     * <p>Set below the 2.0x of a true opposed pair on purpose. An environmental aura is free — a mob that
     * wandered into a river should be easier to burn, not as easy to burn as if the player had cast Fire's
     * declared counter at it.
     */
    public static final float MAX_AURA_VULNERABILITY = 0.40f;

    /**
     * Which elements an aura leaves the carrier open to.
     *
     * <p>Burning opens to Water; Wet (Soaked/Conductive) opens to Fire, plus gently to Lightning and
     * Ice so being soaked matters beyond Steam. Kept strictly under {@link #MAX_AURA_VULNERABILITY}
     * and separate from {@link #OPPOSED_ELEMENTS}.
     */
    private static final Map<ResourceLocation, Set<ResourceLocation>> AURA_VULNERABILITIES = Map.of(
            ElementIds.FIRE, Set.of(ElementIds.WATER),
            ElementIds.WATER, Set.of(ElementIds.FIRE, ElementIds.LIGHTNING, ElementIds.ICE)
    );

    /** Whether carrying {@code aura} makes an entity more vulnerable to {@code attackElement}. */
    public static boolean opensVulnerability(@Nullable ResourceLocation aura, @Nullable ResourceLocation attackElement) {
        if (aura == null || attackElement == null) return false;
        Set<ResourceLocation> opened = AURA_VULNERABILITIES.get(aura);
        return opened != null && opened.contains(attackElement);
    }

    /**
     * The multiplier an aura of the given intensity contributes, clamped by {@link #MAX_AURA_VULNERABILITY}.
     *
     * <p>Pure, so the curve can be asserted without a world or an entity.
     */
    public static float auraVulnerabilityMultiplier(int intensity) {
        if (intensity <= 0) {
            return 1.0f;
        }
        return 1.0f + Math.min(VULNERABILITY_PER_INTENSITY * intensity, MAX_AURA_VULNERABILITY);
    }

    /**
     * Damage multiplier from whatever auras {@code target} is currently carrying, against an incoming hit of
     * {@code attackElement}.
     *
     * <p>The strongest single opening applies rather than the product of all of them. An entity cannot be
     * both Wet and Burning at a meaningful intensity for long — Steam resolves that — and multiplying
     * openings together would make a brief overlap spike the damage far past either aura's ceiling.
     *
     * @return 1.0 when the target carries no aura that opens it to this element
     */
    public static float getAuraVulnerabilityMultiplier(@Nullable LivingEntity target,
                                                       @Nullable ResourceLocation attackElement) {
        if (target == null || attackElement == null) {
            return 1.0f;
        }

        float strongest = 1.0f;
        for (AfflictionSnapshot snapshot : ElementAPI.getElements(target)) {
            if (opensVulnerability(snapshot.elementId(), attackElement)) {
                strongest = Math.max(strongest, auraVulnerabilityMultiplier(snapshot.intensity()));
            }
        }
        return strongest;
    }

    // ===== ONE MATCHUP PER DAMAGE EVENT =====
    //
    // Both tables above are matchups, and a single hit passes both. DamageEffect multiplies by the
    // element-pair table and then calls hurt, which fires the LivingHurtEvent that
    // ElementCombatMatchupHandler answers with the alignment table. Left to compound, a Light skill against
    // a Darkness monster would take 2.0 from the pair table and another 2.0 from the alignment table for
    // 4.0, and a Darkness skill against a Darkness monster would have its 0.5 cancelled back to 1.0 by an
    // attacker of Light dominance. The marker below makes the two mutually exclusive for one event:
    // whichever table has already spoken is the one that governs the hit.
    //
    // Arbitration lives here, in the matchup authority, rather than in either call site: there is still one
    // set of tables and one place that decides which of them applies.

    /** The victim whose in-flight damage event has already had an element-pair multiplier applied. */
    private static final ThreadLocal<UUID> PAIR_MATCHUP_APPLIED = new ThreadLocal<>();

    /**
     * Records that {@code victimId}'s next damage event already carries an element-pair multiplier.
     *
     * <p>Held per thread — a dedicated server, an integrated server and a test JVM are each their own — and
     * keyed by victim so a nested hit on a different entity is unaffected.
     *
     * <p>Must be paired with {@link #consumePairMatchupApplied} in a {@code finally}. A hit that never
     * reaches {@link ElementCombatMatchupHandler} — an invulnerable target, a cancelled event — would
     * otherwise leave the marker set for whatever the same thread damages next.
     */
    public static void markPairMatchupApplied(@Nullable UUID victimId) {
        if (victimId == null) return;
        PAIR_MATCHUP_APPLIED.set(victimId);
    }

    /**
     * Clears the marker and reports whether it named {@code victimId}.
     *
     * <p>Consuming rather than peeking is what bounds the suppression to one event: reading the marker ends
     * it, so a second hit cannot inherit the first hit's exemption. A marker naming a different victim is
     * left alone, so a nested hit cannot strip the exemption from the event that armed it.
     */
    public static boolean consumePairMatchupApplied(@Nullable UUID victimId) {
        UUID marked = PAIR_MATCHUP_APPLIED.get();
        if (marked == null || !marked.equals(victimId)) return false;
        PAIR_MATCHUP_APPLIED.remove();
        return true;
    }

    /**
     * Calculates the damage multiplier for an attack from {@code attacker} against {@code target}.
     *
     * <p>Returns 1.0 when the element-pair table has already scaled this hit, so exactly one matchup ever
     * reaches one damage event. This is {@link ElementCombatMatchupHandler}'s entry point and consumes the
     * per-event marker, which is why it must be called once per event; {@link #getMatchupMultiplier} answers
     * the same question about two alignments with no side effect.
     */
    public static float calculateMatchupMultiplier(@Nullable LivingEntity attacker, @Nullable LivingEntity target) {
        if (attacker == null || target == null) return 1.0f;
        if (consumePairMatchupApplied(target.getUUID())) return 1.0f;

        Alignment attackerAlignment = getEntityAlignment(attacker);
        Alignment targetAlignment = getEntityAlignment(target);

        return getMatchupMultiplier(attackerAlignment, targetAlignment);
    }

    /**
     * Calculates multiplier between two elemental alignments.
     */
    public static float getMatchupMultiplier(@Nonnull Alignment attacker, @Nonnull Alignment target) {
        if (attacker == Alignment.LIGHT && target == Alignment.DARK) return 2.0f;
        if (attacker == Alignment.DARK && target == Alignment.LIGHT) return 2.0f;
        return 1.0f;
    }

    /**
     * Maps an element ID to its corresponding alignment via {@link ElementRegistry#getAlignment(ResourceLocation)}.
     */
    @Nonnull
    public static Alignment getElementAlignment(@Nullable ResourceLocation elementId) {
        if (elementId == null) return Alignment.NEUTRAL;
        return switch (ElementRegistry.getAlignment(elementId)) {
            case ElementRegistry.ALIGNMENT_LIGHT -> Alignment.LIGHT;
            case ElementRegistry.ALIGNMENT_DARK -> Alignment.DARK;
            default -> Alignment.NEUTRAL;
        };
    }

    /**
     * Resolves the current elemental alignment of a living entity.
     */
    @Nonnull
    public static Alignment getEntityAlignment(@Nonnull LivingEntity entity) {
        if (entity instanceof Player player) {
            AlignmentManager.Dominance dominance = AlignmentManager.getDominance(player.getUUID());
            if (dominance == AlignmentManager.Dominance.LIGHT) return Alignment.LIGHT;
            if (dominance == AlignmentManager.Dominance.DARK) return Alignment.DARK;

            // For Balanced dominance, check active element afflictions
            Optional<AfflictionSnapshot> active = ElementAPI.getHighestPriority(player);
            if (active.isPresent()) {
                return getElementAlignment(active.get().elementId());
            }
            return Alignment.NEUTRAL;
        }

        // 1. Check persistent NBT tag "duality:element"
        CompoundTag tag = entity.getPersistentData();
        if (tag.contains("duality:element")) {
            String elemStr = tag.getString("duality:element");
            ResourceLocation elementId = ResourceLocation.tryParse(elemStr);
            if (elementId != null) {
                return getElementAlignment(elementId);
            }
        }

        // 2. Check active element afflictions on entity
        Optional<AfflictionSnapshot> active = ElementAPI.getHighestPriority(entity);
        if (active.isPresent()) {
            return getElementAlignment(active.get().elementId());
        }

        // 3. Entity-type default alignment heuristics
        if (entity instanceof IronGolem || entity instanceof SnowGolem || entity instanceof Villager || entity instanceof Allay) {
            return Alignment.LIGHT;
        }

        // Default only inherently dark/abyssal hostiles to DARK; generic Enemy defaults to NEUTRAL
        // so Light-aligned players do not silently deal 2x melee damage to every vanilla mob.
        if (entity instanceof Enemy) {
            if (entity instanceof WitherBoss
                    || entity instanceof WitherSkeleton
                    || entity instanceof Warden
                    || entity instanceof WardenDragonEntity
                    || entity instanceof EnderDragon
                    || entity instanceof Phantom
                    || entity instanceof EnderMan) {
                return Alignment.DARK;
            }
            return Alignment.NEUTRAL;
        }

        return Alignment.NEUTRAL;
    }
}
