package com.ember.duality.element.skill.controller;

import com.ember.duality.element.skill.cast.CastState;
import net.minecraft.resources.ResourceLocation;

/**
 * Mutable state container storing active vision, cast state, mana, and energy for a player.
 *
 * <p>The mana pool is the one resource the whole Charm ladder is priced against, so the two figures below
 * are balance and not defaults. The pool was 100 with a 2.0/s trickle, which was sized for a ladder whose
 * upper rungs <em>discounted</em> mana; once those rungs became a surcharge that pool stopped being able
 * to hold the spells it was meant to pay for. A Masterwork Ritual costs 118.9 of the old 100.
 *
 * <p>160 and 5.5/s are chosen against the actual authored costs rather than rounded up for comfort. The
 * heaviest authored skill is the 82-mana Ritual on a 380-tick cooldown: at Masterwork it costs 118.9 and
 * comes back in 285 ticks, over which the pool regenerates 78.4 — sustainable, but only just, and never
 * twice in a row, because two Masterwork Rituals want 237.8 and the pool holds 160. A Masterwork
 * lightning_strike at 58 mana leaves room for two casts from full and a third after four seconds. The
 * ladder therefore stays castable at every rung without any rung becoming free.
 */
public final class PlayerSkillState {

    @Deprecated
    private ResourceLocation activeVisionId = new ResourceLocation("duality", "fire_vision");
    private CastState castState = CastState.IDLE;
    private ResourceLocation activeSkillId = null;
    private int castTicks = 0;
    private int chargeTicks = 0;
    public static final double BASE_MAX_MANA = 160.0;
    public static final double BASE_MANA_REGEN_PER_TICK = 0.275; // 5.5 mana/sec base regen

    private double currentMana = BASE_MAX_MANA;
    private double maxMana = BASE_MAX_MANA;
    private double manaRegenPerTick = BASE_MANA_REGEN_PER_TICK;
    private double manaRegenBonusPerTick = 0.0;
    private double flatMaxManaBonus = 0.0;
    private double milestoneMaxManaBonus = 0.0;
    private double skillTreeMaxManaBonus = 0.0;
    private double temperingMaxManaBonus = 0.0;
    private double maxManaMultiplierBonus = 0.0;
    private int manaRegenBoostTicks = 0;
    private int manaRegenBoostCooldownTicks = 0;
    @Deprecated
    private double ultimateEnergy = 0.0;
    private ResourceLocation chargedSkillId = null;
    private double chargedManaCost = 0.0;

    @Deprecated
    public ResourceLocation getActiveVisionId() { return activeVisionId; }
    @Deprecated
    public void setActiveVisionId(ResourceLocation visionId) { this.activeVisionId = visionId; }

    public CastState getCastState() { return castState; }
    public void setCastState(CastState state) { this.castState = state; }

    public ResourceLocation getActiveSkillId() { return activeSkillId; }
    public void setActiveSkillId(ResourceLocation skillId) { this.activeSkillId = skillId; }

    public int getCastTicks() { return castTicks; }
    public void setCastTicks(int ticks) { this.castTicks = ticks; }

    public int getChargeTicks() { return chargeTicks; }
    public void setChargeTicks(int ticks) { this.chargeTicks = ticks; }

    public double getCurrentMana() { return currentMana; }
    public void setCurrentMana(double mana) {
        double safe = Double.isFinite(mana) ? mana : 0.0;
        this.currentMana = Math.max(0.0, Math.min(maxMana, safe));
    }

    public double getMaxMana() { return maxMana; }
    public void setMaxMana(double max) {
        double safe = Double.isFinite(max) ? max : BASE_MAX_MANA;
        this.maxMana = Math.max(1.0, safe);
        if (this.currentMana > this.maxMana) {
            this.currentMana = this.maxMana;
        }
    }

    public double getManaRegenPerTick() { return manaRegenPerTick; }
    public double getManaRegenBonusPerTick() { return manaRegenBonusPerTick; }
    public void setManaRegenBonusPerTick(double bonus) {
        this.manaRegenBonusPerTick = Double.isFinite(bonus) ? Math.max(0.0, bonus) : 0.0;
    }
    public double getFlatMaxManaBonus() { return flatMaxManaBonus; }
    public void setFlatMaxManaBonus(double bonus) {
        this.flatMaxManaBonus = Double.isFinite(bonus) ? Math.max(0.0, bonus) : 0.0;
    }

    public double getMilestoneMaxManaBonus() { return milestoneMaxManaBonus; }
    public void setMilestoneMaxManaBonus(double bonus) {
        this.milestoneMaxManaBonus = Double.isFinite(bonus) ? Math.max(0.0, bonus) : 0.0;
        recomputeMaxMana();
    }

