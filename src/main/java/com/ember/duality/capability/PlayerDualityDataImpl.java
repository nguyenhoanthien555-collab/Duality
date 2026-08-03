package com.ember.duality.capability;

import com.ember.duality.state.DualityState;

public class PlayerDualityDataImpl implements PlayerDualityData {

    private boolean relicEquipped;
    private DualityState activeState;
    private int soulCorruption;
    private int holyHitCount;
    private int standStillTicks;
    private long lastCombatTime;
    private long lastDamageTime;
    private boolean receivedEquipMessage;
    private boolean receivedGuideBook;
    private int balance;
    private int balanceBreakTimer;
    private boolean balanceBreakActive;
    private long equinoxCooldownEnd;
    private int relicDeathCount;
    private int relicBossKills;
    private int relicTotalKills;
    private int relicPerfectCount;
    private int relicBreakCount;
    private boolean lifeStealEnabled;
    private boolean burstReady;

    @Override
    public boolean hasRelicEquipped() { return relicEquipped; }

    @Override
    public void setRelicEquipped(boolean equipped) {
        this.relicEquipped = equipped;
        if (!equipped) {
            this.activeState = null;
            this.soulCorruption = 0;
            this.holyHitCount = 0;
            this.balance = 0;
            this.balanceBreakTimer = 0;
            this.balanceBreakActive = false;
            this.equinoxCooldownEnd = 0;
            this.lifeStealEnabled = false;
            this.burstReady = false;
        }
    }

    @Override
    public DualityState getActiveState() { return activeState; }

    @Override
    public void setActiveState(DualityState state) { this.activeState = state; }

    @Override
    public void cycleState() {
        if (activeState == null) activeState = DualityState.HOLY;
        else if (activeState == DualityState.HOLY) activeState = DualityState.UNHOLY;
        else activeState = DualityState.HOLY;
    }

    @Override
    public int getSoulCorruption() { return soulCorruption; }

    @Override
    public void setSoulCorruption(int corruption) {
        this.soulCorruption = Math.max(0, Math.min(corruption, 100));
    }

    @Override
    public void addSoulCorruption(int amount) { setSoulCorruption(soulCorruption + amount); }

    @Override
    public int getHolyHitCount() { return holyHitCount; }

    @Override
    public void setHolyHitCount(int count) { this.holyHitCount = count; }

    @Override
    public void incrementHolyHit() {
        holyHitCount++;
        if (holyHitCount >= 3) holyHitCount = 0;
    }

    @Override
    public int getStandStillTicks() { return standStillTicks; }

    @Override
    public void setStandStillTicks(int ticks) { this.standStillTicks = ticks; }

    @Override
    public long getLastCombatTime() { return lastCombatTime; }

    @Override
    public void setLastCombatTime(long time) { this.lastCombatTime = time; }

    @Override
    public long getLastDamageTime() { return lastDamageTime; }

    @Override
    public void setLastDamageTime(long time) { this.lastDamageTime = time; }

    @Override
    public boolean hasReceivedEquipMessage() { return receivedEquipMessage; }

    @Override
    public void markEquipMessageReceived() { this.receivedEquipMessage = true; }

    @Override
    public boolean hasReceivedGuideBook() { return receivedGuideBook; }

    @Override
    public void markGuideBookReceived() { this.receivedGuideBook = true; }

    @Override
    public int getBalance() { return balance; }

    @Override
    public void setBalance(int balance) {
        this.balance = Math.max(-100, Math.min(100, balance));
    }

    @Override
    public void addBalance(int delta) { setBalance(balance + delta); }

    @Override
    public int getBalanceBreakTimer() { return balanceBreakTimer; }

    @Override
    public void setBalanceBreakTimer(int ticks) { this.balanceBreakTimer = ticks; }

    @Override
    public boolean isBalanceBreakActive() { return balanceBreakActive; }

    @Override
    public void setBalanceBreakActive(boolean active) { this.balanceBreakActive = active; }

    @Override
    public long getEquinoxCooldownEnd() { return equinoxCooldownEnd; }

    @Override
    public void setEquinoxCooldownEnd(long time) { this.equinoxCooldownEnd = time; }

    @Override
    public int getRelicDeathCount() { return relicDeathCount; }
    @Override
    public void setRelicDeathCount(int count) { this.relicDeathCount = count; }
    @Override
    public int getRelicBossKills() { return relicBossKills; }
    @Override
    public void setRelicBossKills(int count) { this.relicBossKills = count; }
    @Override
    public int getRelicTotalKills() { return relicTotalKills; }
    @Override
    public void setRelicTotalKills(int count) { this.relicTotalKills = count; }
    @Override
    public int getRelicPerfectCount() { return relicPerfectCount; }
    @Override
    public void setRelicPerfectCount(int count) { this.relicPerfectCount = count; }
    @Override
    public int getRelicBreakCount() { return relicBreakCount; }
    @Override
    public void setRelicBreakCount(int count) { this.relicBreakCount = count; }

    @Override public boolean isLifeStealEnabled() { return lifeStealEnabled; }
    @Override public void setLifeStealEnabled(boolean e) { this.lifeStealEnabled = e; }
    @Override public boolean isBurstReady() { return burstReady; }
    @Override public void setBurstReady(boolean r) { this.burstReady = r; }
}
