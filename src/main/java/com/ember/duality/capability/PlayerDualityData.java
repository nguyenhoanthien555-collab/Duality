package com.ember.duality.capability;

import com.ember.duality.balance.BalanceZone;
import com.ember.duality.state.DualityState;

public interface PlayerDualityData {

    boolean hasRelicEquipped();
    void setRelicEquipped(boolean equipped);

    DualityState getActiveState();
    void setActiveState(DualityState state);
    void cycleState();

    int getSoulCorruption();
    void setSoulCorruption(int corruption);
    void addSoulCorruption(int amount);

    int getHolyHitCount();
    void setHolyHitCount(int count);
    void incrementHolyHit();

    int getStandStillTicks();
    void setStandStillTicks(int ticks);

    long getLastCombatTime();
    void setLastCombatTime(long time);

    long getLastDamageTime();
    void setLastDamageTime(long time);

    boolean hasReceivedEquipMessage();
    void markEquipMessageReceived();

    boolean hasReceivedGuideBook();
    void markGuideBookReceived();

    // Balance Gauge (-100 = Full Dark, 0 = Neutral, +100 = Full Light)
    int getBalance();
    void setBalance(int balance);
    void addBalance(int delta);

    int getBalanceBreakTimer();
    void setBalanceBreakTimer(int ticks);
    boolean isBalanceBreakActive();
    void setBalanceBreakActive(boolean active);
    long getEquinoxCooldownEnd();
    void setEquinoxCooldownEnd(long time);

    /**
     * The zone this balance value falls in.
     *
     * <p>Delegates to {@link BalanceZone#fromValue}, which is the single definition of the zone
     * thresholds. This method used to carry its own copy of them, so the server (which reads here)
     * and the HUD (which reads {@code fromValue}) could disagree after any threshold change.
     */
    default BalanceZone getBalanceZone() {
        return BalanceZone.fromValue(getBalance());
    }

    // Relic Memory (personality system)
    int getRelicDeathCount();
    void setRelicDeathCount(int count);
    int getRelicBossKills();
    void setRelicBossKills(int count);
    int getRelicTotalKills();
    void setRelicTotalKills(int count);
    int getRelicPerfectCount();
    void setRelicPerfectCount(int count);
    int getRelicBreakCount();
    void setRelicBreakCount(int count);

    // Dark path: life steal & corruption burst
    boolean isLifeStealEnabled();
    void setLifeStealEnabled(boolean enabled);
    boolean isBurstReady();
    void setBurstReady(boolean ready);
}
