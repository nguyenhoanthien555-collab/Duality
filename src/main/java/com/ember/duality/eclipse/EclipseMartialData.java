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
 * Forge persistent-data serialization for {@link EclipseMartialState}, delayed martial triggers
 * (Stage III {@code Song Ảnh} dual echo &amp; {@code Sheathe Pop} detonation), Solar Scorch, and
 * Lunar {@code Dạ Hành} de-aggro.
 *
 * <p>Uses {@code entity.getPersistentData()} exclusively — zero static player/entity maps, so state
 * survives restarts, travels across dimensions, and never leaks memory.
 */
public final class EclipseMartialData {

    public static final String ROOT_KEY = "duality_eclipse_martial";
    public static final String KEY_PENDING_ECHO = "pending_echo";
    public static final String KEY_PENDING_SHEATHE = "pending_sheathe";
    public static final String KEY_SOLAR_SCORCH = "duality_eclipse_solar_scorch";
    public static final String KEY_DEAGGRO_UNTIL = "duality_eclipse_deaggro_until";

    private static final String KEY_PERFECT_PINGED = "perfect_pinged";
    private static final String KEY_LAST_SYNC_HASH = "last_sync_hash";

    /** Deterministic UUID for Solar Scorch (-20% armor debuff on victim). */
    public static final UUID SOLAR_SCORCH_ARMOR_UUID =
            UUID.fromString("9c8d2a11-4f3b-4c62-a801-7e5f0d1b3e42");
    /** Deterministic UUID for Stage II Solar Quang Trạch (+10% movement speed on wielder). */
    public static final UUID QUANG_TRACH_SPEED_UUID =
            UUID.fromString("4a71c3e2-91b5-4d8a-92e4-6f3c8b201a77");

    public static final int SHEATHE_KIND_LUNAR = 1;
    public static final int SHEATHE_KIND_ABSOLUTE = 2;

    private EclipseMartialData() {}

    public static EclipseMartialState read(Player player) {
        EclipseMartialState state = new EclipseMartialState();
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        if (root.isEmpty()) return state;
        state.setQi(root.getInt("qi"));
        state.setStance(root.getInt("stance"));
        state.setComboStep(root.getInt("comboStep"));
        state.setComboExpireTick(root.getLong("comboExpire"));
        state.setLastCombatTick(root.getLong("lastCombat"));
        state.setLastDecayTick(root.getLong("lastDecay"));
        state.setParryActiveUntilTick(root.getLong("parryUntil"));
        state.setParryCooldownUntilTick(root.getLong("parryCd"));
        state.setRiposteUntilTick(root.getLong("riposteUntil"));
        state.setHarmonyUntilTick(root.getLong("harmonyUntil"));
        state.setDragonSlayerUntilTick(root.getLong("dragonSlayerUntil"));
        state.setAegisSaveCooldownUntilTick(root.getLong("aegisCd"));
        state.setDashCooldownUntilTick(root.getLong("dashCd"));
        state.setDashIFramesUntilTick(root.getLong("dashIFrames"));
        state.setSkillCooldownUntilTick(root.getLong("skillCd"));
        return state;
    }

