package com.ember.duality.artifact.effect;

import com.ember.duality.Duality;
import com.ember.duality.artifact.ArtifactRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runtime engine for artifact & relic effects.
 * Polls ALL Curios slots, applies real attribute modifiers,
 * and handles combat/XP event hooks.
 *
 * UUID Strategy: Each artifact+effectType pair gets a unique deterministic UUID
 * via UUID.nameUUIDFromBytes(). This allows multiple artifacts to each contribute
 * their own modifier to the same attribute without overwriting each other.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ArtifactEffectManager {

    private static final Map<UUID, Set<ResourceLocation>> activeArtifacts = new ConcurrentHashMap<>();
    private static final Map<UUID, Double> xpBonusCache = new ConcurrentHashMap<>();

    // Prefix for deterministic UUID generation
    private static final String UUID_NAMESPACE = "duality_artifact_modifier:";

    private ArtifactEffectManager() {}

    // ===== UUID GENERATION =====

    /**
     * Generates a deterministic UUID unique to a specific artifact + effect type combination.
     * e.g., "duality:shadow_fragment" + "DAMAGE_BONUS" → unique UUID.
     */
    private static UUID modifierUUID(ResourceLocation artifactId, ArtifactEffectType type) {
        String seed = UUID_NAMESPACE + artifactId.toString() + ":" + type.name();
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Generates a deterministic UUID for relic passive damage modifier.
     */
    private static UUID relicModifierUUID(ResourceLocation relicId) {
        String seed = UUID_NAMESPACE + "relic_passive:" + relicId.toString();
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8));
    }

    // ===== POLLING =====

    /** Called by CuriosPoller with pre-scanned equipped items. */
    public static void onCuriosPoll(ServerPlayer player, Set<ResourceLocation> equipped) {
        UUID pid = player.getUUID();
        Set<ResourceLocation> previous = activeArtifacts.getOrDefault(pid, Collections.emptySet());
        Set<ResourceLocation> artifactIds = new HashSet<>();
        for (ResourceLocation id : equipped) {
            // Accept items that have either an ArtifactProfile or a RELIC_EFFECTS entry
            if (ArtifactRegistry.get(id) != null || RELIC_EFFECTS.containsKey(id.toString())) {
                artifactIds.add(id);
            }
        }
        // Remove effects for un-equipped items
        for (ResourceLocation id : previous) {
            if (!artifactIds.contains(id)) removeEffects(player, id);
        }
        // Apply effects for newly equipped items
        for (ResourceLocation id : artifactIds) {
            if (!previous.contains(id)) applyEffects(player, id);
        }
        activeArtifacts.put(pid, artifactIds);

        // Recalculate XP bonus cache
        double totalXp = 0;
        for (ResourceLocation id : artifactIds) {
            var p = ArtifactRegistry.get(id);
            if (p == null) continue;
            for (String eid : p.getEffects()) {
                ArtifactEffect eff = ArtifactEffectRegistry.get(eid);
                if (eff == null) continue;
                if (eff.type() == ArtifactEffectType.EXPERIENCE_BONUS)
                    totalXp += eff.value();
            }
        }
        xpBonusCache.put(pid, totalXp);
    }

    // ===== EFFECT APPLICATION =====

    private static void applyEffects(ServerPlayer player, ResourceLocation artifactId) {
        // Apply ArtifactProfile effects (artifacts use typed effect registry)
        var profile = ArtifactRegistry.get(artifactId);
        if (profile != null) {
            for (String effectId : profile.getEffects()) {
                ArtifactEffect effect = ArtifactEffectRegistry.get(effectId);
                if (effect == null) continue;
                UUID uid = modifierUUID(artifactId, effect.type());
                double v = effect.value();
                switch (effect.type()) {
                    case DAMAGE_BONUS ->
                        applyAttr(player, Attributes.ATTACK_DAMAGE, uid, "Duality:" + artifactId.getPath() + ":DMG", v, AttributeModifier.Operation.MULTIPLY_BASE);
                    case DEFENSE_BONUS ->
                        applyAttr(player, Attributes.ARMOR, uid, "Duality:" + artifactId.getPath() + ":ARM", v, AttributeModifier.Operation.ADDITION);
                    case MOVEMENT_SPEED ->
                        applyAttr(player, Attributes.MOVEMENT_SPEED, uid, "Duality:" + artifactId.getPath() + ":SPD", v, AttributeModifier.Operation.MULTIPLY_BASE);
                    case MAX_HEALTH ->
                        applyAttr(player, Attributes.MAX_HEALTH, uid, "Duality:" + artifactId.getPath() + ":HP", v, AttributeModifier.Operation.ADDITION);
                    case KNOCKBACK_RESIST ->
                        applyAttr(player, Attributes.KNOCKBACK_RESISTANCE, uid, "Duality:" + artifactId.getPath() + ":KB", v, AttributeModifier.Operation.ADDITION);
                    case ARMOR_TOUGHNESS ->
                        applyAttr(player, Attributes.ARMOR_TOUGHNESS, uid, "Duality:" + artifactId.getPath() + ":TGH", v, AttributeModifier.Operation.ADDITION);
                }
            }
        }

        // Apply relic passive damage bonus (relics use the flat RELIC_EFFECTS map)
        Double relicDmg = RELIC_EFFECTS.get(artifactId.toString());
        if (relicDmg != null) {
            UUID uid = relicModifierUUID(artifactId);
            applyAttr(player, Attributes.ATTACK_DAMAGE, uid,
                    "Duality:" + artifactId.getPath() + ":RelicDMG", relicDmg,
                    AttributeModifier.Operation.MULTIPLY_BASE);
        }
    }

    private static void removeEffects(ServerPlayer player, ResourceLocation artifactId) {
        // Remove ArtifactProfile effects
        var profile = ArtifactRegistry.get(artifactId);
        if (profile != null) {
            for (String effectId : profile.getEffects()) {
                ArtifactEffect effect = ArtifactEffectRegistry.get(effectId);
                if (effect == null) continue;
                UUID uid = modifierUUID(artifactId, effect.type());
                switch (effect.type()) {
                    case DAMAGE_BONUS -> removeAttr(player, Attributes.ATTACK_DAMAGE, uid);
                    case DEFENSE_BONUS -> removeAttr(player, Attributes.ARMOR, uid);
                    case MOVEMENT_SPEED -> removeAttr(player, Attributes.MOVEMENT_SPEED, uid);
                    case MAX_HEALTH -> removeAttr(player, Attributes.MAX_HEALTH, uid);
                    case KNOCKBACK_RESIST -> removeAttr(player, Attributes.KNOCKBACK_RESISTANCE, uid);
                    case ARMOR_TOUGHNESS -> removeAttr(player, Attributes.ARMOR_TOUGHNESS, uid);
                    default -> {}
                }
            }
        }

        // Remove relic passive
        if (RELIC_EFFECTS.containsKey(artifactId.toString())) {
            UUID uid = relicModifierUUID(artifactId);
            removeAttr(player, Attributes.ATTACK_DAMAGE, uid);
        }
    }

    // ===== COMBAT HOOKS =====

    @SubscribeEvent
    public static void onPlayerHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        LivingEntity target = event.getEntity();
        if (target == null || !target.isAlive()) return;

        Set<ResourceLocation> equipped = activeArtifacts.get(player.getUUID());
        if (equipped == null || equipped.isEmpty()) return;

        for (ResourceLocation id : equipped) {
            String path = id.getPath();
            if (path.equals("relic_of_flames")) {
                target.setSecondsOnFire(4);
            } else if (path.equals("relic_of_frost") || path.equals("frost_crystal")) {
                target.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 60, 1, false, false));
            } else if (path.equals("relic_of_lightning") || path.equals("lightning_orb")) {
                if (player.getRandom().nextFloat() < 0.20f) {
                    target.hurt(player.level().damageSources().lightningBolt(), 4.0f);
                }
            } else if (path.equals("relic_of_blood") || path.equals("void_heart")) {
                player.heal(1.5f);
            } else if (path.equals("relic_of_sol") || path.equals("sunfire_emblem")) {
                if (target.isInvertedHealAndHarm()) {
                    event.setAmount(event.getAmount() * 1.25f); // +25% vs undead
                }
            }
        }
    }

    @SubscribeEvent
    public static void onXpDrop(LivingExperienceDropEvent event) {
        if (event.getAttackingPlayer() == null) return;
        ServerPlayer player = (ServerPlayer) event.getAttackingPlayer();
        double xpBonus = xpBonusCache.getOrDefault(player.getUUID(), 0.0);
        if (xpBonus > 0) {
            event.setDroppedExperience((int)(event.getDroppedExperience() * (1.0 + xpBonus)));
        }
    }

    // ===== HELPERS =====

    private static void applyAttr(ServerPlayer p, net.minecraft.world.entity.ai.attributes.Attribute a,
                                   UUID id, String name, double v, AttributeModifier.Operation op) {
        AttributeInstance inst = p.getAttribute(a);
        if (inst == null) return;
        inst.removeModifier(id);
        if (Math.abs(v) > 0.001) inst.addTransientModifier(new AttributeModifier(id, name, v, op));
    }

    private static void removeAttr(ServerPlayer p, net.minecraft.world.entity.ai.attributes.Attribute a, UUID id) {
        AttributeInstance inst = p.getAttribute(a);
        if (inst != null) inst.removeModifier(id);
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        clearPlayer(event.getEntity().getUUID());
    }

    public static void clearPlayer(UUID pid) {
        activeArtifacts.remove(pid);
        xpBonusCache.remove(pid);
    }

    // ===== RELIC PASSIVE EFFECTS (real stat bonuses) =====
    // Each relic gives a real damage bonus based on its theme.
    // HashMap used instead of Map.of() to support >10 entries.
    private static final Map<String, Double> RELIC_EFFECTS;
    static {
        Map<String, Double> m = new HashMap<>();
        // Original relics
        m.put("duality:darkness_core",   0.15);  // +15% darkness damage
        m.put("duality:nether_soul",     0.12);  // +12% darkness damage
        m.put("duality:dragon_essence",  0.18);  // +18% universal damage
        m.put("duality:void_crystal",    0.10);  // +10% damage
        m.put("duality:duality_fragment",0.12);  // +12% balanced damage
        m.put("duality:celestial_core",  0.15);  // +15% light damage
        m.put("duality:origin_fragment", 0.15);  // +15% universal damage
        // Content Sprint relics
        m.put("duality:relic_of_sol",       0.15);  // +15% light damage
        m.put("duality:relic_of_luna",      0.15);  // +15% dark damage
        m.put("duality:relic_of_aether",    0.15);  // +15% light damage
        m.put("duality:relic_of_abyss",     0.15);  // +15% dark damage
        m.put("duality:relic_of_time",      0.12);  // +12% balanced damage
        m.put("duality:relic_of_war",       0.12);  // +12% universal damage
        m.put("duality:relic_of_peace",     0.12);  // +12% light damage
        m.put("duality:relic_of_storms",    0.12);  // +12% universal damage
        m.put("duality:relic_of_frost",     0.12);  // +12% universal damage
        m.put("duality:relic_of_flames",    0.12);  // +12% universal damage
        m.put("duality:relic_of_blood",     0.12);  // +12% dark damage
        m.put("duality:relic_of_lightning", 0.12);  // +12% universal damage
        m.put("duality:relic_of_shadows",   0.12);  // +12% dark damage
        m.put("duality:relic_of_harmony",   0.15);  // +15% balanced damage
        m.put("duality:relic_of_void",      0.15);  // +15% universal damage
        RELIC_EFFECTS = Collections.unmodifiableMap(m);
    }
}
