package com.ember.duality.eclipse;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Forge persistent-data serialization for {@link EclipseMartialState}, active Hold-RMB charge
 * snapshot, Stage III Tier 3 {@code Song Ảnh} follow-up wave echo, and Solar Scorch debuff.
 *
 * <p>Uses {@code entity.getPersistentData()} exclusively — zero static player/entity maps.
 */
public final class EclipseMartialData {

    public static final String ROOT_KEY = "duality_eclipse_martial";
    public static final String KEY_PENDING_WAVE_ECHO = "pending_wave_echo";
    public static final String KEY_SOLAR_SCORCH = "duality_eclipse_solar_scorch";

    private static final String KEY_CHARGE_INIT_STACKS = "charge_init_stacks";
    private static final String KEY_CHARGE_INIT_QI = "charge_init_qi";
    private static final String KEY_LAST_TIER_PING = "last_tier_ping";
    private static final String KEY_LAST_SYNC_HASH = "last_sync_hash";

    /** Deterministic UUID for Solar Scorch (-20% armor debuff on victim). */
    public static final UUID SOLAR_SCORCH_ARMOR_UUID =
            UUID.fromString("9c8d2a11-4f3b-4c62-a801-7e5f0d1b3e42");
    /** Deterministic UUID for Stage II Solar / Stage III Quang Trạch (+10% movement speed). */
    public static final UUID QUANG_TRACH_SPEED_UUID =
            UUID.fromString("4a71c3e2-91b5-4d8a-92e4-6f3c8b201a77");

    private EclipseMartialData() {}

    public static EclipseMartialState read(Player player) {
        EclipseMartialState state = new EclipseMartialState();
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        if (root.isEmpty()) return state;
        state.setQi(root.getInt("qi"));
        state.setComboStep(root.getInt("comboStep"));
        state.setComboExpireTick(root.getLong("comboExpire"));
        state.setLastCombatTick(root.getLong("lastCombat"));
        state.setLastDecayTick(root.getLong("lastDecay"));
        state.setDragonSlayerUntilTick(root.getLong("dragonSlayerUntil"));
        state.setAegisSaveCooldownUntilTick(root.getLong("aegisCd"));
        state.setSkillCooldownUntilTick(root.getLong("skillCd"));
        state.setSkillCooldownTotalTicks(root.getInt("skillCdTotal"));
        return state;
    }

