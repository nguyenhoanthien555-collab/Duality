package com.ember.duality.element.skill.circle;

/**
 * Authoritative casting phase of a spell circle.
 *
 * <p>The client never advances between these values on its own. Each transition arrives from the
 * server as an {@code S2CSpellCirclePacket}, so the visual can never outlive, pre-empt or contradict
 * the real cast: within a phase the client interpolates only, using the tick count the server
 * stamped on the packet.
 */
public enum SpellCirclePhase {

    /** Cast is channeling. The packet carries the server's authored cast time in ticks. */
    CHARGING,

    /** Spell resolved. Short flare-and-fade; carries no gameplay meaning. */
    RELEASE,

    /** Cast failed or was interrupted server-side. Short collapse-and-fade. */
    CANCELLED;

    /** Network-safe ordinal decode; unknown values are treated as a cancellation so nothing lingers. */
    public static SpellCirclePhase byIndex(int index) {
        SpellCirclePhase[] values = values();
        return index >= 0 && index < values.length ? values[index] : CANCELLED;
    }
}
