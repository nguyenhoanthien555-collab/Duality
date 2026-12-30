package com.ember.duality.resonance;

import com.ember.duality.Duality;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ResonanceBonuses {

    // One seed per attribute, not one modifier per attribute. The seeds below are combined with the
    // resonance's own id in modifierId(), so two sets that raise the same attribute hold two separate
    // modifiers. Sharing a single UUID per attribute meant the second set to activate called
    // removeModifier on the first set's modifier and replaced it: Divine Covenant (+15% attack, +4 HP)
    // and Dragon Ascension (+8% attack, +2 HP) are five items across three slot types and are worn
    // together easily, yet only whichever activated last was granted. Worse, unequipping either one
    // removed the shared modifier outright, so the surviving set silently lost its bonus until it was
    // re-activated. Three attributes collided this way: ATTACK_DAMAGE, MAX_HEALTH and ARMOR.
    private static final UUID DMG_ID = UUID.fromString("e1a2b3c4-6001-4000-8000-000000000001");
    private static final UUID DEF_ID = UUID.fromString("e1a2b3c4-6001-4000-8000-000000000002");
    private static final UUID SPD_ID = UUID.fromString("e1a2b3c4-6001-4000-8000-000000000003");
    private static final UUID HP_ID  = UUID.fromString("e1a2b3c4-6001-4000-8000-000000000004");
    private static final UUID TUF_ID = UUID.fromString("e1a2b3c4-6001-4000-8000-000000000006");
    private static final UUID KB_ID  = UUID.fromString("e1a2b3c4-6001-4000-8000-000000000007");

    /** Internal cooldown for Equilibrium Conduit's Eclipse heal/mana refund (40 ticks = 2s). */
    private static final long ECLIPSE_REFUND_COOLDOWN_TICKS = 40L;
    private static final double ECLIPSE_MANA_REFUND = 12.0;
    private static final float ECLIPSE_HEAL_AMOUNT = 2.0f;
    /** Catalyst Flow brief mana regen boost: doubled regen for 60 ticks (3s), 80-tick (4s) cooldown. */
    private static final int CATALYST_REGEN_TICKS = 60;
    private static final int CATALYST_REGEN_COOLDOWN_TICKS = 80;
    private static final Map<UUID, Long> LAST_ECLIPSE_REFUND_TICK = new ConcurrentHashMap<>();

    /**
     * Additive spell-power bonus from all active equipment sets and Elemental Pair Resonances.
     * Read by {@code DamageEffect} so resonance sets empower spells alongside melee swings.
     */
    public static double spellPowerBonus(@Nullable Player player) {
        if (player == null) return 0.0;
        Set<ResourceLocation> active = ResonanceManager.getActive(player.getUUID());
        if (active.isEmpty()) return 0.0;
        double bonus = 0.0;
        for (ResourceLocation id : active) {
            bonus += switch (id.getPath()) {
                case "divine_covenant", "isolation_oath", "sovereigns_echo" -> 0.15;
                case "solar_vanguard", "blood_pact", "equilibrium_triad" -> 0.12;
                case "twilight_accord", "attuned_focus", "stormborn", "chrono_weaver" -> 0.10;
                case "dragon_ascension" -> 0.08;
                default -> 0.0;
            };
        }
        return bonus;
    }

    /** Mana-cost multiplier granted by Elemental Pair Resonances (0.90x with Attuned Focus). */
    public static double manaCostMultiplier(@Nullable Player player) {
        if (player == null) return 1.0;
        return ResonanceManager.getActive(player.getUUID()).contains(ResonanceManager.ATTUNED_FOCUS)
                ? 0.90
                : 1.0;
    }

    /**
     * Called when a player triggers an elemental reaction (resolved from {@code ReactionPreEvent} /
     * {@code ReactionTriggeredEvent} inside {@code CodexManager}).
     */
    public static void onPlayerReactionTriggered(@Nonnull ServerPlayer player, @Nonnull ResourceLocation reactionId) {
        Set<ResourceLocation> active = ResonanceManager.getActive(player.getUUID());
        if (active.isEmpty()) return;

        if ("eclipse".equals(reactionId.getPath()) && active.contains(ResonanceManager.EQUILIBRIUM_CONDUIT)) {
            long now = player.level().getGameTime();
            Long last = LAST_ECLIPSE_REFUND_TICK.get(player.getUUID());
            if (last == null || now - last >= ECLIPSE_REFUND_COOLDOWN_TICKS || now < last) {
                LAST_ECLIPSE_REFUND_TICK.put(player.getUUID(), now);
                player.heal(ECLIPSE_HEAL_AMOUNT);
                PlayerSkillController.grantMana(player, ECLIPSE_MANA_REFUND);
            }
        } else if (active.contains(ResonanceManager.CATALYST_FLOW)) {
            PlayerSkillController.grantManaRegenBoost(player, CATALYST_REGEN_TICKS, CATALYST_REGEN_COOLDOWN_TICKS);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_ECLIPSE_REFUND_TICK.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        LAST_ECLIPSE_REFUND_TICK.clear();
    }

    /**
     * The modifier id a given set uses for a given attribute.
     *
     * <p>Derived rather than random because {@code addPermanentModifier} writes the id into the
     * player's saved attribute map: a per-session id would be unremovable after a rejoin and would
     * accumulate on every login.
     */
    private static UUID modifierId(@Nonnull String set, @Nonnull UUID slot) {
        return UUID.nameUUIDFromBytes(("duality:resonance:" + set + ':' + slot).getBytes(StandardCharsets.UTF_8));
    }

    private ResonanceBonuses() {}

    private static ServerPlayer findPlayer(UUID pid) {
        var server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        for (var level : server.getAllLevels()) {
            var player = level.getPlayerByUUID(pid);
            if (player instanceof ServerPlayer sp) return sp;
        }
        return null;
    }

    @SubscribeEvent
    public static void onActivated(ResonanceEvents.ResonanceActivated event) {
        UUID pid = event.getPlayerId();
        ServerPlayer player = findPlayer(pid);
        if (player == null) return;

        switch (event.getProfile().getResonanceId().getPath()) {
            case "divine_covenant" -> {
                addAttr(player, Attributes.ATTACK_DAMAGE, "divine_covenant", DMG_ID, 0.15);
                addAttr(player, Attributes.MAX_HEALTH, "divine_covenant", HP_ID, 4.0);
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, Integer.MAX_VALUE, 0, false, false));
            }
            case "isolation_oath" -> {
                addAttr(player, Attributes.ATTACK_DAMAGE, "isolation_oath", DMG_ID, 0.15);
                addAttr(player, Attributes.MOVEMENT_SPEED, "isolation_oath", SPD_ID, 0.20);
            }
            case "twilight_accord" -> {
                addAttr(player, Attributes.ATTACK_DAMAGE, "twilight_accord", DMG_ID, 0.10);
                addAttr(player, Attributes.ARMOR, "twilight_accord", DEF_ID, 4.0);
            }
            case "warden_legacy" -> {
                addAttr(player, Attributes.ARMOR, "warden_legacy", DEF_ID, 8.0);
                addAttr(player, Attributes.ARMOR_TOUGHNESS, "warden_legacy", TUF_ID, 4.0);
                addAttr(player, Attributes.KNOCKBACK_RESISTANCE, "warden_legacy", KB_ID, 0.5);
            }
            case "dragon_ascension" -> {
                addAttr(player, Attributes.ATTACK_DAMAGE, "dragon_ascension", DMG_ID, 0.08);
                addAttr(player, Attributes.MAX_HEALTH, "dragon_ascension", HP_ID, 2.0);
            }
            case "solar_vanguard" -> {
                addAttr(player, Attributes.ATTACK_DAMAGE, "solar_vanguard", DMG_ID, 0.12);
                addAttr(player, Attributes.ARMOR, "solar_vanguard", DEF_ID, 4.0);
                addAttr(player, Attributes.MAX_HEALTH, "solar_vanguard", HP_ID, 2.0);
            }
            case "stormborn" -> {
                addAttr(player, Attributes.ATTACK_DAMAGE, "stormborn", DMG_ID, 0.10);
                addAttr(player, Attributes.MOVEMENT_SPEED, "stormborn", SPD_ID, 0.12);
            }
            case "frostbound" -> {
                addAttr(player, Attributes.ARMOR, "frostbound", DEF_ID, 6.0);
                addAttr(player, Attributes.ARMOR_TOUGHNESS, "frostbound", TUF_ID, 2.0);
                addAttr(player, Attributes.KNOCKBACK_RESISTANCE, "frostbound", KB_ID, 0.25);
            }
            case "blood_pact" -> {
                addAttr(player, Attributes.ATTACK_DAMAGE, "blood_pact", DMG_ID, 0.16);
                addAttr(player, Attributes.MAX_HEALTH, "blood_pact", HP_ID, 4.0);
                addAttr(player, Attributes.ATTACK_SPEED, "blood_pact", SPD_ID, 0.08);
            }
            case "chrono_weaver" -> {
                addAttr(player, Attributes.ATTACK_DAMAGE, "chrono_weaver", DMG_ID, 0.10);
                addAttr(player, Attributes.MOVEMENT_SPEED, "chrono_weaver", SPD_ID, 0.14);
                addAttr(player, Attributes.ATTACK_SPEED, "chrono_weaver", TUF_ID, 0.10);
            }
            case "sovereigns_echo" -> {
                addAttr(player, Attributes.ATTACK_DAMAGE, "sovereigns_echo", DMG_ID, 0.18);
                addAttr(player, Attributes.ARMOR, "sovereigns_echo", DEF_ID, 6.0);
                addAttr(player, Attributes.ARMOR_TOUGHNESS, "sovereigns_echo", TUF_ID, 4.0);
                addAttr(player, Attributes.MAX_HEALTH, "sovereigns_echo", HP_ID, 6.0);
                addAttr(player, Attributes.KNOCKBACK_RESISTANCE, "sovereigns_echo", KB_ID, 0.40);
            }
            case "equilibrium_triad" -> {
                addAttr(player, Attributes.ATTACK_DAMAGE, "equilibrium_triad", DMG_ID, 0.12);
                addAttr(player, Attributes.ARMOR, "equilibrium_triad", DEF_ID, 4.0);
                addAttr(player, Attributes.MAX_HEALTH, "equilibrium_triad", HP_ID, 4.0);
            }
        }
        Duality.LOGGER.info("Resonance bonus: {} → {}", event.getProfile().getDisplayName(), player.getName().getString());
    }

    @SubscribeEvent
    public static void onDeactivated(ResonanceEvents.ResonanceDeactivated event) {
        UUID pid = event.getPlayerId();
        ServerPlayer player = findPlayer(pid);
        if (player == null) return;

        switch (event.getProfile().getResonanceId().getPath()) {
            case "divine_covenant" -> {
                remAttr(player, Attributes.ATTACK_DAMAGE, "divine_covenant", DMG_ID);
                remAttr(player, Attributes.MAX_HEALTH, "divine_covenant", HP_ID);
                // Only the covenant's own Regeneration. A bare removeEffect also stripped a potion or
                // golden apple the player had just drunk, because the two are the same effect id. The
                // covenant grants Integer.MAX_VALUE ticks and nothing else in the game comes close, so
                // the remaining duration identifies the source without tracking it separately.
                MobEffectInstance regen = player.getEffect(MobEffects.REGENERATION);
                if (regen != null && regen.getDuration() > Integer.MAX_VALUE / 2) {
                    player.removeEffect(MobEffects.REGENERATION);
                }
            }
            case "isolation_oath" -> {
                remAttr(player, Attributes.ATTACK_DAMAGE, "isolation_oath", DMG_ID);
                remAttr(player, Attributes.MOVEMENT_SPEED, "isolation_oath", SPD_ID);
            }
            case "twilight_accord" -> {
                remAttr(player, Attributes.ATTACK_DAMAGE, "twilight_accord", DMG_ID);
                remAttr(player, Attributes.ARMOR, "twilight_accord", DEF_ID);
            }
            case "warden_legacy" -> {
                remAttr(player, Attributes.ARMOR, "warden_legacy", DEF_ID);
                remAttr(player, Attributes.ARMOR_TOUGHNESS, "warden_legacy", TUF_ID);
                remAttr(player, Attributes.KNOCKBACK_RESISTANCE, "warden_legacy", KB_ID);
            }
            case "dragon_ascension" -> {
                remAttr(player, Attributes.ATTACK_DAMAGE, "dragon_ascension", DMG_ID);
                remAttr(player, Attributes.MAX_HEALTH, "dragon_ascension", HP_ID);
            }
            case "solar_vanguard" -> {
                remAttr(player, Attributes.ATTACK_DAMAGE, "solar_vanguard", DMG_ID);
                remAttr(player, Attributes.ARMOR, "solar_vanguard", DEF_ID);
                remAttr(player, Attributes.MAX_HEALTH, "solar_vanguard", HP_ID);
            }
            case "stormborn" -> {
                remAttr(player, Attributes.ATTACK_DAMAGE, "stormborn", DMG_ID);
                remAttr(player, Attributes.MOVEMENT_SPEED, "stormborn", SPD_ID);
            }
            case "frostbound" -> {
                remAttr(player, Attributes.ARMOR, "frostbound", DEF_ID);
                remAttr(player, Attributes.ARMOR_TOUGHNESS, "frostbound", TUF_ID);
                remAttr(player, Attributes.KNOCKBACK_RESISTANCE, "frostbound", KB_ID);
            }
            case "blood_pact" -> {
                remAttr(player, Attributes.ATTACK_DAMAGE, "blood_pact", DMG_ID);
                remAttr(player, Attributes.MAX_HEALTH, "blood_pact", HP_ID);
                remAttr(player, Attributes.ATTACK_SPEED, "blood_pact", SPD_ID);
            }
            case "chrono_weaver" -> {
                remAttr(player, Attributes.ATTACK_DAMAGE, "chrono_weaver", DMG_ID);
                remAttr(player, Attributes.MOVEMENT_SPEED, "chrono_weaver", SPD_ID);
                remAttr(player, Attributes.ATTACK_SPEED, "chrono_weaver", TUF_ID);
            }
            case "sovereigns_echo" -> {
                remAttr(player, Attributes.ATTACK_DAMAGE, "sovereigns_echo", DMG_ID);
                remAttr(player, Attributes.ARMOR, "sovereigns_echo", DEF_ID);
                remAttr(player, Attributes.ARMOR_TOUGHNESS, "sovereigns_echo", TUF_ID);
                remAttr(player, Attributes.MAX_HEALTH, "sovereigns_echo", HP_ID);
                remAttr(player, Attributes.KNOCKBACK_RESISTANCE, "sovereigns_echo", KB_ID);
            }
            case "equilibrium_triad" -> {
                remAttr(player, Attributes.ATTACK_DAMAGE, "equilibrium_triad", DMG_ID);
                remAttr(player, Attributes.ARMOR, "equilibrium_triad", DEF_ID);
                remAttr(player, Attributes.MAX_HEALTH, "equilibrium_triad", HP_ID);
            }
        }
    }

    private static void addAttr(ServerPlayer p, net.minecraft.world.entity.ai.attributes.Attribute a,
                                @Nonnull String set, UUID slot, double v) {
        var inst = p.getAttribute(a); if (inst == null) return;
        UUID id = modifierId(set, slot);
        inst.removeModifier(id);
        // KNOCKBACK_RESISTANCE belongs with the additive attributes, not the multiplicative ones: its base
        // value is 0, and MULTIPLY_BASE scales base-plus-additions, so 0.5 against a bare player resolved
        // to 0.0 * 0.5 = nothing at all. Warden Legacy advertised +50% knockback resistance and granted it
        // only to a player already wearing netherite. It is a 0-1 scalar, and ADDITION is what vanilla
        // armour itself uses for it.
        var op = (a == Attributes.MAX_HEALTH || a == Attributes.ARMOR || a == Attributes.ARMOR_TOUGHNESS
                || a == Attributes.KNOCKBACK_RESISTANCE)
                ? AttributeModifier.Operation.ADDITION
                : AttributeModifier.Operation.MULTIPLY_BASE;
        inst.addPermanentModifier(new AttributeModifier(id, "Resonance", v, op));
    }
    private static void remAttr(ServerPlayer p, net.minecraft.world.entity.ai.attributes.Attribute a,
                                @Nonnull String set, UUID slot) {
        var inst = p.getAttribute(a); if (inst != null) inst.removeModifier(modifierId(set, slot));
    }
}