    public static void write(Player player, EclipseMartialState state) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        root.putInt("qi", state.qi());
        root.putInt("comboStep", state.comboStep());
        root.putLong("comboExpire", state.comboExpireTick());
        root.putLong("lastCombat", state.lastCombatTick());
        root.putLong("lastDecay", state.lastDecayTick());
        root.putLong("dragonSlayerUntil", state.dragonSlayerUntilTick());
        root.putLong("aegisCd", state.aegisSaveCooldownUntilTick());
        root.putLong("skillCd", state.skillCooldownUntilTick());
        root.putInt("skillCdTotal", state.skillCooldownTotalTicks());
        player.getPersistentData().put(ROOT_KEY, root);
    }

    // ===== Active Hold-RMB Charge Snapshot =====

    public static void beginCharge(Player player, int initialQi) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        int clamped = EclipseMartialState.clampQi(initialQi);
        root.putInt(KEY_CHARGE_INIT_QI, clamped);
        root.putInt(KEY_CHARGE_INIT_STACKS, EclipseMartialState.qiTiers(clamped));
        root.putInt(KEY_LAST_TIER_PING, 0);
        player.getPersistentData().put(ROOT_KEY, root);
    }

    public static int getChargeInitQi(Player player) {
        return player.getPersistentData().getCompound(ROOT_KEY).getInt(KEY_CHARGE_INIT_QI);
    }

    public static int getChargeInitStacks(Player player) {
        return player.getPersistentData().getCompound(ROOT_KEY).getInt(KEY_CHARGE_INIT_STACKS);
    }

    public static int getLastTierPing(Player player) {
        return player.getPersistentData().getCompound(ROOT_KEY).getInt(KEY_LAST_TIER_PING);
    }

    public static void setLastTierPing(Player player, int tier) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        root.putInt(KEY_LAST_TIER_PING, tier);
        player.getPersistentData().put(ROOT_KEY, root);
    }

    public static void clearCharge(Player player) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        root.remove(KEY_CHARGE_INIT_QI);
        root.remove(KEY_CHARGE_INIT_STACKS);
        root.remove(KEY_LAST_TIER_PING);
        player.getPersistentData().put(ROOT_KEY, root);
    }

    public static int getLastSyncHash(Player player) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        return root.contains(KEY_LAST_SYNC_HASH) ? root.getInt(KEY_LAST_SYNC_HASH) : Integer.MIN_VALUE;
    }

    public static void setLastSyncHash(Player player, int hash) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        root.putInt(KEY_LAST_SYNC_HASH, hash);
        player.getPersistentData().put(ROOT_KEY, root);
    }

    // ===== Pending Stage III Tier 3 Song Ảnh (Trailing Sword-Qi Echo) =====

    public record PendingWaveEcho(
            long triggerTick,
            double x, double y, double z,
            float yaw, float pitch,
            float baseDamage,
            float armorPierce,
            int stage,
            int branch) {}

    public static void scheduleWaveEcho(Player player, PendingWaveEcho echo) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        CompoundTag tag = new CompoundTag();
        tag.putLong("tick", echo.triggerTick());
        tag.putDouble("x", echo.x());
        tag.putDouble("y", echo.y());
        tag.putDouble("z", echo.z());
        tag.putFloat("yaw", echo.yaw());
        tag.putFloat("pitch", echo.pitch());
        tag.putFloat("dmg", echo.baseDamage());
        tag.putFloat("pierce", echo.armorPierce());
        tag.putInt("stage", echo.stage());
        tag.putInt("branch", echo.branch());
        root.put(KEY_PENDING_WAVE_ECHO, tag);
        player.getPersistentData().put(ROOT_KEY, root);
    }

    @Nullable
    public static PendingWaveEcho readPendingWaveEcho(Player player) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        if (!root.contains(KEY_PENDING_WAVE_ECHO)) return null;
        CompoundTag tag = root.getCompound(KEY_PENDING_WAVE_ECHO);
        return new PendingWaveEcho(
                tag.getLong("tick"),
                tag.getDouble("x"),
                tag.getDouble("y"),
                tag.getDouble("z"),
                tag.getFloat("yaw"),
                tag.getFloat("pitch"),
                tag.getFloat("dmg"),
                tag.getFloat("pierce"),
                tag.getInt("stage"),
                tag.getInt("branch"));
    }

    public static void clearPendingWaveEcho(Player player) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        root.remove(KEY_PENDING_WAVE_ECHO);
        player.getPersistentData().put(ROOT_KEY, root);
    }

    // ===== Solar Scorch (-20% Armor + 2.5/s Light Magic DoT for 80t) =====

    public static void applySolarScorch(LivingEntity target, Player attacker, long now) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("expire", now + EclipseMartialState.SOLAR_SCORCH_DURATION_TICKS);
        tag.putLong("nextDot", now + 20L);
        tag.putUUID("attacker", attacker.getUUID());
        target.getPersistentData().put(KEY_SOLAR_SCORCH, tag);

        AttributeInstance armor = target.getAttribute(Attributes.ARMOR);
        if (armor != null && armor.getModifier(SOLAR_SCORCH_ARMOR_UUID) == null) {
            armor.addTransientModifier(new AttributeModifier(
                    SOLAR_SCORCH_ARMOR_UUID,
                    "duality_eclipse_solar_scorch",
                    EclipseMartialState.SOLAR_SCORCH_ARMOR_REDUCTION,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    public static void clearSolarScorch(LivingEntity target) {
        target.getPersistentData().remove(KEY_SOLAR_SCORCH);
        AttributeInstance armor = target.getAttribute(Attributes.ARMOR);
        if (armor != null && armor.getModifier(SOLAR_SCORCH_ARMOR_UUID) != null) {
            armor.removeModifier(SOLAR_SCORCH_ARMOR_UUID);
        }
    }

    // ===== Quang Trạch (+10% Move Speed on Stage II Solar / Stage III) =====

    public static void setQuangTrachSpeed(Player player, boolean active) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        boolean present = speed.getModifier(QUANG_TRACH_SPEED_UUID) != null;
        if (active && !present) {
            speed.addTransientModifier(new AttributeModifier(
                    QUANG_TRACH_SPEED_UUID,
                    "duality_eclipse_quang_trach",
                    EclipseMartialState.SOLAR_MOVE_SPEED_BONUS,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        } else if (!active && present) {
            speed.removeModifier(QUANG_TRACH_SPEED_UUID);
        }
    }
}