    public double getSkillTreeMaxManaBonus() { return skillTreeMaxManaBonus; }
    public void setSkillTreeMaxManaBonus(double bonus) {
        this.skillTreeMaxManaBonus = Double.isFinite(bonus) ? Math.max(0.0, bonus) : 0.0;
        recomputeMaxMana();
    }

    public double getTemperingMaxManaBonus() { return temperingMaxManaBonus; }
    public void setTemperingMaxManaBonus(double bonus) {
        this.temperingMaxManaBonus = Double.isFinite(bonus) ? Math.max(0.0, bonus) : 0.0;
        recomputeMaxMana();
    }

    public double getMaxManaMultiplierBonus() { return maxManaMultiplierBonus; }
    public void setMaxManaMultiplierBonus(double bonus) {
        this.maxManaMultiplierBonus = Double.isFinite(bonus) ? bonus : 0.0;
    }

    /**
     * Single authority for computing {@code maxMana} from base, curio flat bonus, permanent Soul
     * Resonance milestone bonus, Skill Tree passive bonus, Tempering bonus, and curio percentage
     * bonus so no system overwrites another.
     */
    public void recomputeMaxMana() {
        double nextMax = Math.max(1.0,
                (BASE_MAX_MANA + flatMaxManaBonus + milestoneMaxManaBonus
                        + skillTreeMaxManaBonus + temperingMaxManaBonus)
                        * (1.0 + maxManaMultiplierBonus));
        setMaxMana(nextMax);
    }

    @Deprecated
    public double getUltimateEnergy() { return ultimateEnergy; }
    @Deprecated
    public void setUltimateEnergy(double energy) { this.ultimateEnergy = Math.max(0.0, Math.min(100.0, energy)); }
    @Deprecated
    public void addUltimateEnergy(double amount) { setUltimateEnergy(this.ultimateEnergy + amount); }

    /**
     * Grants a temporary doubled mana-regen boost (used by the Catalyst Flow Elemental Pair Resonance).
     * Respects an internal cooldown so reaction chains cannot keep the boost permanently locked on.
     */
    public boolean grantManaRegenBoost(int durationTicks, int cooldownTicks) {
        if (manaRegenBoostCooldownTicks > 0 || durationTicks <= 0) {
            return false;
        }
        this.manaRegenBoostTicks = Math.max(this.manaRegenBoostTicks, durationTicks);
        this.manaRegenBoostCooldownTicks = Math.max(0, cooldownTicks);
        return true;
    }

    /**
     * Remembers what a cast was actually charged, so a refund can return that rather than the list price.
     *
     * <p>A Charm above Basic surcharges its skill's mana cost, and the refund paths only ever see the
     * skill. Refunding {@code skill.getManaCost()} against a surcharged charge would hand back less than
     * was taken, so every interrupted Ritual would quietly tax the player for holding a better Charm —
     * and while the tier was a discount instead, the same mismatch ran the other way and made every
     * interruptible channel a mana pump. Recording the charged figure is what makes the transaction
     * symmetric in either direction. One slot is enough: mana is charged once per cast and a player can
     * only be mid-channel on one skill at a time.
     */
    public void recordManaCharge(ResourceLocation skillId, double cost) {
        this.chargedSkillId = skillId;
        this.chargedManaCost = cost;
    }

    /**
     * Takes back the recorded charge for a skill, or -1 when nothing matching is recorded.
     *
     * <p>Clearing on read is what keeps a refund single-shot: two paths racing to end the same channel
     * produce one recorded charge between them, so the second sees -1 and — per
     * {@code PlayerSkillController.refundChannelCost} — pays out nothing at all rather than guessing at a
     * figure it has no record of.
     */
    public double consumeManaCharge(ResourceLocation skillId) {
        if (chargedSkillId == null || !chargedSkillId.equals(skillId)) {
            return -1.0;
        }
        double cost = chargedManaCost;
        clearManaCharge();
        return cost;
    }

    public void clearManaCharge() {
        this.chargedSkillId = null;
        this.chargedManaCost = 0.0;
    }

    public void tickManaRegen() {
        tickManaRegen(1.0);
    }

    public void tickManaRegen(double regenMultiplier) {
        if (manaRegenBoostCooldownTicks > 0) {
            manaRegenBoostCooldownTicks--;
        }
        double safeMult = (Double.isFinite(regenMultiplier) && regenMultiplier > 0.0) ? regenMultiplier : 1.0;
        double regen = (manaRegenPerTick + manaRegenBonusPerTick) * safeMult;
        if (manaRegenBoostTicks > 0) {
            manaRegenBoostTicks--;
            regen += manaRegenPerTick * safeMult;
        }
        if (currentMana < maxMana) {
            setCurrentMana(currentMana + regen);
        }
    }
}
