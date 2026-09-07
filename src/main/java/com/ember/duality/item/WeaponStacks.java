package com.ember.duality.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Per-target, per-wielder stack counters and per-wielder cooldown stamps, both on Forge persistent data.
 *
 * <p>Six of the new weapons need the same two things: "how many times has <em>this</em> player hit
 * <em>this</em> mob lately" and "has <em>this</em> player's proc come back yet". The Eclipse Blade already
 * proved what happens when that plumbing is written per weapon — its marks lived in a
 * {@code static Map<UUID, List<Boolean>>} that lost everything on restart, never released an entry for a
 * mob that wandered off, and was shared by every blade on the server. Writing that six more times would
 * reproduce the bug six more times, so it is written once here.
 *
 * <p>Counters are keyed by target <em>and</em> owner, which matters more than it looks. Storing a bare
 * count on the target would let two players co-operatively fill one counter at twice the rate and then
 * proc twice off it, and keying it to a single owner instead would make a second player's help actively
 * reset the first player's progress. Neither is a mechanic anyone asked for. A sub-compound per owner
 * costs a few bytes on entities that are in combat and gives each wielder their own honest progress.
 *
 * <p>Lapsed entries are pruned on every read of a key rather than on a tick handler, so nothing grows
 * without bound and nothing needs to be registered to keep it from doing so. Combat data lives on the
 * entity, which means it saves with the entity, survives a restart, follows it through a portal, and is
 * collected when the entity is.
 */
public final class WeaponStacks {

    /** Sub-tags inside a weapon's own compound: the count, and the game time it lapses at. */
    private static final String COUNT = "h";
    private static final String EXPIRE = "t";

    private WeaponStacks() {
    }

    /**
     * How many stacks {@code owner} currently holds on {@code target}, after expiry.
     *
     * <p>Reading prunes, so a caller that only ever reads still keeps the store bounded.
     */
    public static int stacks(LivingEntity target, String key, UUID owner, long now) {
        return stacksIn(target.getPersistentData(), key, owner, now);
    }

    /**
     * Add one stack, capped at {@code max}, and refresh the window to {@code durationTicks}.
     *
     * <p>Returns the resulting count. The window is refreshed even when the count is already at the cap,
     * which is the fix the Eclipse Blade needed: it used to return early at its own cap and so froze the
     * expiry stamp, quietly lapsing a full board mid-fight while the wielder was actively holding it.
     */
    public static int add(LivingEntity target, String key, UUID owner, long now, int max, int durationTicks) {
        return addIn(target.getPersistentData(), key, owner, now, max, durationTicks);
    }

    /**
     * Every owner holding at least one unlapsed stack on {@code target}.
     *
     * <p>The reverse lookup, needed when the trigger is something that happens to the target rather than
     * something a known wielder does — a death, where the question is which players had a claim on this mob
     * and the mob is the only thing that knows.
     */
    public static List<UUID> owners(LivingEntity target, String key, long now) {
        return ownersIn(target.getPersistentData(), key, now);
    }

    /** Drop {@code owner}'s stacks on {@code target}, as a proc consuming them does. */
    public static void clear(LivingEntity target, String key, UUID owner) {
        clearIn(target.getPersistentData(), key, owner);
    }

    /**
     * Whether {@code player}'s {@code key} proc is off cooldown.
     *
     * <p>An unstamped player is ready, so a weapon works the first time it is swung rather than owing the
     * wielder one cooldown for having just picked it up.
     */
    public static boolean ready(Player player, String key, long now, int cooldownTicks) {
        return readyIn(player.getPersistentData(), key, now, cooldownTicks);
    }

    /**
     * Ticks until {@code key} is ready, clamped at zero.
     *
     * <p>Clamped low as well as high: a world whose time ran backwards — a rollback, or a stack carried to
     * a level with a lower game time — would otherwise read as a cooldown lasting until the clock caught
     * up, which for a restored backup is effectively forever.
     */
    public static int remaining(Player player, String key, long now, int cooldownTicks) {
        return remainingIn(player.getPersistentData(), key, now, cooldownTicks);
    }

    /** Record that {@code key} just fired for {@code player}. */
    public static void stamp(Player player, String key, long now) {
        stampIn(player.getPersistentData(), key, now);
    }

