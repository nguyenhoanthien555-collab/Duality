package com.ember.duality.combatfeel;

import com.ember.duality.boss.BossContext;
import com.ember.duality.combat.CombatProfile;
import com.ember.duality.encounter.EncounterContext;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Immutable runtime context for a combat feel effect.
 *
 * Captures the full state of the moment that triggered the effect:
 * who attacked, who was hit, with what weapon, from what direction,
 * how much damage, whether it was critical/blocked/parried, and
 * where in the combo it occurred.
 *
 * This context enables client renderers to produce effects that
 * feel responsive to the actual combat situation rather than
 * being generic.
 */
public class CombatFeelContext {

    private final Player player;
    private final LivingEntity sourceEntity;
    private final LivingEntity targetEntity;
    private final ResourceLocation weapon;
    private final Vec3 attackDirection;
    private final BlockPos impactPosition;
    private final int comboIndex;
    private final int comboLength;
    private final float damage;
    private final boolean critical;
    private final boolean blocked;
    private final boolean parried;
    private final boolean perfectTiming;
    private final BossContext boss;
    private final EncounterContext encounter;
    private final CombatProfile combatProfile;
    private final BlockPos worldPosition;
    private final Map<String, Object> metadata;

    private CombatFeelContext(Builder builder) {
        this.player = builder.player;
        this.sourceEntity = builder.sourceEntity;
        this.targetEntity = builder.targetEntity;
        this.weapon = builder.weapon;
        this.attackDirection = builder.attackDirection;
        this.impactPosition = builder.impactPosition;
        this.comboIndex = builder.comboIndex;
        this.comboLength = builder.comboLength;
        this.damage = builder.damage;
        this.critical = builder.critical;
        this.blocked = builder.blocked;
        this.parried = builder.parried;
        this.perfectTiming = builder.perfectTiming;
        this.boss = builder.boss;
        this.encounter = builder.encounter;
        this.combatProfile = builder.combatProfile;
        this.worldPosition = builder.worldPosition;
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public Player getPlayer() { return player; }
    public LivingEntity getSourceEntity() { return sourceEntity; }
    public LivingEntity getTargetEntity() { return targetEntity; }
    public ResourceLocation getWeapon() { return weapon; }
    public Vec3 getAttackDirection() { return attackDirection; }
    public BlockPos getImpactPosition() { return impactPosition; }
    public int getComboIndex() { return comboIndex; }
    public int getComboLength() { return comboLength; }
    public float getDamage() { return damage; }
    public boolean isCritical() { return critical; }
    public boolean isBlocked() { return blocked; }
    public boolean isParried() { return parried; }
    public boolean isPerfectTiming() { return perfectTiming; }
    public BossContext getBoss() { return boss; }
    public EncounterContext getEncounter() { return encounter; }
    public CombatProfile getCombatProfile() { return combatProfile; }
    public BlockPos getWorldPosition() { return worldPosition; }

    public boolean isComboFinisher() { return comboIndex == comboLength - 1 && comboLength > 1; }
    public boolean isKillingBlow(float targetMaxHp) { return damage >= targetMaxHp * 0.8f; }

    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object v = metadata.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private Player player;
        private LivingEntity sourceEntity;
        private LivingEntity targetEntity;
        private ResourceLocation weapon;
        private Vec3 attackDirection;
        private BlockPos impactPosition;
        private int comboIndex;
        private int comboLength = 1;
        private float damage;
        private boolean critical;
        private boolean blocked;
        private boolean parried;
        private boolean perfectTiming;
        private BossContext boss;
        private EncounterContext encounter;
        private CombatProfile combatProfile;
        private BlockPos worldPosition;
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder player(Player p) { this.player = p; return this; }
        public Builder sourceEntity(LivingEntity e) { this.sourceEntity = e; return this; }
        public Builder targetEntity(LivingEntity e) { this.targetEntity = e; return this; }
        public Builder weapon(ResourceLocation w) { this.weapon = w; return this; }
        public Builder attackDirection(Vec3 d) { this.attackDirection = d; return this; }
        public Builder impactPosition(BlockPos p) { this.impactPosition = p; return this; }
        public Builder comboIndex(int i) { this.comboIndex = i; return this; }
        public Builder comboLength(int l) { this.comboLength = l; return this; }
        public Builder damage(float d) { this.damage = d; return this; }
        public Builder critical(boolean c) { this.critical = c; return this; }
        public Builder blocked(boolean b) { this.blocked = b; return this; }
        public Builder parried(boolean p) { this.parried = p; return this; }
        public Builder perfectTiming(boolean p) { this.perfectTiming = p; return this; }
        public Builder boss(BossContext b) { this.boss = b; return this; }
        public Builder encounter(EncounterContext e) { this.encounter = e; return this; }
        public Builder combatProfile(CombatProfile p) { this.combatProfile = p; return this; }
        public Builder worldPosition(BlockPos p) { this.worldPosition = p; return this; }
        public Builder putMetadata(String k, Object v) { this.metadata.put(k, v); return this; }

        public CombatFeelContext build() { return new CombatFeelContext(this); }
    }
}
