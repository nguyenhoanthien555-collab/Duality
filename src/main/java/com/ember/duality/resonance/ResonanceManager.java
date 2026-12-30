package com.ember.duality.resonance;

import com.ember.duality.CuriosPoller;
import com.ember.duality.Duality;
import com.ember.duality.curios.CuriosSetup;
import com.ember.duality.element.ElementIds;
import com.ember.duality.item.ElementCharmItem;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Detects equipment resonance sets and Elemental Pair Resonances by polling Curios inventory.
 * Fires ResonanceActivated/ResonanceDeactivated events.
 * Polling is handled by CuriosPoller — this class does NOT subscribe to tick events.
 */
public final class ResonanceManager {

    private static final String NBT_UNLOCKED = "duality:unlocked_resonances";

    public static final ResourceLocation ATTUNED_FOCUS = id("attuned_focus");
    public static final ResourceLocation CATALYST_FLOW = id("catalyst_flow");
    public static final ResourceLocation EQUILIBRIUM_CONDUIT = id("equilibrium_conduit");

    /** Player UUID → set of currently active resonance IDs. */
    private static final Map<UUID, Set<ResourceLocation>> activeResonances = new ConcurrentHashMap<>();

    /** Player UUID → set of resonance IDs the player has ever unlocked (persisted in player NBT). */
    private static final Map<UUID, Set<ResourceLocation>> unlockedResonances = new ConcurrentHashMap<>();

    private ResonanceManager() {}

    /** Called by CuriosPoller with pre-scanned equipped items. */
    public static void onCuriosPoll(ServerPlayer player, Set<ResourceLocation> equipped) {
        UUID pid = player.getUUID();
        Set<ResourceLocation> previous = activeResonances.getOrDefault(pid, Collections.emptySet());
        Set<ResourceLocation> current = new HashSet<>();

        for (ResonanceProfile profile : ResonanceRegistry.getAll()) {
            if (profile.matches(equipped)) {
                current.add(profile.getResonanceId());
            }
        }

        // Dynamic Elemental Pair Resonances from the two duality_element_charm slots ([G] & [H]).
        ResourceLocation pairId = resolveElementalPairResonance(player);
        if (pairId != null) {
            current.add(pairId);
        }

        boolean unlockedChanged = false;
        for (ResourceLocation rid : current) {
            if (!previous.contains(rid)) {
                ResonanceProfile profile = ResonanceRegistry.get(rid);
                if (profile != null) {
                    MinecraftForge.EVENT_BUS.post(new ResonanceEvents.ResonanceActivated(pid, profile));
                    if (unlockedResonances.computeIfAbsent(pid, k -> ConcurrentHashMap.newKeySet()).add(rid)) {
                        unlockedChanged = true;
                    }
                    Duality.LOGGER.info("Resonance ACTIVATED: {} for player {} (items: {})",
                            profile.getDisplayName(), pid.toString().substring(0, 8), equipped);
                }
            }
        }
        for (ResourceLocation rid : previous) {
            if (!current.contains(rid)) {
                ResonanceProfile profile = ResonanceRegistry.get(rid);
                if (profile != null) {
                    MinecraftForge.EVENT_BUS.post(new ResonanceEvents.ResonanceDeactivated(pid, profile));
                    Duality.LOGGER.info("Resonance DEACTIVATED: {} for player {}",
                            profile.getDisplayName(), pid.toString().substring(0, 8));
                }
            }
        }

        activeResonances.put(pid, current);
        if (unlockedChanged) {
            saveUnlockedToNbt(player);
        }
    }

    private static ResourceLocation resolveElementalPairResonance(ServerPlayer player) {
        ItemStack s0 = CuriosSetup.getCharmInSlot(player, 0);
        ItemStack s1 = CuriosSetup.getCharmInSlot(player, 1);
        if (s0.isEmpty() || s1.isEmpty()) return null;
        if (!(s0.getItem() instanceof ElementCharmItem c0) || !(s1.getItem() instanceof ElementCharmItem c1)) {
            return null;
        }
        ResourceLocation e0 = c0.getElementId();
        ResourceLocation e1 = c1.getElementId();
        if (e0 == null || e1 == null) return null;

        if (e0.equals(e1)) {
            return ATTUNED_FOCUS;
        }
        boolean isLightDark = (ElementIds.LIGHT.equals(e0) && ElementIds.DARKNESS.equals(e1))
                || (ElementIds.DARKNESS.equals(e0) && ElementIds.LIGHT.equals(e1));
        if (isLightDark) {
            return EQUILIBRIUM_CONDUIT;
        }
        return CATALYST_FLOW;
    }

    // ===== QUERIES =====

    public static Set<ResourceLocation> getActive(UUID pid) {
        return activeResonances.getOrDefault(pid, Collections.emptySet());
    }