    // ------------------------------------------------------------------------------------------------
    // The same seven operations against a bare compound.
    //
    // Every entity-facing method above is now a one-line delegation to one of these, because
    // getPersistentData() hands back the live tag rather than a copy, so a mutation here is the same
    // mutation there. Splitting them out costs nothing at runtime and buys the one thing the entity
    // signatures cannot give: a test. LivingEntity cannot be constructed in a headless JUnit run --
    // touching a registry throws "Not bootstrapped" -- while CompoundTag is plain NBT and constructs
    // fine. So the expiry, cap and rollback-clamp arithmetic that six weapons depend on is now
    // checkable against the code that actually runs in game rather than a restatement of it in a test.
    // ------------------------------------------------------------------------------------------------

    /** {@link #stacks} against a persistent-data compound. */
    public static int stacksIn(CompoundTag data, String key, UUID owner, long now) {
        CompoundTag all = prune(data, key, now);
        String id = owner.toString();
        return all.contains(id) ? all.getCompound(id).getInt(COUNT) : 0;
    }

    /** {@link #add} against a persistent-data compound. */
    public static int addIn(CompoundTag data, String key, UUID owner, long now, int max, int durationTicks) {
        CompoundTag all = prune(data, key, now);
        String id = owner.toString();

        int count = all.contains(id) ? all.getCompound(id).getInt(COUNT) : 0;
        count = Math.min(max, count + 1);

        CompoundTag entry = new CompoundTag();
        entry.putInt(COUNT, count);
        entry.putLong(EXPIRE, now + durationTicks);
        all.put(id, entry);

        data.put(key, all);
        return count;
    }

    /** {@link #owners} against a persistent-data compound. */
    public static List<UUID> ownersIn(CompoundTag data, String key, long now) {
        CompoundTag all = prune(data, key, now);
        List<UUID> found = new ArrayList<>();
        for (String id : all.getAllKeys()) {
            try {
                found.add(UUID.fromString(id));
            } catch (IllegalArgumentException malformed) {
                // A key that is not a UUID cannot have been written by this class. Skipped rather than
                // thrown on, because the alternative is one hand-edited or foreign tag on one mob crashing
                // every death that mob is involved in.
            }
        }
        return found;
    }

    /** {@link #clear} against a persistent-data compound. */
    public static void clearIn(CompoundTag data, String key, UUID owner) {
        if (!data.contains(key)) {
            return;
        }
        CompoundTag all = data.getCompound(key);
        all.remove(owner.toString());
        if (all.isEmpty()) {
            data.remove(key);
        } else {
            data.put(key, all);
        }
    }

    /** {@link #ready} against a persistent-data compound. */
    public static boolean readyIn(CompoundTag data, String key, long now, int cooldownTicks) {
        return remainingIn(data, key, now, cooldownTicks) <= 0;
    }

    /** {@link #remaining} against a persistent-data compound. */
    public static int remainingIn(CompoundTag data, String key, long now, int cooldownTicks) {
        if (!data.contains(key)) {
            return 0;
        }
        long since = now - data.getLong(key);
        if (since < 0) {
            return 0;
        }
        return since >= cooldownTicks ? 0 : (int) (cooldownTicks - since);
    }

    /** {@link #stamp} against a persistent-data compound. */
    public static void stampIn(CompoundTag data, String key, long now) {
        data.putLong(key, now);
    }

    /**
     * The key's compound with every lapsed owner entry dropped, written back only when something changed.
     *
     * <p>Not written back on a no-op read, because {@code getPersistentData} is saved with the entity and
     * a read that dirties it would mean every glance at a counter costs a write.
     */
    private static CompoundTag prune(CompoundTag data, String key, long now) {
        if (!data.contains(key)) {
            return new CompoundTag();
        }
        CompoundTag all = data.getCompound(key);

        List<String> lapsed = new ArrayList<>();
        for (String id : all.getAllKeys()) {
            if (all.getCompound(id).getLong(EXPIRE) <= now) {
                lapsed.add(id);
            }
        }
        if (lapsed.isEmpty()) {
            return all;
        }

        lapsed.forEach(all::remove);
        if (all.isEmpty()) {
            data.remove(key);
        } else {
            data.put(key, all);
        }
        return all;
    }
}
