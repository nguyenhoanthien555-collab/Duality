package com.ember.duality.element.network;

import com.ember.duality.Duality;
import com.ember.duality.element.monster.ElementalMonsterState;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side read cache of Elemental Monster state, keyed by entity id.
 *
 * <p>Kept separate from {@link ClientElementCache} on purpose. That cache is the client mirror of the
 * affliction and resistance systems and has its own contract; monster state is a different dimension with a
 * different lifetime, and folding it in would have widened a class other features already depend on. Both
 * are fed from the same server dirty-set flush, so this is a second table, not a second sync system.
 *
 * <p>Read-only from the client's point of view: entries only ever arrive from
 * {@link ElementalMonsterSnapshotPacket}, and the server remains authoritative.
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT)
public final class ClientElementalMonsterCache {

    /** One view per tracked monster. Absent means "not a monster, as far as this client knows". */
    public record MonsterView(
            @Nullable ResourceLocation elementId,
            int intensity,
            int remainingDuration,
            @Nonnull ElementalMonsterState state,
            int stateTicks,
            boolean spellcaster,
            float cooldownMultiplier
    ) {
        public boolean hasElement() {
            return elementId != null;
        }
    }

    private static final Map<Integer, MonsterView> VIEWS = new ConcurrentHashMap<>();

    private ClientElementalMonsterCache() {}

    /**
     * Accepts a server snapshot.
     *
     * <p>A snapshot with no element removes the entry rather than storing an empty one, so a monster whose
     * element expired stops being reported as a monster instead of lingering as a hollow record.
     */
    public static void accept(@Nullable ElementalMonsterSnapshotPacket packet) {
        if (packet == null) return;
        if (!packet.hasElement()) {
            VIEWS.remove(packet.entityId());
            return;
        }
        VIEWS.put(packet.entityId(), new MonsterView(
                packet.elementId(),
                packet.intensity(),
                packet.remainingDuration(),
                packet.state(),
                packet.stateTicks(),
                packet.spellcaster(),
                packet.cooldownMultiplier()
        ));
    }

    /** The cached view for an entity id, or null when this client has none. */
    @Nullable
    public static MonsterView get(int entityId) {
        return VIEWS.get(entityId);
    }

    public static boolean isElementalMonster(int entityId) {
        return VIEWS.containsKey(entityId);
    }

    @Nullable
    public static ResourceLocation getElement(int entityId) {
        MonsterView view = VIEWS.get(entityId);
        return view == null ? null : view.elementId();
    }

    @Nonnull
    public static ElementalMonsterState getState(int entityId) {
        MonsterView view = VIEWS.get(entityId);
        return view == null ? ElementalMonsterState.NORMAL : view.state();
    }

    public static boolean isSpellcaster(int entityId) {
        MonsterView view = VIEWS.get(entityId);
        return view != null && view.spellcaster();
    }

    public static void remove(int entityId) {
        VIEWS.remove(entityId);
    }

    // The same lifecycle its sibling ClientElementCache already has: the server only sends a
    // snapshot when a monster's state changes, so without these two hooks a view would survive
    // the entity leaving render distance or the whole client leaving the server — and a
    // recycled entity id in the next world would read as a monster it is not.

    @SubscribeEvent
    public static void onEntityLeaveLevel(net.minecraftforge.event.entity.EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() != null) {
            remove(event.getEntity().getId());
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    /** Clears every entry. Called on disconnect, where entity ids from the old session are meaningless. */
    public static void clear() {
        VIEWS.clear();
    }

    public static int size() {
        return VIEWS.size();
    }
}
