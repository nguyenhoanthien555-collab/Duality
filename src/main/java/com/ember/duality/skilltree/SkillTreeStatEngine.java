package com.ember.duality.skilltree;

import com.ember.duality.Duality;
import com.ember.duality.combat.dash.PhantomDashHandler;
import com.ember.duality.combat.dash.PhantomDashMechanics;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Passive stat &amp; combat modifier engine for the 12-Branch Committed Anime Skill Tree.
 *
 * <p>Applies transient UUID {@link AttributeModifier}s for Nodes 0..4 (stripped cleanly on
 * {@code Reincarnation Seal} reset), exposes passive query hooks for mana/cooldown/spell/reaction/
 * crit/armor-pierce scaling, and registers the {@link PhantomDashHandler.DashModifierProvider}
 * hook for the {@link AnimeBranchId#HEAVENLY_FLASH} path.</p>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class SkillTreeStatEngine {

    public static final UUID UUID_ATTACK_DAMAGE =
            UUID.fromString("d0a11751-a122-4000-8000-000000000001");
    public static final UUID UUID_ATTACK_SPEED =
            UUID.fromString("d0a11751-a122-4000-8000-000000000002");
    public static final UUID UUID_MOVE_SPEED =
            UUID.fromString("d0a11751-a122-4000-8000-000000000003");
    public static final UUID UUID_MAX_HEALTH =
            UUID.fromString("d0a11751-a122-4000-8000-000000000004");
    public static final UUID UUID_KNOCKBACK_RESIST =
            UUID.fromString("d0a11751-a122-4000-8000-000000000005");

    /** Pure, Minecraft-free snapshot of cumulative passive stats for a branch at a given node count. */
    public record BranchStatProfile(
            double attackDamageBonus,
            double attackSpeedBonus,
            double moveSpeedBonus,
            double maxHealthBonus,
            double knockbackResistBonus,
            double manaRegenMultiplier,
            double maxManaBonus,
            double skillCooldownMultiplier,
            double spellPowerBonus,
            double reactionDamageBonus,
            double critBonus,
            double armorPierceBonus
    ) {
        public static final BranchStatProfile NONE = new BranchStatProfile(
                0.0, 0.0, 0.0, 0.0, 0.0,
                1.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0);
    }

    private static final PhantomDashHandler.DashModifierProvider HEAVENLY_DASH_PROVIDER =
            new PhantomDashHandler.DashModifierProvider() {
                @Override
                public int maxCharges(ServerPlayer player) {
                    return heavenlyMaxCharges(heavenlyUnlockedNodes(player));
                }

                @Override
                public int maxAirSteps(ServerPlayer player) {
                    return heavenlyMaxAirSteps(heavenlyUnlockedNodes(player));
                }

                @Override
                public double rangeMultiplier(ServerPlayer player) {
                    return heavenlyRangeMultiplier(heavenlyUnlockedNodes(player));
                }

                @Override
                public double cooldownMultiplier(ServerPlayer player) {
                    return heavenlyCooldownMultiplier(heavenlyUnlockedNodes(player));
                }

                @Override
                public void onDashPassThroughEntity(ServerPlayer player, LivingEntity target) {
                    SkillTreeMilestoneProcs.onHeavenlyDashPassThrough(player, target);
                    if (hasBranchNode(player, AnimeBranchId.HEAVENLY_FLASH, SkillTreeCatalog.CAPSTONE_NODE_INDEX)) {
                        com.ember.duality.skilltree.skill.AnimeCapstoneExecutor.triggerHeavenlyDelayedCut(player, target);
                    }
                }
            };

    static {
        registerDashModifiers();
    }

    private SkillTreeStatEngine() {}

    /** Installs the Heavenly Flash dash modifier provider onto Wave 2's {@link PhantomDashHandler}. */
    public static void registerDashModifiers() {
        PhantomDashHandler.setModifierProvider(HEAVENLY_DASH_PROVIDER);
    }

    // ===== PURE STAT COMPUTATION (MINECRAFT-FREE) =====

    /**
     * Computes cumulative passive stat bonuses for {@code branch} with {@code unlockedNodeCount}
     * nodes unlocked ({@code 0..20}). Milestones 4, 9, 14 drive active VFX/SFX procs in
     * {@link SkillTreeMilestoneProcs}; Node 19 is the Capstone Ultimate.
     */
    @Nonnull
    public static BranchStatProfile computeProfile(@Nullable AnimeBranchId branch, int unlockedNodeCount) {
        if (branch == null || unlockedNodeCount <= 0) {
            return BranchStatProfile.NONE;
        }
        int n = Math.min(unlockedNodeCount, SkillTreeCatalog.NODES_PER_BRANCH);

        double atkDmg = 0.0;
        double atkSpd = 0.0;
        double moveSpd = 0.0;
        double maxHp = 0.0;
        double kbResist = 0.0;
        double manaRegenAdd = 0.0;
        double maxMana = 0.0;
        double cdr = 0.0;
        double spellPower = 0.0;
        double reactionDmg = 0.0;
        double crit = 0.0;
        double armorPierce = 0.0;

        switch (branch) {
            case BLACK_FLASH -> {
                if (n >= 1) atkDmg += 0.015;
                if (n >= 2) atkSpd += 0.02;
                if (n >= 3) maxHp += 1.0;
                if (n >= 4) crit += 0.02;
                // n == 5 (index 4): Milestone I Blue Spark Resonance
                if (n >= 6) atkDmg += 0.015;
                if (n >= 7) kbResist += 0.05;
                if (n >= 8) atkSpd += 0.02;
                if (n >= 9) crit += 0.02;
                // n == 10 (index 9): Milestone II Divergent Echo
                if (n >= 11) atkDmg += 0.02;
                if (n >= 12) maxHp += 1.0;
                if (n >= 13) kbResist += 0.05;
                if (n >= 14) crit += 0.025;
                // n == 15 (index 14): Milestone III Mini-Zone Spark
                if (n >= 16) atkDmg += 0.02;
                if (n >= 17) atkSpd += 0.025;
                if (n >= 18) maxHp += 1.5;
                if (n >= 19) crit += 0.025;
            }
            case HEAVENLY_FLASH -> {
                if (n >= 1) moveSpd += 0.015;
                if (n >= 4) atkSpd += 0.015;
                if (n >= 6) armorPierce += 0.02;
                if (n >= 7) moveSpd += 0.015;
                if (n >= 11) atkDmg += 0.015;
                if (n >= 12) armorPierce += 0.025;
                if (n >= 13) moveSpd += 0.02;
                if (n >= 14) atkSpd += 0.02;
                if (n >= 18) armorPierce += 0.025;
                if (n >= 19) atkDmg += 0.02;
            }
            case HOLLOW_COLLAPSE -> {
                if (n >= 1) maxMana += 5.0;
                if (n >= 2) manaRegenAdd += 0.03;
                if (n >= 3) spellPower += 0.02;
                if (n >= 4) cdr += 0.02;
                if (n >= 6) maxMana += 6.0;
                if (n >= 7) manaRegenAdd += 0.035;
                if (n >= 8) spellPower += 0.025;
                if (n >= 9) cdr += 0.02;
                if (n >= 11) maxMana += 7.0;
                if (n >= 12) manaRegenAdd += 0.04;
                if (n >= 13) spellPower += 0.025;
                if (n >= 14) cdr += 0.025;
                if (n >= 16) maxMana += 8.0;
                if (n >= 17) manaRegenAdd += 0.045;
                if (n >= 18) spellPower += 0.03;
                if (n >= 19) cdr += 0.025;
            }
            case GETSUGA_ECLIPSE -> {
                if (n >= 1) atkDmg += 0.015;
                if (n >= 2) atkSpd += 0.02;
                if (n >= 3) armorPierce += 0.02;
                if (n >= 4) moveSpd += 0.015;
                if (n >= 6) atkDmg += 0.015;
                if (n >= 7) atkSpd += 0.02;
                if (n >= 8) armorPierce += 0.025;
                if (n >= 9) crit += 0.02;
                if (n >= 11) atkDmg += 0.02;
                if (n >= 12) atkSpd += 0.025;
                if (n >= 13) armorPierce += 0.025;
                if (n >= 14) moveSpd += 0.02;
                if (n >= 16) atkDmg += 0.02;
                if (n >= 17) crit += 0.025;
                if (n >= 18) armorPierce += 0.03;
                if (n >= 19) moveSpd += 0.02;
            }
            case SENBONZAKURA_BLOOM -> {
                if (n >= 1) atkSpd += 0.02;
                if (n >= 2) moveSpd += 0.015;
                if (n >= 3) maxMana += 5.0;
                if (n >= 4) spellPower += 0.02;
                if (n >= 6) atkSpd += 0.02;
                if (n >= 7) cdr += 0.025;
                if (n >= 8) maxMana += 6.0;
                if (n >= 9) spellPower += 0.02;
                if (n >= 11) atkSpd += 0.025;
                if (n >= 12) moveSpd += 0.02;
                if (n >= 13) cdr += 0.025;
                if (n >= 14) crit += 0.025;
                if (n >= 16) spellPower += 0.025;
                if (n >= 17) maxMana += 6.0;
                if (n >= 18) cdr += 0.025;
                if (n >= 19) atkSpd += 0.025;
            }
            case RASENSHURIKEN_SPIRAL -> {
                if (n >= 1) maxMana += 6.0;
                if (n >= 2) reactionDmg += 0.025;
                if (n >= 3) moveSpd += 0.015;
                if (n >= 4) spellPower += 0.02;
                if (n >= 6) maxMana += 6.0;
                if (n >= 7) reactionDmg += 0.03;
                if (n >= 8) manaRegenAdd += 0.03;
                if (n >= 9) armorPierce += 0.02;
                if (n >= 11) maxMana += 7.0;
                if (n >= 12) reactionDmg += 0.03;
                if (n >= 13) moveSpd += 0.02;
                if (n >= 14) spellPower += 0.025;
                if (n >= 16) reactionDmg += 0.035;
                if (n >= 17) manaRegenAdd += 0.035;
                if (n >= 18) armorPierce += 0.025;
                if (n >= 19) maxMana += 8.0;
            }
            case CHIDORI_RAIKIRI -> {
                if (n >= 1) moveSpd += 0.015;
                if (n >= 2) armorPierce += 0.025;
                if (n >= 3) crit += 0.02;
                if (n >= 4) atkSpd += 0.02;
                if (n >= 6) moveSpd += 0.015;
                if (n >= 7) armorPierce += 0.025;
                if (n >= 8) crit += 0.02;
                if (n >= 9) cdr += 0.02;
                if (n >= 11) moveSpd += 0.02;
                if (n >= 12) armorPierce += 0.03;
                if (n >= 13) crit += 0.025;
                if (n >= 14) atkSpd += 0.025;
                if (n >= 16) armorPierce += 0.03;
                if (n >= 17) crit += 0.025;
                if (n >= 18) atkSpd += 0.025;
                if (n >= 19) cdr += 0.025;
            }
            case SOLAR_JUDGMENT -> {
                if (n >= 1) atkDmg += 0.015;
                if (n >= 2) atkSpd += 0.02;
                if (n >= 3) crit += 0.02;
                if (n >= 4) reactionDmg += 0.025;
                if (n >= 6) atkDmg += 0.015;
                if (n >= 7) crit += 0.02;
                if (n >= 8) moveSpd += 0.015;
                if (n >= 9) armorPierce += 0.025;
                if (n >= 11) atkDmg += 0.02;
                if (n >= 12) atkSpd += 0.02;
                if (n >= 13) reactionDmg += 0.03;
                if (n >= 14) crit += 0.025;
                if (n >= 16) armorPierce += 0.025;
                if (n >= 17) moveSpd += 0.02;
                if (n >= 18) crit += 0.025;
                if (n >= 19) atkDmg += 0.02;
            }
            case CONQUEROR_WRATH -> {
                if (n >= 1) maxHp += 1.0;
                if (n >= 2) atkDmg += 0.015;
                if (n >= 3) kbResist += 0.05;
                if (n >= 4) armorPierce += 0.02;
                if (n >= 6) maxHp += 1.5;
                if (n >= 7) atkDmg += 0.02;
                if (n >= 8) kbResist += 0.05;
                if (n >= 9) crit += 0.02;
                if (n >= 11) maxHp += 1.5;
                if (n >= 12) atkDmg += 0.02;
                if (n >= 13) armorPierce += 0.025;
                if (n >= 14) kbResist += 0.05;
                if (n >= 16) maxHp += 2.0;
                if (n >= 17) atkDmg += 0.02;
                if (n >= 18) armorPierce += 0.025;
                if (n >= 19) crit += 0.02;
            }
            case AZURE_LOTUS_DOMAIN -> {
                if (n >= 1) maxMana += 6.0;
                if (n >= 2) manaRegenAdd += 0.035;
                if (n >= 3) maxHp += 1.0;
                if (n >= 4) cdr += 0.02;
                if (n >= 6) maxMana += 6.0;
                if (n >= 7) manaRegenAdd += 0.04;
                if (n >= 8) spellPower += 0.02;
                if (n >= 9) cdr += 0.02;
                if (n >= 11) maxMana += 7.0;
                if (n >= 12) manaRegenAdd += 0.04;
                if (n >= 13) maxHp += 1.5;
                if (n >= 14) spellPower += 0.025;
                if (n >= 16) maxMana += 8.0;
                if (n >= 17) manaRegenAdd += 0.045;
                if (n >= 18) spellPower += 0.025;
                if (n >= 19) cdr += 0.025;
            }
            case EQUINOX_FURY_LOTUS -> {
                if (n >= 1) reactionDmg += 0.025;
                if (n >= 2) maxMana += 5.0;
                if (n >= 3) spellPower += 0.02;
                if (n >= 4) manaRegenAdd += 0.025;
                if (n >= 6) reactionDmg += 0.03;
                if (n >= 7) maxMana += 6.0;
                if (n >= 8) spellPower += 0.025;
                if (n >= 9) cdr += 0.02;
                if (n >= 11) reactionDmg += 0.03;
                if (n >= 12) manaRegenAdd += 0.03;
                if (n >= 13) spellPower += 0.025;
                if (n >= 14) maxMana += 7.0;
                if (n >= 16) reactionDmg += 0.035;
                if (n >= 17) manaRegenAdd += 0.03;
                if (n >= 18) spellPower += 0.03;
                if (n >= 19) cdr += 0.025;
            }
            case SOVEREIGN_ASTRAL_AVATAR -> {
                if (n >= 1) maxHp += 1.5;
                if (n >= 2) kbResist += 0.05;
                if (n >= 3) maxMana += 5.0;
                if (n >= 4) atkDmg += 0.015;
                if (n >= 6) maxHp += 1.5;
                if (n >= 7) kbResist += 0.05;
                if (n >= 8) spellPower += 0.02;
                if (n >= 9) maxMana += 6.0;
                if (n >= 11) maxHp += 2.0;
                if (n >= 12) kbResist += 0.05;
                if (n >= 13) atkDmg += 0.02;
                if (n >= 14) maxMana += 6.0;
                if (n >= 16) maxHp += 2.0;
                if (n >= 17) kbResist += 0.05;
                if (n >= 18) spellPower += 0.02;
                if (n >= 19) atkDmg += 0.02;
            }
        }

        double safeCdMult = Math.max(0.50, 1.0 - cdr);
        return new BranchStatProfile(
                atkDmg,
                atkSpd,
                moveSpd,
                maxHp,
                kbResist,
                1.0 + manaRegenAdd,
                maxMana,
                safeCdMult,
                spellPower,
                reactionDmg,
                crit,
                armorPierce
        );
    }

    // ===== PURE HEAVENLY FLASH DASH PROGRESSION CURVE (20 NODES) =====

    public static int heavenlyMaxCharges(int unlockedNodes) {
        return unlockedNodes >= 10 ? 2 : PhantomDashMechanics.DEFAULT_MAX_CHARGES;
    }

    public static int heavenlyMaxAirSteps(int unlockedNodes) {
        return unlockedNodes >= 10 ? 2 : PhantomDashMechanics.DEFAULT_MAX_AIR_STEPS;
    }

    public static double heavenlyRangeMultiplier(int unlockedNodes) {
        if (unlockedNodes >= 20) return 6.5 / PhantomDashMechanics.BASE_RANGE;
        double bonus = 0.0;
        if (unlockedNodes >= 2) bonus += 0.05;
        if (unlockedNodes >= 8) bonus += 0.06;
        if (unlockedNodes >= 16) bonus += 0.07;
        return 1.0 + bonus;
    }

    public static double heavenlyCooldownMultiplier(int unlockedNodes) {
        if (unlockedNodes >= 20) return 0.75;
        double reduction = 0.0;
        if (unlockedNodes >= 3) reduction += 0.03;
        if (unlockedNodes >= 9) reduction += 0.04;
        if (unlockedNodes >= 10) reduction += 0.11;
        if (unlockedNodes >= 17) reduction += 0.05;
        return Math.max(0.75, 1.0 - reduction);
    }

    private static int heavenlyUnlockedNodes(@Nullable Player player) {
        if (player == null) {
            return 0;
        }
        PlayerSkillTreeData data = SkillTreeManager.get(player);
        return data.getChosenBranch() == AnimeBranchId.HEAVENLY_FLASH ? data.getUnlockedNodeCount() : 0;
    }

    // ===== PUBLIC PASSIVE QUERY HOOKS =====

    @Nonnull
    public static BranchStatProfile profileFor(@Nullable Player player) {
        if (player == null) {
            return BranchStatProfile.NONE;
        }
        PlayerSkillTreeData data = SkillTreeManager.get(player);
        return computeProfile(data.getChosenBranch(), data.getUnlockedNodeCount());
    }

    public static double getManaRegenMultiplier(@Nullable Player player) {
        double mult = profileFor(player).manaRegenMultiplier();
        if (player instanceof ServerPlayer sp) {
            mult *= SkillTreeMilestoneProcs.getPassiveManaRegenMult(sp);
        }
        return mult;
    }

    public static double getMaxManaBonus(@Nullable Player player) {
        return profileFor(player).maxManaBonus();
    }

    public static double getSkillCooldownMultiplier(@Nullable Player player) {
        double mult = profileFor(player).skillCooldownMultiplier();
        if (player instanceof ServerPlayer sp && SkillTreeMilestoneProcs.isAzureHarmonyActive(sp)) {
            mult = Math.max(0.45, mult * 0.92);
        }
        return mult;
    }

    public static double getSpellPowerBonus(@Nullable Player player) {
        double bonus = profileFor(player).spellPowerBonus();
        if (player instanceof ServerPlayer sp && SkillTreeMilestoneProcs.isAzureHarmonyActive(sp)) {
            bonus += 0.10;
        }
        return bonus;
    }

    public static double getReactionDamageBonus(@Nullable Player player) {
        return profileFor(player).reactionDamageBonus();
    }

    public static double getCritBonus(@Nullable Player player) {
        double bonus = profileFor(player).critBonus();
        if (player instanceof ServerPlayer sp) {
            bonus += SkillTreeMilestoneProcs.getSolarCadenceCritBonus(sp);
        }
        return bonus;
    }

    public static double getArmorPierceBonus(@Nullable Player player) {
        return profileFor(player).armorPierceBonus();
    }

    public static boolean hasBranchNode(@Nullable Player player, @Nullable AnimeBranchId branch, int nodeIndex) {
        if (player == null || branch == null) {
            return false;
        }
        return SkillTreeManager.get(player).isNodeUnlocked(branch, nodeIndex);
    }

    // ===== TRANSIENT ATTRIBUTE APPLICATION =====

    /** Synchronizes all 5 transient skill-tree attribute modifiers idempotently for {@code player}. */
    public static void syncAttributes(@Nullable ServerPlayer player) {
        if (player == null) {
            return;
        }
        BranchStatProfile profile = profileFor(player);
        applyModifier(player, Attributes.ATTACK_DAMAGE, UUID_ATTACK_DAMAGE,
                "Duality skill tree attack damage", profile.attackDamageBonus(), AttributeModifier.Operation.MULTIPLY_BASE);
        applyModifier(player, Attributes.ATTACK_SPEED, UUID_ATTACK_SPEED,
                "Duality skill tree attack speed", profile.attackSpeedBonus(), AttributeModifier.Operation.MULTIPLY_BASE);
        applyModifier(player, Attributes.MOVEMENT_SPEED, UUID_MOVE_SPEED,
                "Duality skill tree move speed", profile.moveSpeedBonus(), AttributeModifier.Operation.MULTIPLY_BASE);
        applyModifier(player, Attributes.MAX_HEALTH, UUID_MAX_HEALTH,
                "Duality skill tree max health", profile.maxHealthBonus(), AttributeModifier.Operation.ADDITION);
        applyModifier(player, Attributes.KNOCKBACK_RESISTANCE, UUID_KNOCKBACK_RESIST,
                "Duality skill tree knockback resistance", profile.knockbackResistBonus(), AttributeModifier.Operation.ADDITION);

        float maxHp = player.getMaxHealth();
        if (player.getHealth() > maxHp) {
            player.setHealth(maxHp);
        }
    }

    /** Strips all transient skill-tree attribute modifiers cleanly (called on Reincarnation Seal reset). */
    public static void stripAllModifiers(@Nullable ServerPlayer player) {
        if (player == null) {
            return;
        }
        removeModifier(player, Attributes.ATTACK_DAMAGE, UUID_ATTACK_DAMAGE);
        removeModifier(player, Attributes.ATTACK_SPEED, UUID_ATTACK_SPEED);
        removeModifier(player, Attributes.MOVEMENT_SPEED, UUID_MOVE_SPEED);
        removeModifier(player, Attributes.MAX_HEALTH, UUID_MAX_HEALTH);
        removeModifier(player, Attributes.KNOCKBACK_RESISTANCE, UUID_KNOCKBACK_RESIST);

        float maxHp = player.getMaxHealth();
        if (player.getHealth() > maxHp) {
            player.setHealth(maxHp);
        }
    }

    private static void applyModifier(ServerPlayer player,
                                      Attribute attribute,
                                      UUID uuid,
                                      String name,
                                      double amount,
                                      AttributeModifier.Operation op) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier existing = instance.getModifier(uuid);
        if (Math.abs(amount) < 1.0e-9) {
            if (existing != null) {
                instance.removeModifier(uuid);
            }
            return;
        }
        if (existing != null && Math.abs(existing.getAmount() - amount) < 1.0e-9 && existing.getOperation() == op) {
            return;
        }
        if (existing != null) {
            instance.removeModifier(uuid);
        }
        instance.addTransientModifier(new AttributeModifier(uuid, name, amount, op));
    }

    private static void removeModifier(ServerPlayer player, Attribute attribute, UUID uuid) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null && instance.getModifier(uuid) != null) {
            instance.removeModifier(uuid);
        }
    }

    // ===== FORGE EVENT HOOKS =====

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        registerDashModifiers();
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!(event.player instanceof ServerPlayer player)) {
            return;
        }
        if (player.tickCount % 40 == 0) {
            syncAttributes(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim == null || victim.level().isClientSide() || event.getAmount() <= 0.0f) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker) || attacker == victim) {
            return;
        }

        BranchStatProfile profile = profileFor(attacker);
        float amount = event.getAmount();

        // Armor Pierce passive: recover a fraction of armor mitigation against armored enemies
        if (profile.armorPierceBonus() > 0.0) {
            int armor = victim.getArmorValue();
            if (armor > 0) {
                double armorScale = Math.min(0.65, armor / 30.0);
                amount *= (float) (1.0 + profile.armorPierceBonus() * armorScale);
            }
        }

        // Crit Chance passive: roll bonus spatial crit (+30% damage)
        if (profile.critBonus() > 0.0 && attacker.getRandom().nextDouble() < profile.critBonus()) {
            amount *= 1.30f;
            attacker.serverLevel().sendParticles(ParticleTypes.CRIT,
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.65, victim.getZ(),
                    7, 0.25, 0.25, 0.25, 0.12);
            attacker.level().playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                    SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.6f, 1.3f);
        }

        if (amount != event.getAmount()) {
            event.setAmount(amount);
        }
    }
}
