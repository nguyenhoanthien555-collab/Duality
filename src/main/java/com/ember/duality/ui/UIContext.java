package com.ember.duality.ui;

import com.ember.duality.boss.BossContext;
import com.ember.duality.combat.CombatProfile;
import com.ember.duality.encounter.EncounterContext;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.*;

/**
 * Immutable runtime context for a UI element request.
 *
 * Contains everything the UIManager needs to decide WHAT to show,
 * to WHOM, and in what gameplay context. The context travels with
 * the UI element through the pipeline — request → show → hide.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 13_UI_UX.md — UI Context and Data Flow
 */
public class UIContext {

    private final Player player;
    private final BossContext boss;
    private final CombatProfile combatProfile;
    private final EncounterContext encounter;
    private final ResourceLocation presence;
    private final ResourceLocation balance;
    private final ResourceLocation worldEvent;
    private final ResourceLocation loot;
    private final ResourceLocation codex;
    private final BlockPos position;
    private final Map<String, Object> metadata;

    private UIContext(Builder builder) {
        this.player = builder.player;
        this.boss = builder.boss;
        this.combatProfile = builder.combatProfile;
        this.encounter = builder.encounter;
        this.presence = builder.presence;
        this.balance = builder.balance;
        this.worldEvent = builder.worldEvent;
        this.loot = builder.loot;
        this.codex = builder.codex;
        this.position = builder.position;
        this.metadata = Collections.unmodifiableMap(new HashMap<>(builder.metadata));
    }

    public Player getPlayer() { return player; }
    public BossContext getBoss() { return boss; }
    public CombatProfile getCombatProfile() { return combatProfile; }
    public EncounterContext getEncounter() { return encounter; }
    public ResourceLocation getPresence() { return presence; }
    public ResourceLocation getBalance() { return balance; }
    public ResourceLocation getWorldEvent() { return worldEvent; }
    public ResourceLocation getLoot() { return loot; }
    public ResourceLocation getCodex() { return codex; }
    public BlockPos getPosition() { return position; }

    @SuppressWarnings("unchecked")
    public <T> T getMetadata(String key, Class<T> type) {
        Object v = metadata.get(key);
        return type.isInstance(v) ? (T) v : null;
    }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private Player player;
        private BossContext boss;
        private CombatProfile combatProfile;
        private EncounterContext encounter;
        private ResourceLocation presence;
        private ResourceLocation balance;
        private ResourceLocation worldEvent;
        private ResourceLocation loot;
        private ResourceLocation codex;
        private BlockPos position;
        private final Map<String, Object> metadata = new HashMap<>();

        public Builder player(Player p) { this.player = p; return this; }
        public Builder boss(BossContext b) { this.boss = b; return this; }
        public Builder combatProfile(CombatProfile p) { this.combatProfile = p; return this; }
        public Builder encounter(EncounterContext e) { this.encounter = e; return this; }
        public Builder presence(ResourceLocation p) { this.presence = p; return this; }
        public Builder balance(ResourceLocation b) { this.balance = b; return this; }
        public Builder worldEvent(ResourceLocation e) { this.worldEvent = e; return this; }
        public Builder loot(ResourceLocation l) { this.loot = l; return this; }
        public Builder codex(ResourceLocation c) { this.codex = c; return this; }
        public Builder position(BlockPos p) { this.position = p; return this; }
        public Builder putMetadata(String k, Object v) { this.metadata.put(k, v); return this; }

        public UIContext build() { return new UIContext(this); }
    }
}