    public static void write(Player player, EclipseMartialState state) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        root.putInt("qi", state.qi());
        root.putInt("stance", state.stance());
        root.putInt("comboStep", state.comboStep());
        root.putLong("comboExpire", state.comboExpireTick());
        root.putLong("lastCombat", state.lastCombatTick());
        root.putLong("lastDecay", state.lastDecayTick());
        root.putLong("parryUntil", state.parryActiveUntilTick());
        root.putLong("parryCd", state.parryCooldownUntilTick());
        root.putLong("riposteUntil", state.riposteUntilTick());
        root.putLong("harmonyUntil", state.harmonyUntilTick());
        root.putLong("dragonSlayerUntil", state.dragonSlayerUntilTick());
        root.putLong("aegisCd", state.aegisSaveCooldownUntilTick());
        root.putLong("dashCd", state.dashCooldownUntilTick());
        root.putLong("dashIFrames", state.dashIFramesUntilTick());
        root.putLong("skillCd", state.skillCooldownUntilTick());
        player.getPersistentData().put(ROOT_KEY, root);
    }

    public static boolean isPerfectPinged(Player player) {
        return player.getPersistentData().getCompound(ROOT_KEY).getBoolean(KEY_PERFECT_PINGED);
    }

    public static void setPerfectPinged(Player player, boolean pinged) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        root.putBoolean(KEY_PERFECT_PINGED, pinged);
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

    // ===== Pending Song Ảnh (Stage III Dual Echo) =====

    public record PendingEcho(long triggerTick, int targetId, float damage, int stance, float poise) {}

    public static void scheduleEcho(Player player, long triggerTick, int targetId,
                                    float damage, int stance, float poise) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        CompoundTag tag = new CompoundTag();
        tag.putLong("tick", triggerTick);
        tag.putInt("target", targetId);
        tag.putFloat("dmg", damage);
        tag.putInt("stance", stance);
        tag.putFloat("poise", poise);
        root.put(KEY_PENDING_ECHO, tag);
        player.getPersistentData().put(ROOT_KEY, root);
    }

    @Nullable
    public static PendingEcho readPendingEcho(Player player) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        if (!root.contains(KEY_PENDING_ECHO)) return null;
        CompoundTag tag = root.getCompound(KEY_PENDING_ECHO);
        return new PendingEcho(
                tag.getLong("tick"),
                tag.getInt("target"),
                tag.getFloat("dmg"),
                tag.getInt("stance"),
                tag.getFloat("poise"));
    }

    public static void clearPendingEcho(Player player) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        root.remove(KEY_PENDING_ECHO);
        player.getPersistentData().put(ROOT_KEY, root);
    }

    // ===== Pending Sheathe Pop (Stage II Lunar & Stage III Absolute Finisher) =====

    public record PendingSheathePop(
            long triggerTick,
            int kind,
            double x, double y, double z,
            float yaw, float pitch,
            float damage,
            float armorPierce,
            double radius,
            boolean harmony,
            boolean perfect,
            int stage,
            boolean holyBranch,
            boolean unholyBranch,
            int[] targetIds) {}

    public static void scheduleSheathePop(Player player, PendingSheathePop pop) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        CompoundTag tag = new CompoundTag();
        tag.putLong("tick", pop.triggerTick());
        tag.putInt("kind", pop.kind());
        tag.putDouble("x", pop.x());
        tag.putDouble("y", pop.y());
        tag.putDouble("z", pop.z());
        tag.putFloat("yaw", pop.yaw());
        tag.putFloat("pitch", pop.pitch());
        tag.putFloat("dmg", pop.damage());
        tag.putFloat("pierce", pop.armorPierce());
        tag.putDouble("radius", pop.radius());
        tag.putBoolean("harmony", pop.harmony());
        tag.putBoolean("perfect", pop.perfect());
        tag.putInt("stage", pop.stage());
        tag.putBoolean("holyBranch", pop.holyBranch());
        tag.putBoolean("unholyBranch", pop.unholyBranch());
        tag.putIntArray("targets", pop.targetIds());
        root.put(KEY_PENDING_SHEATHE, tag);
        player.getPersistentData().put(ROOT_KEY, root);
    }

    @Nullable
    public static PendingSheathePop readPendingSheathePop(Player player) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        if (!root.contains(KEY_PENDING_SHEATHE)) return null;
        CompoundTag tag = root.getCompound(KEY_PENDING_SHEATHE);
        return new PendingSheathePop(
                tag.getLong("tick"),
                tag.getInt("kind"),
                tag.getDouble("x"),
                tag.getDouble("y"),
                tag.getDouble("z"),
                tag.getFloat("yaw"),
                tag.getFloat("pitch"),
                tag.getFloat("dmg"),
                tag.getFloat("pierce"),
                tag.getDouble("radius"),
                tag.getBoolean("harmony"),
                tag.getBoolean("perfect"),
                tag.getInt("stage"),
                tag.getBoolean("holyBranch"),
                tag.getBoolean("unholyBranch"),
                tag.getIntArray("targets"));
    }

    public static void clearPendingSheathePop(Player player) {
        CompoundTag root = player.getPersistentData().getCompound(ROOT_KEY);
        root.remove(KEY_PENDING_SHEATHE);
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

    // ===== Quang Trạch (+10% Move Speed in SOLAR Stance) =====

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
