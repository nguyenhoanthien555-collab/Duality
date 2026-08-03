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

import java.util.*;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ResonanceBonuses {

    private static final Map<UUID, Set<ResourceLocation>> activeBonuses = new HashMap<>();
    private static final UUID DMG_ID = UUID.fromString("e1a2b3c4-6001-4000-8000-000000000001");
    private static final UUID DEF_ID = UUID.fromString("e1a2b3c4-6001-4000-8000-000000000002");
    private static final UUID SPD_ID = UUID.fromString("e1a2b3c4-6001-4000-8000-000000000003");
    private static final UUID HP_ID  = UUID.fromString("e1a2b3c4-6001-4000-8000-000000000004");
    private static final UUID TUF_ID = UUID.fromString("e1a2b3c4-6001-4000-8000-000000000006");
    private static final UUID KB_ID  = UUID.fromString("e1a2b3c4-6001-4000-8000-000000000007");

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
                addAttr(player, Attributes.ATTACK_DAMAGE, DMG_ID, 0.15);
                addAttr(player, Attributes.MAX_HEALTH, HP_ID, 4.0);
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, Integer.MAX_VALUE, 0, false, false));
            }
            case "isolation_oath" -> {
                addAttr(player, Attributes.ATTACK_DAMAGE, DMG_ID, 0.15);
                addAttr(player, Attributes.MOVEMENT_SPEED, SPD_ID, 0.20);
            }
            case "twilight_accord" -> {
                addAttr(player, Attributes.ATTACK_DAMAGE, DMG_ID, 0.10);
                addAttr(player, Attributes.ARMOR, DEF_ID, 4.0);
            }
            case "warden_legacy" -> {
                addAttr(player, Attributes.ARMOR, DEF_ID, 8.0);
                addAttr(player, Attributes.ARMOR_TOUGHNESS, TUF_ID, 4.0);
                addAttr(player, Attributes.KNOCKBACK_RESISTANCE, KB_ID, 0.5);
            }
            case "dragon_ascension" -> {
                addAttr(player, Attributes.ATTACK_DAMAGE, DMG_ID, 0.08);
                addAttr(player, Attributes.MAX_HEALTH, HP_ID, 2.0);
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
                remAttr(player, Attributes.ATTACK_DAMAGE, DMG_ID);
                remAttr(player, Attributes.MAX_HEALTH, HP_ID);
                player.removeEffect(MobEffects.REGENERATION);
            }
            case "isolation_oath" -> { remAttr(player, Attributes.ATTACK_DAMAGE, DMG_ID); remAttr(player, Attributes.MOVEMENT_SPEED, SPD_ID); }
            case "twilight_accord" -> { remAttr(player, Attributes.ATTACK_DAMAGE, DMG_ID); remAttr(player, Attributes.ARMOR, DEF_ID); }
            case "warden_legacy" -> {
                remAttr(player, Attributes.ARMOR, DEF_ID);
                remAttr(player, Attributes.ARMOR_TOUGHNESS, TUF_ID);
                remAttr(player, Attributes.KNOCKBACK_RESISTANCE, KB_ID);
            }
            case "dragon_ascension" -> { remAttr(player, Attributes.ATTACK_DAMAGE, DMG_ID); remAttr(player, Attributes.MAX_HEALTH, HP_ID); }
        }
    }

    private static void addAttr(ServerPlayer p, net.minecraft.world.entity.ai.attributes.Attribute a, UUID id, double v) {
        var inst = p.getAttribute(a); if (inst == null) return;
        inst.removeModifier(id);
        var op = (a == Attributes.MAX_HEALTH || a == Attributes.ARMOR || a == Attributes.ARMOR_TOUGHNESS)
                ? AttributeModifier.Operation.ADDITION
                : AttributeModifier.Operation.MULTIPLY_BASE;
        inst.addPermanentModifier(new AttributeModifier(id, "Resonance", v, op));
    }
    private static void remAttr(ServerPlayer p, net.minecraft.world.entity.ai.attributes.Attribute a, UUID id) {
        var inst = p.getAttribute(a); if (inst != null) inst.removeModifier(id);
    }
}
