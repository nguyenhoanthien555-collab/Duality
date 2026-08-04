package com.ember.duality.element.skill.controller;

import com.ember.duality.element.skill.cast.CastState;
import net.minecraft.resources.ResourceLocation;

/**
 * Mutable state container storing active vision, cast state, mana, energy, and combo history for a player.
 */
public final class PlayerSkillState {

    private ResourceLocation activeVisionId = new ResourceLocation("duality", "fire_vision");
    private CastState castState = CastState.IDLE;
    private ResourceLocation activeSkillId = null;
    private int castTicks = 0;
    private int chargeTicks = 0;
    private double currentMana = 100.0;
    private double maxMana = 100.0;
    private double manaRegenPerTick = 0.1; // 2.0 mana per sec
    private double ultimateEnergy = 0.0;
    private ResourceLocation lastCastSkillId = null;
    private long lastCastTick = 0L;

    public ResourceLocation getActiveVisionId() { return activeVisionId; }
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
    public void setCurrentMana(double mana) { this.currentMana = Math.max(0.0, Math.min(maxMana, mana)); }

    public double getMaxMana() { return maxMana; }
    public void setMaxMana(double max) { this.maxMana = Math.max(1.0, max); }

    public double getUltimateEnergy() { return ultimateEnergy; }
    public void setUltimateEnergy(double energy) { this.ultimateEnergy = Math.max(0.0, Math.min(100.0, energy)); }
    public void addUltimateEnergy(double amount) { setUltimateEnergy(this.ultimateEnergy + amount); }

    public ResourceLocation getLastCastSkillId() { return lastCastSkillId; }
    public long getLastCastTick() { return lastCastTick; }
    public void recordCast(ResourceLocation skillId, long tick) {
        this.lastCastSkillId = skillId;
        this.lastCastTick = tick;
    }

    public void tickManaRegen() {
        if (currentMana < maxMana) {
            setCurrentMana(currentMana + manaRegenPerTick);
        }
    }
}