    public static Set<ResourceLocation> getUnlocked(UUID pid) {
        return unlockedResonances.getOrDefault(pid, Collections.emptySet());
    }

    public static boolean hasUnlocked(UUID pid, ResourceLocation resonanceId) {
        return getUnlocked(pid).contains(resonanceId);
    }

    // ===== PERSISTENCE =====

    private static void saveUnlockedToNbt(Player player) {
        Set<ResourceLocation> unlocked = unlockedResonances.get(player.getUUID());
        if (unlocked == null || unlocked.isEmpty()) {
            player.getPersistentData().remove(NBT_UNLOCKED);
            return;
        }
        ListTag list = new ListTag();
        unlocked.stream()
                .map(ResourceLocation::toString)
                .sorted()
                .forEach(s -> list.add(StringTag.valueOf(s)));
        player.getPersistentData().put(NBT_UNLOCKED, list);
    }

    private static void loadUnlockedFromNbt(Player player) {
        Set<ResourceLocation> set = ConcurrentHashMap.newKeySet();
        if (player.getPersistentData().contains(NBT_UNLOCKED, Tag.TAG_LIST)) {
            ListTag list = player.getPersistentData().getList(NBT_UNLOCKED, Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                ResourceLocation rid = ResourceLocation.tryParse(list.getString(i));
                if (rid != null) {
                    set.add(rid);
                }
            }
        }
        if (!set.isEmpty()) {
            unlockedResonances.put(player.getUUID(), set);
        }
    }

    // ===== LIFECYCLE =====

    public static void clearPlayer(UUID pid) {
        activeResonances.remove(pid);
    }

    public static void clearAll() {
        activeResonances.clear();
        unlockedResonances.clear();
    }

    @Mod.EventBusSubscriber(modid = Duality.MOD_ID)
    public static final class Lifecycle {
        @SubscribeEvent
        public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            loadUnlockedFromNbt(event.getEntity());
        }

