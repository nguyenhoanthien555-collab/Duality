package com.ember.duality.equipment;

import com.ember.duality.Duality;
import com.ember.duality.boss.WardenDragonBossHandler;
import com.ember.duality.element.skill.ElementSkillEvents;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentTrigger;
import com.ember.duality.item.MemoryOfTheFirstItem;
import com.ember.duality.registry.ModItems;
import com.ember.duality.wardendragon.WardenDragonEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Translates Forge events into engine calls.
 *
 * <p>Kept separate from {@link EquipmentEffectEngine} so the engine stays free of event-bus
 * coupling: the engine takes players, triggers and numbers, and knows nothing about Forge's event
 * classes. Adding a new trigger means adding one handler here plus one enum constant.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class EquipmentEventBridge {

    private EquipmentEventBridge() {
    }

    /**
     * Handles both directions of a damage exchange. A single hit can fire {@code ATTACK} for the
     * attacker and {@code DAMAGE_TAKEN} for the victim, which is what allows a relic to declare a
     * real drawback alongside its upside.
     */
    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        float amount = event.getAmount();

        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            LivingEntity victim = event.getEntity();
            if (victim != null && victim != attacker && victim.isAlive()) {
                boolean isMagic = event.getSource().is(DamageTypes.INDIRECT_MAGIC)
                        || event.getSource().is(DamageTypes.MAGIC);
                if (!isMagic) {
                    double conditionalUniversal = EquipmentEffectEngine.conditionalUniversalMeleeBonus(attacker, victim);
                    if (conditionalUniversal > 0.0) {
                        amount *= (float) (1.0 + conditionalUniversal);
                    }
                    if (MemoryOfTheFirstItem.hasMemoryMastery(attacker)) {
                        amount *= (1.0f + MemoryOfTheFirstItem.MASTERY_DAMAGE_BONUS);
                    }
                }
                amount = EquipmentEffectEngine.dispatchDamage(
                        attacker, victim, EquipmentTrigger.ATTACK, amount, event.getSource());
            }
        }

        if (event.getEntity() instanceof ServerPlayer victim) {
            LivingEntity attacker = event.getSource().getEntity() instanceof LivingEntity living ? living : null;
            amount = EquipmentEffectEngine.dispatchDamage(
                    victim, attacker, EquipmentTrigger.DAMAGE_TAKEN, amount, event.getSource());
        }

        if (Math.abs(amount - event.getAmount()) > 1.0e-5f) {
            event.setAmount(amount);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer)) {
            return;
        }
        EquipmentEffectEngine.dispatch(EquipmentEffectContext.simple(
                killer, event.getEntity(), EquipmentTrigger.KILL,
                EquipmentEffectEngine.PLACEHOLDER_SOURCE));
    }

    /**
     * Runs {@code SKILL_CAST} effects when the wearer resolves an Element Skill.
     *
     * <p>{@link EquipmentTrigger#SKILL_CAST} is documented as a dispatched trigger — "the wearer
     * finished casting an Element Skill" — but had no handler, so an artifact binding an effect to it
     * would have been silently inert. It is dispatched from {@code SkillCastEvent} rather than from
     * {@code SkillPreCastEvent} because pre-cast is cancelable and may not resolve, and rather than
     * from {@code SkillFinishedEvent} because that reports success or failure after the pipeline has
     * already run. {@code SkillCastEvent} is posted exactly once per resolved cast, for instant skills
     * and for a channel that completes alike, which is what the trigger's wording describes.
     *
     * <p>Skills are also cast by Elemental Monsters, which carry no equipment; only a player wearer
     * has anything to dispatch. The skill's element is carried on the context so an effect can scope
     * itself with {@code ElementScope}, exactly as the {@code SKILL_DAMAGE} query does.
     */
    @SubscribeEvent
    public static void onSkillCast(ElementSkillEvents.SkillCastEvent event) {
        if (!(event.getCaster() instanceof ServerPlayer caster)) {
            return;
        }
        EquipmentEffectEngine.dispatch(EquipmentEffectContext.skill(
                caster,
                event.getContext().target(),
                EquipmentTrigger.SKILL_CAST,
                EquipmentEffectEngine.PLACEHOLDER_SOURCE,
                event.getSkill().getElementId()));
    }

    /**
     * Applies the summed experience multiplier. The previous implementation cast the attacking
     * player to ServerPlayer unchecked, which would throw on a client-side or fake player.
     */
    @SubscribeEvent
    public static void onExperienceDrop(LivingExperienceDropEvent event) {
        if (!(event.getAttackingPlayer() instanceof ServerPlayer player)) {
            return;
        }
        double bonus = EquipmentEffectEngine.multiplierFor(player, EquipmentTrigger.XP_GAIN, null);
        if (bonus <= 0.0) {
            return;
        }
        event.setDroppedExperience((int) Math.round(event.getDroppedExperience() * (1.0 + bonus)));
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        EquipmentEffectEngine.clearPlayer(event.getEntity().getUUID());
    }

    /** Preserves {@link MemoryOfTheFirstItem#KEY_MEMORY_MASTERY} across respawn and portal travel. */
    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getOriginal().getPersistentData().getBoolean(MemoryOfTheFirstItem.KEY_MEMORY_MASTERY)) {
            event.getEntity().getPersistentData().putBoolean(MemoryOfTheFirstItem.KEY_MEMORY_MASTERY, true);
        }
    }

    /** Guarantees first-kill Sovereign Resonance Relic & Warden Dragon Trophy bonus drops. */
    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        if (!(event.getEntity() instanceof WardenDragonEntity dragon)) {
            return;
        }
        ServerPlayer killer = event.getSource().getEntity() instanceof ServerPlayer sp ? sp
                : (event.getSource().getDirectEntity() instanceof ServerPlayer direct ? direct : null);
        if (killer == null || !WardenDragonBossHandler.consumeFirstKillRewardEligibility(killer)) {
            return;
        }
        if (event.getDrops().stream().noneMatch(e -> e.getItem().is(ModItems.SOVEREIGN_RESONANCE_RELIC.get()))) {
            event.getDrops().add(new ItemEntity(dragon.level(), dragon.getX(), dragon.getY() + 0.5, dragon.getZ(),
                    new ItemStack(ModItems.SOVEREIGN_RESONANCE_RELIC.get())));
        }
        event.getDrops().add(new ItemEntity(dragon.level(), dragon.getX(), dragon.getY() + 0.5, dragon.getZ(),
                new ItemStack(ModItems.WARDEN_DRAGON_TROPHY.get())));
    }

    /**
     * Applies the summed healing modifier, giving "-10% Healing received" curses real weight.
     *
     * <p>Scales rather than replaces the amount so this composes multiplicatively with the soul
     * corruption reduction applied by its own subscriber, instead of the two fighting over the
     * value. Cancels the heal outright when the modifier would drive it to zero, so a fully
     * suppressed heal does not surface as a zero-heal particle burst.
     */
    @SubscribeEvent
    public static void onLivingHeal(LivingHealEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        double modifier = EquipmentEffectEngine.multiplierFor(
                player, EquipmentTrigger.HEALING_RECEIVED, null);
        if (Math.abs(modifier) < 1.0e-6) {
            return;
        }
        float scaled = (float) Math.max(0.0, event.getAmount() * (1.0 + modifier));
        if (scaled <= 0.0f) {
            event.setCanceled(true);
            return;
        }
        event.setAmount(scaled);
    }
}
