package com.ember.duality.equipment.effect;

/**
 * The engine hook points an {@link EquipmentEffect} can bind to.
 *
 * <p>This enum is deliberately closed: each constant corresponds to exactly one event subscription
 * (or query path) inside {@link EquipmentEffectEngine}. Content never needs a new trigger — it
 * composes existing triggers with {@link EquipmentCondition}s. Adding a constant here is an
 * engine-level change and must be paired with a dispatch site.
 */
public enum EquipmentTrigger {

    /**
     * No event. The effect contributes passive attribute modifiers for as long as the item is
     * equipped, via {@link EquipmentEffectType#collectAttributes}.
     */
    PASSIVE,

    /** The wearer dealt damage to another entity. Context target is the victim. */
    ATTACK,

    /** The wearer took damage. Context target is the attacker when one exists. */
    DAMAGE_TAKEN,

    /** The wearer killed an entity. Context target is the victim. */
    KILL,

    /** The wearer finished casting an Element Skill. Context target is the skill target when one exists. */
    SKILL_CAST,

    /**
     * Query-only. Never dispatched as an event; consulted by
     * {@link EquipmentEffectEngine#multiplierFor} while Element Skill damage is being resolved.
     */
    SKILL_DAMAGE,

    /**
     * Query-only. Consulted by {@link EquipmentEffectEngine#multiplierFor} when experience is
     * dropped by a mob the wearer killed.
     */
    XP_GAIN,

    /**
     * Query-only. Consulted while elemental damage resistance is being resolved. Equipment that
     * applies a resistance penalty (a curse) contributes here. Applied as a multiplicative layer
     * in {@code ResistanceManager.calculateMultiplier}.
     */
    ELEMENT_RESISTANCE,

    /**
     * Query-only. Consulted by {@link EquipmentEffectEngine#multiplierFor} when the wearer is
     * healed, from the {@code LivingHealEvent} handler in {@code EquipmentEventBridge}.
     */
    HEALING_RECEIVED,

    /** Fired once per equipment poll cycle while the item is worn. */
    TICK
}
