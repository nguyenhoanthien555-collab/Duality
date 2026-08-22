package com.ember.duality.resonance;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nonnull;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ResonanceBonuses {

    private static final Map<UUID, Set<ResourceLocation>> activeBonuses = new HashMap<>();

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
        activeBonuses.computeIfAbsent(pid, k -> new HashSet<>()).add(event.getProfile().getResonanceId());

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
        }
        Duality.LOGGER.info("Resonance bonus: {} → {}", event.getProfile().getDisplayName(), player.getName().getString());
    }

    @SubscribeEvent
    public static void onDeactivated(ResonanceEvents.ResonanceDeactivated event) {
        UUID pid = event.getPlayerId();
        ServerPlayer player = findPlayer(pid);
        if (player == null) return;
        Set<ResourceLocation> set = activeBonuses.get(pid);
        if (set != null) set.remove(event.getProfile().getResonanceId());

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
