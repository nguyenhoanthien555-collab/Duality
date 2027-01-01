package com.ember.duality.worldmemory;

import com.ember.duality.Duality;
import com.ember.duality.codex.CodexCategory;
import com.ember.duality.codex.CodexDiscoveryState;
import com.ember.duality.codex.CodexKnowledgeHelper;
import com.ember.duality.codex.CodexMemoryData;
import com.ember.duality.enemymemory.EnemyMemoryData;
import com.ember.duality.enemymemory.EnemyMemoryEntry;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.network.S2CSyncWorldMemoryPacket;
import com.ember.duality.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative event handler connecting gameplay events to World Memory, Enemy Memory, and Living Codex.
 * Handles all Chronicle milestone triggers: deaths, bosses, dimensions, relics, artifacts, and alignments.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class LivingWorldGameplayHandler {

    private static final Map<UUID, Long> LAST_NOTIFICATION_TIME = new ConcurrentHashMap<>();
    private static final long NOTIFICATION_COOLDOWN_MS = 800;

    private LivingWorldGameplayHandler() {}

    @SubscribeEvent
    public static void onEntityDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim == null || victim.level().isClientSide()) return;
        if (!(victim.level() instanceof ServerLevel serverLevel)) return;

        long gameTime = serverLevel.getGameTime();

        // 1. Player First Death Milestone
        if (victim instanceof ServerPlayer player) {
            WorldMemoryData worldMemory = WorldMemoryData.get(serverLevel);
            if (!worldMemory.hasEventOccurred("first_player_death")) {
                worldMemory.recordEvent("first_player_death");
                worldMemory.addChronicleEntry("The First Death", "Fell in battle at tick " + gameTime + ".", gameTime);
                sendRateLimitedNotification(player, "NEW CHRONICLE ENTRY", "The First Death", 0xFF2222);
            }
            return;
        }

        // Ignore non-hostile entities (ArmorStands, passive animals)
        boolean isHostile = victim instanceof Enemy || victim.getType().getCategory() == MobCategory.MONSTER;
        if (!isHostile) return;

        ResourceLocation mobIdRl = ForgeRegistries.ENTITY_TYPES.getKey(victim.getType());
        if (mobIdRl == null) return;
        String mobId = mobIdRl.toString();

        float maxHealth = victim.getMaxHealth();

        boolean isBoss = victim instanceof EnderDragon || victim instanceof WitherBoss
                || victim instanceof ElderGuardian || victim instanceof Warden
                || maxHealth >= 200.0f;
        ResourceLocation cat = isBoss ? com.ember.duality.codex.CodexCategory.BOSSES : com.ember.duality.codex.CodexCategory.BESTIARY;

        // Dynamic auto-registration into CodexRegistry for all vanilla & modded hostile mobs
        if (!com.ember.duality.codex.CodexRegistry.isRegistered(mobId)) {
            com.ember.duality.codex.CodexRegistry.register(
                    com.ember.duality.codex.CodexRegistry.Definition.builder()
                            .entryId(mobId)
                            .category(cat)
                            .titleKey(victim.getDisplayName().getString())
                            .build()
            );
        }

        // Resolve Attacking ServerPlayer (melee, projectile, magic, explosion, pets, kill credit)
        ServerPlayer attackerPlayer = resolveAttacker(event, victim);

        // 2. Update Enemy Memory
        EnemyMemoryData enemyMemory = EnemyMemoryData.get(serverLevel);
        enemyMemory.recordKill(mobId, gameTime, maxHealth);
        EnemyMemoryEntry entry = enemyMemory.getEntry(mobId);
        int kills = entry != null ? entry.getTimesKilled() : 1;

        // 3. Codex Auto Discovery Progression
        CodexMemoryData codexMemory = CodexMemoryData.get(serverLevel);
        CodexDiscoveryState oldState = codexMemory.getEntryState(mobId);
        CodexDiscoveryState newState = CodexKnowledgeHelper.getStateFromKills(kills);

        if (newState != oldState && newState.ordinal() > oldState.ordinal()) {
            codexMemory.updateEntryState(mobId, cat, newState, gameTime);
            if (newState == CodexDiscoveryState.DISCOVERED) {
                sendRateLimitedNotification(attackerPlayer, "NEW CREATURE DISCOVERED", victim.getDisplayName().getString(), 0x33FFDD);
            } else if (newState == CodexDiscoveryState.UNDERSTOOD) {
                sendRateLimitedNotification(attackerPlayer, "CREATURE RESEARCH I", victim.getDisplayName().getString() + " (10 Kills)", 0x00FF88);
            } else if (newState == CodexDiscoveryState.MASTERED) {
                sendRateLimitedNotification(attackerPlayer, "CREATURE RESEARCH II", victim.getDisplayName().getString() + " (50 Kills)", 0x00CCFF);
            } else if (newState == CodexDiscoveryState.LEGENDARY) {
                sendRateLimitedNotification(attackerPlayer, "CREATURE FULLY STUDIED", victim.getDisplayName().getString() + " (200 Kills)", 0xFFD700);
            }
        }

        // Priority 7: Elite Rewards & Chronicle Tracking
        //
        // Player-kill gated, the same way MobRarityLoot gates rarity loot: without this, an elite that
        // drowned, fell, walked into a cactus or lost a mob-on-mob fight still paid out 3 Experience
        // Bottles and rolled the material table, so any mob farm that could kill elites minted artifact
        // cores with no fight involved. It also wrote the "Elite Slayer" chronicle entry — "Slew your
        // first Elite mob in combat" — for a death no player took part in, spending a once-per-world
        // milestone on a drowning.
        if (attackerPlayer != null && com.ember.duality.elite.EliteManager.isElite(victim)) {
            WorldMemoryData worldMemory = WorldMemoryData.get(serverLevel);
            if (!worldMemory.hasEventOccurred("first_elite_kill")) {
                worldMemory.recordEvent("first_elite_kill");
                worldMemory.addChronicleEntry("Elite Slayer", "Slew your first Elite mob in combat.", gameTime);
                sendRateLimitedNotification(attackerPlayer, "NEW CHRONICLE ENTRY", "Elite Slayer", 0xFF6600);
            }

            // Elite Drops: EXP + Materials + Fragment Chances
            victim.spawnAtLocation(new ItemStack(net.minecraft.world.item.Items.EXPERIENCE_BOTTLE, 3));
            float roll = serverLevel.getRandom().nextFloat();
            if (roll < 0.30f) {
                victim.spawnAtLocation(ModItems.SOLAR_ESSENCE.get());
            } else if (roll < 0.50f) {
                victim.spawnAtLocation(ModItems.PRISMATIC_GEM.get());
            } else if (roll < 0.65f) {
                victim.spawnAtLocation(ModItems.ARTIFACT_CORE.get());
            } else if (roll < 0.80f) {
                victim.spawnAtLocation(ModItems.RELIC_FRAGMENT.get());
            }

            com.ember.duality.elite.EliteProfile profile = com.ember.duality.elite.EliteManager.getProfile(victim);
            if (profile != null && profile.getThreatTier() == com.ember.duality.threat.ThreatTier.LEGENDARY) {
                if (serverLevel.getRandom().nextFloat() < 0.15f) {
                    victim.spawnAtLocation(ModItems.SUNFIRE_EMBLEM.get());
                }
            }
        }

        // Real-time memory sync to attacker
        if (attackerPlayer != null) {
            CompoundTag syncTag = new CompoundTag();
            syncTag.put("WorldMemory", WorldMemoryData.get(serverLevel).save(new CompoundTag()));
            syncTag.put("EnemyMemory", enemyMemory.save(new CompoundTag()));
            syncTag.put("CodexMemory", codexMemory.save(new CompoundTag()));
            ModNetwork.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> attackerPlayer), new S2CSyncWorldMemoryPacket(syncTag));
        }

        // Priority 1: Dynamic Elite Evolution — check if an elite mob made a kill
        if (event.getSource() != null && event.getSource().getEntity() instanceof LivingEntity killerMob && com.ember.duality.elite.EliteManager.isElite(killerMob)) {
            int eliteKills = killerMob.getPersistentData().getInt("duality_elite_kills") + 1;
            killerMob.getPersistentData().putInt("duality_elite_kills", eliteKills);
            if (eliteKills >= 3 && !killerMob.getPersistentData().getBoolean("duality_elite_legend")) {
                killerMob.getPersistentData().putBoolean("duality_elite_legend", true);
                killerMob.setCustomName(net.minecraft.network.chat.Component.literal("§c§lLiving Legend §f" + killerMob.getName().getString()));
                WorldMemoryData.get(serverLevel).addChronicleEntry("A Living Legend Rises", killerMob.getName().getString() + " evolved into a Living Legend after slayings.", gameTime);
                if (attackerPlayer != null) {
                    sendRateLimitedNotification(attackerPlayer, "ELITE EVOLVED", killerMob.getName().getString() + " is now a Living Legend!", 0xFF0000);
                }
            }
        }

        // 4. Boss Victory Check & Priority 4: Dynamic Boss Rewards
        if (isBoss) {
            WorldMemoryData worldMemory = WorldMemoryData.get(serverLevel);
            codexMemory.updateEntryState(mobId, CodexCategory.BOSSES, kills >= 10 ? CodexDiscoveryState.LEGENDARY : CodexDiscoveryState.MASTERED, gameTime);
            if (!worldMemory.isBossDefeated(mobId)) {
                worldMemory.markBossDefeated(mobId);
                worldMemory.addChronicleEntry("Slayer of " + victim.getDisplayName().getString(), "Defeated " + victim.getDisplayName().getString() + " for the first time.", gameTime);
                sendRateLimitedNotification(attackerPlayer, "LEGENDARY VICTORY", victim.getDisplayName().getString() + " Vanquished", 0xFFD700);
            } else {
                // Repeat boss kills: reward celestial ingots and radiant crystals.
                //
                // This was "else if (kills >= 2 && kills <= 9)" followed by an exclusive
                // "else if (kills == 10)". Two things fell out of that chain: the 10th kill traded its
                // materials for the milestone, and every kill from the 11th on matched no branch at all
                // and paid nothing. A boss the player had mastered became the one boss not worth
                // fighting, and the only two elite-exclusive materials with no other renewable source
                // (Celestial Ingot, Radiant Crystal) stopped renewing.
                //
                // The kills >= 2 guard stays because the two records are independent saved data:
                // isBossDefeated lives in WorldMemoryData and the count in EnemyMemoryData, so a world
                // where one was reset without the other must not pay a first kill twice.
                if (kills >= 2) {
                    victim.spawnAtLocation(ModItems.CELESTIAL_INGOT.get(), 2);
                    victim.spawnAtLocation(ModItems.RADIANT_CRYSTAL.get(), 1);
                }

                if (kills == 10) {
                    worldMemory.addChronicleEntry("Master Slayer: " + victim.getDisplayName().getString(), "Vanquished " + victim.getDisplayName().getString() + " 10 times!", gameTime);
                    sendRateLimitedNotification(attackerPlayer, "MASTER SLAYER", victim.getDisplayName().getString() + " Mastered (10 Kills)", 0xFF00FF);
                }
            }

            // The Withered Heart / Dragon Soul / Echo Core drops used to be repeated here. BossManager is
            // the semantic owner of boss reward loot and drops all three on the same LivingDeathEvent, so
            // every Wither, Ender Dragon and Warden yielded two of its material instead of one. This
            // handler owns world memory and repeat-kill rewards; the unique drop is not its call to make.
        }
    }

    @SubscribeEvent
    public static void onEliteCombatAbility(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide()) return;

        // 1. Elite Attacker Abilities
        if (event.getSource() != null && event.getSource().getEntity() instanceof LivingEntity attacker && com.ember.duality.elite.EliteManager.isElite(attacker)) {
            com.ember.duality.elite.EliteProfile profile = com.ember.duality.elite.EliteManager.getProfile(attacker);
            if (profile != null) {
                String id = profile.getEliteId().getPath();
                LivingEntity target = event.getEntity();

                if (id.contains("infernal")) {
                    target.setSecondsOnFire(4);
                } else if (id.contains("frozen")) {
                    target.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 80, 1, false, false));
                } else if (id.contains("storm")) {
                    if (com.ember.duality.elite.EliteManager.isAbilityReady(attacker, "storm_lightning", 220)) {
                        com.ember.duality.elite.EliteManager.useAbility(attacker, "storm_lightning", 220);
                        if (target.level() instanceof ServerLevel sl) {
                            net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.spawn(sl, target.blockPosition(), net.minecraft.world.entity.MobSpawnType.TRIGGERED);
                        }
                    }
                } else if (id.contains("spider")) {
                    // "ancient_spider" was tested first and is itself matched by "spider", so the extra
                    // operand could never decide the branch.
                    target.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 60, 2, false, false));
                }
            }
        }

        // 2. Elite Defender Abilities
        if (com.ember.duality.elite.EliteManager.isElite(event.getEntity())) {
            LivingEntity defender = event.getEntity();
            com.ember.duality.elite.EliteProfile profile = com.ember.duality.elite.EliteManager.getProfile(defender);
            if (profile != null) {
                String id = profile.getEliteId().getPath();
                if (id.contains("guardian")) {
                    if (com.ember.duality.elite.EliteManager.isAbilityReady(defender, "guardian_ward", 240)) {
                        com.ember.duality.elite.EliteManager.useAbility(defender, "guardian_ward", 240);
                        defender.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 80, 1, false, false));
                    }
                } else if (id.contains("void_enderman")) {
                    if (com.ember.duality.elite.EliteManager.isAbilityReady(defender, "void_blink", 200)) {
                        double bx = defender.getX() + (defender.getRandom().nextDouble() - 0.5) * 8.0;
                        double by = defender.getY();
                        double bz = defender.getZ() + (defender.getRandom().nextDouble() - 0.5) * 8.0;
                        // randomTeleport, not teleportTo: the raw move does no collision or support check,
                        // so a blink rolled into a hillside or out over a ravine put the mob inside stone
                        // (taking IN_WALL damage) or dropped it. This is the same call vanilla Endermen and
                        // chorus fruit use — it walks down to a supporting block and refuses a blocked
                        // destination. Particles stay authored below rather than broadcast by the call, and
                        // the cooldown is only spent when the blink actually happened, so a refusal retries
                        // on the next hit instead of granting free immunity.
                        if (defender.randomTeleport(bx, by, bz, false)) {
                            com.ember.duality.elite.EliteManager.useAbility(defender, "void_blink", 200);
                            if (defender.level() instanceof ServerLevel sl) {
                                sl.sendParticles(ParticleTypes.PORTAL, defender.getX(), defender.getY() + 1.0, defender.getZ(), 20, 0.5, 0.5, 0.5, 0.1);
                            }
                        }
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onBossEncounter(com.ember.duality.boss.BossEvents.BossEncounterStarted event) {
        com.ember.duality.boss.BossContext ctx = event.getContext();
        if (ctx == null) return;

        ServerLevel level = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer() != null ?
                net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer().overworld() : null;
        if (level == null || level.isClientSide()) return;

        String bossName = ctx.getProfile() != null ? ctx.getProfile().getDisplayName() : "Ancient Boss";
        long gameTime = level.getGameTime();

        WorldMemoryData worldMemory = WorldMemoryData.get(level);
        if (!worldMemory.hasEventOccurred("boss_intro_" + ctx.getBossUuid())) {
            worldMemory.recordEvent("boss_intro_" + ctx.getBossUuid());
            worldMemory.addChronicleEntry("Encountered " + bossName, "Faced " + bossName + " in battle.", gameTime);

            for (ServerPlayer player : level.players()) {
                if (ctx.getPosition() != null && player.blockPosition().closerThan(ctx.getPosition(), 128.0)) {
                    player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§c§l[BOSS ENCOUNTER] " + bossName + " has awakened!"));
                    ModNetwork.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player),
                            new com.ember.duality.network.S2CDiscoveryNotificationPacket("BOSS AWAKENED", bossName, 0xFF0000));
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            net.minecraft.sounds.SoundEvents.ENDER_DRAGON_GROWL, net.minecraft.sounds.SoundSource.HOSTILE, 1.0f, 0.8f);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        WorldMemoryData worldMemory = WorldMemoryData.get(level);

        String dimId = event.getTo().location().toString();
        long gameTime = level.getGameTime();

        if (dimId.contains("the_nether")) {
            if (!worldMemory.hasEventOccurred("first_nether_visit")) {
                worldMemory.recordEvent("first_nether_visit");
                worldMemory.addChronicleEntry("The First Steps Into Darkness", "Entered the Nether realm.", gameTime);
                sendRateLimitedNotification(player, "NEW CHRONICLE ENTRY", "The First Steps Into Darkness", 0xFF6600);
            }
        } else if (dimId.contains("the_end")) {
            if (!worldMemory.hasEventOccurred("first_end_visit")) {
                worldMemory.recordEvent("first_end_visit");
                worldMemory.addChronicleEntry("Realm of the End", "Traversed into the End void.", gameTime);
                sendRateLimitedNotification(player, "NEW CHRONICLE ENTRY", "Realm of the End", 0xAA00FF);
            }
        }

        // Priority 5: Capability & HUD Sync on Dimension Change
        player.getCapability(com.ember.duality.capability.DualityCapability.PLAYER_DUALITY_DATA).ifPresent(data -> {
            ModNetwork.syncDualityData(player);
            ModNetwork.syncState(player, data);
            ModNetwork.syncBalance(player, data, false);
        });

        CompoundTag syncTag = new CompoundTag();
        syncTag.put("WorldMemory", worldMemory.save(new CompoundTag()));
        syncTag.put("EnemyMemory", EnemyMemoryData.get(level).save(new CompoundTag()));
        syncTag.put("CodexMemory", CodexMemoryData.get(level).save(new CompoundTag()));
        ModNetwork.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player), new S2CSyncWorldMemoryPacket(syncTag));
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) return;
        if (event.player.tickCount % 40 != 0) return; // Check every 2s
        if (!(event.player instanceof ServerPlayer player)) return;

        ServerLevel level = player.serverLevel();
        WorldMemoryData worldMemory = WorldMemoryData.get(level);
        net.minecraft.core.BlockPos pos = player.blockPosition();

        int step = (player.tickCount / 40) % 7;
        switch (step) {
            case 0 -> checkStructure(player, level, worldMemory, pos, net.minecraft.world.level.levelgen.structure.BuiltinStructures.ANCIENT_CITY, "ancient_city", "Ancient City");
            case 1 -> checkStructure(player, level, worldMemory, pos, net.minecraft.world.level.levelgen.structure.BuiltinStructures.STRONGHOLD, "stronghold", "Stronghold");
            case 2 -> checkStructure(player, level, worldMemory, pos, net.minecraft.world.level.levelgen.structure.BuiltinStructures.WOODLAND_MANSION, "mansion", "Woodland Mansion");
            case 3 -> checkStructure(player, level, worldMemory, pos, net.minecraft.world.level.levelgen.structure.BuiltinStructures.OCEAN_MONUMENT, "monument", "Ocean Monument");
            case 4 -> checkStructure(player, level, worldMemory, pos, net.minecraft.world.level.levelgen.structure.BuiltinStructures.BASTION_REMNANT, "bastion", "Bastion Remnant");
            case 5 -> checkStructure(player, level, worldMemory, pos, net.minecraft.world.level.levelgen.structure.BuiltinStructures.END_CITY, "end_city", "End City");
            case 6 -> checkStructure(player, level, worldMemory, pos, com.ember.duality.worldgen.ModStructures.WARDEN_DEPTHS_KEY, "warden_depths", "Warden Depths");
        }
    }

    private static void checkStructure(ServerPlayer player, ServerLevel level, WorldMemoryData worldMemory,
                                       net.minecraft.core.BlockPos pos, net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.structure.Structure> key,
                                       String structId, String title) {
        if (!worldMemory.hasEventOccurred("discovered_" + structId)) {
            if (level.structureManager().getStructureWithPieceAt(pos, key).isValid()) {
                worldMemory.recordEvent("discovered_" + structId);
                worldMemory.addChronicleEntry("Discovered " + title, "Stepped foot into " + title + ".", level.getGameTime());
                CodexMemoryData.get(level).completeEntry("location_" + structId, CodexCategory.LOCATIONS);
                sendRateLimitedNotification(player, "STRUCTURE DISCOVERED", title, 0x00FF88);
            }
        }
    }

    @SubscribeEvent
    public static void onItemPickup(PlayerEvent.ItemPickupEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ServerLevel level = player.serverLevel();
        ItemStack stack = event.getStack();
        if (stack.isEmpty()) return;

        WorldMemoryData worldMemory = WorldMemoryData.get(level);
        long gameTime = level.getGameTime();
        var itemKeyRl = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemKeyRl == null) return;
        String itemKey = itemKeyRl.toString();

        if (stack.getItem() instanceof com.ember.duality.item.RelicItem) {
            if (!worldMemory.isRelicObtained(itemKey)) {
                worldMemory.markRelicObtained(itemKey);
                worldMemory.addChronicleEntry("Relic Discovered", "Claimed " + stack.getHoverName().getString() + ".", gameTime);
                CodexMemoryData.get(level).completeEntry(itemKey, CodexCategory.RELICS);
                sendRateLimitedNotification(player, "RELIC DISCOVERED", stack.getHoverName().getString(), 0xFFD700);
            }
        } else if (stack.getItem() instanceof com.ember.duality.item.ArtifactItem) {
            if (!worldMemory.hasEventOccurred("artifact_" + itemKey)) {
                worldMemory.recordEvent("artifact_" + itemKey);
                worldMemory.addChronicleEntry("Artifact Discovered", "Acquired " + stack.getHoverName().getString() + ".", gameTime);
                CodexMemoryData.get(level).completeEntry(itemKey, CodexCategory.ARTIFACTS);
                sendRateLimitedNotification(player, "ARTIFACT DISCOVERED", stack.getHoverName().getString(), 0x00FFCC);
            }
        } else if (stack.getItem() == ModItems.ECLIPSE_BLADE.get()) {
            if (!worldMemory.hasEventOccurred("first_eclipse_blade")) {
                worldMemory.recordEvent("first_eclipse_blade");
                worldMemory.addChronicleEntry("Blade of Eclipse Claimed", "Acquired the Eclipse Blade.", gameTime);
                CodexMemoryData.get(level).completeEntry("duality:eclipse_blade", CodexCategory.WEAPONS);
                sendRateLimitedNotification(player, "WORLD MEMORY UPDATED", "Blade of Eclipse Claimed", 0x00FFCC);
            }
        } else if (stack.getItem() == ModItems.AETHERNOX_BOW.get()) {
            if (!worldMemory.hasEventOccurred("first_aethernox_bow")) {
                worldMemory.recordEvent("first_aethernox_bow");
                worldMemory.addChronicleEntry("Aethernox Bow Acquired", "Wielded the Aethernox Bow.", gameTime);
                CodexMemoryData.get(level).completeEntry("duality:aethernox_bow", CodexCategory.WEAPONS);
                sendRateLimitedNotification(player, "WORLD MEMORY UPDATED", "Aethernox Bow Acquired", 0xFF9900);
            }
        }
    }

    /**
     * Drop the notification rate-limit timestamp for a departing player.
     *
     * <p>Sprint 36: {@link #LAST_NOTIFICATION_TIME} is static and keyed by player UUID, and nothing
     * ever removed from it. On a long-running server it accumulated one permanent entry per player
     * who had ever received a notification. The entry is pure rate-limit bookkeeping with no value
     * across a session — a returning player should not be silenced by a timestamp from their last
     * login — so releasing it on logout is both the leak fix and the correct behaviour.
     */
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_NOTIFICATION_TIME.remove(event.getEntity().getUUID());
    }

    /**
     * Clear all rate-limit state on server stop.
     *
     * <p>The map is static, so it outlives the server. Without this, entries survive into the next
     * world loaded in the same process — the singleplayer "quit to title, load another world" path.
     */
    @SubscribeEvent
    public static void onServerStop(net.minecraftforge.event.server.ServerStoppedEvent event) {
        LAST_NOTIFICATION_TIME.clear();
    }

    private static ServerPlayer resolveAttacker(LivingDeathEvent event, LivingEntity victim) {
        if (event.getSource() != null) {
            if (event.getSource().getEntity() instanceof ServerPlayer sp) return sp;
            if (event.getSource().getDirectEntity() instanceof ServerPlayer sp) return sp;
            if (event.getSource().getDirectEntity() instanceof OwnableEntity ownable && ownable.getOwner() instanceof ServerPlayer sp) return sp;
        }
        if (victim.getKillCredit() instanceof ServerPlayer sp) return sp;
        if (victim.getLastHurtByMob() instanceof ServerPlayer sp) return sp;
        return null;
    }

    private static void sendRateLimitedNotification(ServerPlayer player, String title, String subtitle, int color) {
        if (player == null) return;
        long now = System.currentTimeMillis();
        Long lastTime = LAST_NOTIFICATION_TIME.get(player.getUUID());
        if (lastTime != null && (now - lastTime) < NOTIFICATION_COOLDOWN_MS) {
            return;
        }
        LAST_NOTIFICATION_TIME.put(player.getUUID(), now);
        ModNetwork.sendNotification(player, title, subtitle, color);
    }
}