        @SubscribeEvent
        public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            saveUnlockedToNbt(event.getEntity());
            clearPlayer(event.getEntity().getUUID());
            unlockedResonances.remove(event.getEntity().getUUID());
        }

        @SubscribeEvent
        public static void onClone(PlayerEvent.Clone event) {
            Player oldPlayer = event.getOriginal();
            Player newPlayer = event.getEntity();
            if (oldPlayer.getPersistentData().contains(NBT_UNLOCKED, Tag.TAG_LIST)) {
                newPlayer.getPersistentData().put(NBT_UNLOCKED,
                        oldPlayer.getPersistentData().getList(NBT_UNLOCKED, Tag.TAG_STRING).copy());
            }
            Set<ResourceLocation> prevUnlocked = unlockedResonances.get(oldPlayer.getUUID());
            if (prevUnlocked != null && !prevUnlocked.isEmpty()) {
                unlockedResonances.computeIfAbsent(newPlayer.getUUID(), k -> ConcurrentHashMap.newKeySet())
                        .addAll(prevUnlocked);
            }
            if (event.isWasDeath()) {
                // Force next refresh/respawn to re-apply attribute modifiers and effects on the new body.
                clearPlayer(oldPlayer.getUUID());
            }
        }

        @SubscribeEvent
        public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
            if (event.getEntity() instanceof ServerPlayer serverPlayer) {
                clearPlayer(serverPlayer.getUUID());
                CuriosPoller.refresh(serverPlayer);
            }
        }

        @SubscribeEvent
        public static void onServerStop(ServerStoppedEvent event) {
            clearAll();
        }
    }

    // ===== DEFAULT PROFILES =====

    static {
        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("divine_covenant")).displayName("Divine Covenant")
                .description("The light answers to those who fully commit.")
                .addRequiredItem(id("golden_gospel")).addRequiredItem(id("holy_emblem"))
                .addRequiredItem(id("celestial_core"))
                .addBonusEffect("Attack & spell damage +15%").addBonusEffect("Max health +4")
                .addBonusEffect("Permanent Regeneration").hidden(false).build());

        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("isolation_oath")).displayName("Isolation Oath")
                .description("Darkness rewards those who embrace solitude.")
                .addRequiredItem(id("the_isolation")).addRequiredItem(id("shadow_fragment"))
                .addRequiredItem(id("darkness_core"))
                .addBonusEffect("Attack & spell damage +15%").addBonusEffect("Movement speed +20%")
                .hidden(false).build());

        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("twilight_accord")).displayName("Twilight Accord")
                .description("Perfect balance. Neither force dominates.")
                .addRequiredItem(id("duality_codex")).addRequiredItem(id("eclipse_fragment"))
                .addRequiredItem(id("origin_fragment"))
                .addBonusEffect("Attack & spell damage +10%").addBonusEffect("Armor +4")
                .hidden(false).build());

        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("warden_legacy")).displayName("Warden Legacy")
                .description("The ancient guardian's power lives on.")
                .addRequiredItem(id("warden_heart")).addRequiredItem(id("darkness_core"))
                .addBonusEffect("Armor +8").addBonusEffect("Armor toughness +4")
                .addBonusEffect("Knockback resistance +50%").hidden(false).build());

        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("dragon_ascension")).displayName("Dragon Ascension")
                .description("The last dragon's essence empowers you.")
                .addRequiredItem(id("dragon_essence")).addRequiredItem(id("ancient_memory"))
                .addBonusEffect("Attack & spell damage +8%").addBonusEffect("Max health +2")
                .hidden(false).build());

        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("solar_vanguard")).displayName("Solar Vanguard")
                .description("Sacred fire and steel answer a relentless vanguard.")
                .addRequiredItem(id("sunfire_emblem")).addRequiredItem(id("holy_crest"))
                .addRequiredItem(id("relic_of_sol"))
                .addBonusEffect("Attack & spell damage +12%").addBonusEffect("Armor +4")
                .addBonusEffect("Max health +2").hidden(false).build());

        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("stormborn")).displayName("Stormborn")
                .description("Conducted lightning accelerates every step and strike.")
                .addRequiredItem(id("lightning_orb")).addRequiredItem(id("relic_of_storms"))
                .addRequiredItem(id("relic_of_lightning"))
                .addBonusEffect("Attack & spell damage +10%").addBonusEffect("Movement speed +12%")
                .hidden(false).build());

        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("frostbound")).displayName("Frostbound")
                .description("Deep winter hardens armor against every advance.")
                .addRequiredItem(id("frost_crystal")).addRequiredItem(id("relic_of_frost"))
                .addRequiredItem(id("abyssal_talisman"))
                .addBonusEffect("Armor +6").addBonusEffect("Armor toughness +2")
                .addBonusEffect("Knockback resistance +25%").hidden(false).build());

        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("blood_pact")).displayName("Blood Pact")
                .description("Crimson vows trade restraint for lethal vitality.")
                .addRequiredItem(id("void_heart")).addRequiredItem(id("relic_of_blood"))
                .addRequiredItem(id("dark_amulet"))
                .addBonusEffect("Attack & spell damage +12%").addBonusEffect("Max health +4")
                .hidden(false).build());

        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("chrono_weaver")).displayName("Chrono Weaver")
                .description("Fractured seconds bend motion around the wielder.")
                .addRequiredItem(id("chrono_pendant")).addRequiredItem(id("relic_of_time"))
                .addRequiredItem(id("phantom_mirror"))
                .addBonusEffect("Attack & spell damage +10%").addBonusEffect("Movement speed +10%")
                .hidden(false).build());

        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("sovereigns_echo")).displayName("Sovereign's Echo")
                .description("The resonance of the Fallen Sovereign endures through you.")
                .addRequiredItem(id("sovereign_resonance_relic")).addRequiredItem(id("darkness_core"))
                .addRequiredItem(id("warden_heart"))
                .addBonusEffect("Attack & spell damage +15%").addBonusEffect("Armor +6")
                .addBonusEffect("Max health +6").addBonusEffect("Knockback resistance +40%")
                .hidden(false).build());

        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("equilibrium_triad")).displayName("Equilibrium Triad")
                .description("Crown, harmony, and treaty held in effortless balance.")
                .addRequiredItem(id("equinox_crown")).addRequiredItem(id("relic_of_harmony"))
                .addRequiredItem(id("concord_seal"))
                .addBonusEffect("Attack & spell damage +12%").addBonusEffect("Armor +4")
                .addBonusEffect("Max health +4").hidden(false).build());

        // Dynamic Elemental Pair Resonances (equipped [G] & [H] Charm/Sigil/Ritual slots).
        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(ATTUNED_FOCUS).displayName("Attuned Focus")
                .description("Two focuses bound to the same element sharpen every cast.")
                .addBonusEffect("Skill power +10%").addBonusEffect("Mana cost -10%")
                .dynamic(true).hidden(false).build());

        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(CATALYST_FLOW).displayName("Catalyst Flow")
                .description("Two complementary elements feed a brisk casting rhythm.")
                .addBonusEffect("Reaction trigger grants brief mana regeneration boost")
                .dynamic(true).hidden(false).build());

        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(EQUILIBRIUM_CONDUIT).displayName("Equilibrium Conduit")
                .description("Light and Darkness held side by side return strength when Eclipse breaks.")
                .addBonusEffect("Eclipse trigger restores a small heal and 12 mana")
                .dynamic(true).hidden(false).build());
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(Duality.MOD_ID, path);
    }
}
