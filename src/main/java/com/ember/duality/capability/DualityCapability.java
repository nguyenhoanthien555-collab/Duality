package com.ember.duality.capability;

import com.ember.duality.Duality;
import com.ember.duality.item.CombatState;
import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.state.DualityState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class DualityCapability {

    public static final Capability<PlayerDualityData> PLAYER_DUALITY_DATA =
            CapabilityManager.get(new CapabilityToken<>() {});

    public static final ResourceLocation KEY = new ResourceLocation(Duality.MOD_ID, "player_duality_data");

    // Smite per-target tracking: attacker UUID -> (target UUID -> hits)
    private static final Map<UUID, Map<UUID, Integer>> SMITE_HITS = new WeakHashMap<>();
    private static final Map<UUID, Long> SMITE_LAST_TRIGGER = new WeakHashMap<>();

    // Mark tracking: attacker UUID -> (target UUID -> mark count)
    private static final Map<UUID, Map<UUID, Integer>> CORRUPTION_MARKS = new WeakHashMap<>();

    private static final UUID SPEED_MOD_ID = UUID.fromString("c5d7668f-1a2b-4e3c-8d9e-0f1a2b3c4d5e");
    private static final UUID DAMAGE_MOD_ID = UUID.fromString("d6e8779f-2b3c-5f4d-9e0f-1a2b3c4d5e6f");
    private static final UUID HOLY_DAMAGE_MOD_ID = UUID.fromString("a7f9880f-3c4d-4e5a-9b1c-2d3e4f5a6b7c");
    private static final UUID DARK_FRAGILITY_MOD_ID = UUID.fromString("e1a2b3c4-5001-4000-8000-000000000010");
    private static final double BASE_SPEED_BOOST = 0.20;  // 20% speed always
    private static final double DARK_SPEED_BOOST = 0.10;  // +10% extra in darkness = 30% total
    private static final double BASE_DMG_BOOST = 0.10;    // 10% base damage, before any dark items
    private static final double DMG_BOOST_PER_DARK_ITEM = 0.06;  // +6% ceiling per dark item
    private static final int DIVINE_REGEN_DURATION = 80;
    private static final int DIVINE_REGEN_REFRESH_THRESHOLD = 40;

    @SubscribeEvent
    public static void attachToPlayer(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            event.addCapability(KEY, new PlayerDualityDataProvider());
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        event.player.getCapability(PLAYER_DUALITY_DATA).ifPresent(data -> {
            // The guide book is granted by onPlayerLogin and nowhere else. It used to be granted here as
            // well, on the first tick after joining, and the two sites kept two independent "already
            // given" records -- this one the capability flag, the other a WorldMemoryData key -- so
            // neither could see that the other had already handed one over and a new player received two
            // copies. This is also a per-player, every-tick handler, which is the wrong place to test a
            // once-per-life condition.

            if (!data.hasRelicEquipped() || data.getActiveState() == null) {
                if (event.player instanceof ServerPlayer sp) {
                    clearStateModifiers(sp, data);
                }
                return;
            }

            DualityState state = data.getActiveState();

            long now = event.player.level().getGameTime();

            // === Corruption management (scales with equipped Light/Dark items) ===
            int[] counts = com.ember.duality.alignment.AlignmentManager.getItemCounts(
                    event.player.getUUID());
            int lightItems = counts[0];
            int darkItems = counts[1];

            if (state == DualityState.HOLY && data.getSoulCorruption() > 0 && event.player.tickCount % 40 == 0) {
                // Light items speed up corruption cleansing
                data.setSoulCorruption(data.getSoulCorruption() - (1 + lightItems));
            }

            // === Holy Passives (LOW RISK / HIGH SUSTAIN) ===
            if (state == DualityState.HOLY && event.player instanceof ServerPlayer sp) {
                // Sacred Ground: stand still
                double dx = event.player.getX() - event.player.xOld;
                double dz = event.player.getZ() - event.player.zOld;
                if (Math.abs(dx) < 0.1 && Math.abs(dz) < 0.1) {
                    data.setStandStillTicks(data.getStandStillTicks() + 1);
                } else {
                    data.setStandStillTicks(0);
                }

                if (data.getStandStillTicks() == 40) {
                    // Sacred Ground activated — divine bell + beacon
                    sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                            SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.2F, 2.0F);
                    sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                            SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.6F, 2.0F);
                    spawnParticleCircle(sp, ParticleTypes.END_ROD, 2.5, 30);
                    spawnParticleCircle(sp, ParticleTypes.INSTANT_EFFECT, 1.5, 15);
                }
                if (data.getStandStillTicks() >= 40 && event.player.tickCount % 20 == 0) {
                    // Heal self — scales with Light items
                    sp.heal(1f + lightItems * 0.5f);
                    // Heal allies
                    AABB area = sp.getBoundingBox().inflate(3.5 + lightItems);
                    for (LivingEntity ally : sp.level().getEntitiesOfClass(LivingEntity.class, area,
                            e -> e instanceof Player && e != sp && e.isAlive())) {
                        ally.heal(1f);
                        sp.serverLevel().sendParticles(ParticleTypes.HEART,
                                ally.getX(), ally.getY() + 2.0, ally.getZ(), 1, 0.2, 0.1, 0.2, 0);
                    }
                    // Ground particles
                    for (int i = 0; i < 8; i++) {
                        double ax = sp.getX() + (sp.getRandom().nextDouble() - 0.5) * 6;
                        double az = sp.getZ() + (sp.getRandom().nextDouble() - 0.5) * 6;
                        sp.serverLevel().sendParticles(ParticleTypes.END_ROD, ax, sp.getY() + 0.05, az, 1, 0, 0, 0, 0);
                    }
                }

                // Divine Presence: self + allies nearby get Regen (checked once per second, 4s duration so it never flickers)
                if (sp.tickCount % 20 == 0) {
                    refreshDivinePresenceRegen(sp);
                }

                // Apply Holy modifiers and clear Unholy ones (distinct UUIDs so cleanup never strips Holy power)
                removeUnholyModifiers(sp, data);
                applyHolyModifiers(sp, lightItems);
            }

            // === Unholy Passives (GLASS CANNON — high damage, low defense) ===
            if (state == DualityState.UNHOLY && event.player instanceof ServerPlayer sp) {

                // Corruption builds during combat, decays outside
                boolean inCombat = (now - data.getLastCombatTime()) < 100 || (now - data.getLastDamageTime()) < 100;
                if (inCombat && event.player.tickCount % 60 == 0) {
                    data.addSoulCorruption(3 + darkItems); // faster with more dark items
                } else if (!inCombat && data.getSoulCorruption() > 0 && event.player.tickCount % 40 == 0) {
                    data.setSoulCorruption(data.getSoulCorruption() - 1); // slow decay outside combat
                }

                // Apply Unholy modifiers and clear Holy ones
                removeModifier(sp, Attributes.ATTACK_DAMAGE, HOLY_DAMAGE_MOD_ID);
                applyUnholyModifiers(sp, data, darkItems);

                // LIFE STEAL: at 50+ corruption, attacks heal you
                data.setLifeStealEnabled(data.getSoulCorruption() >= 50);

                // CORRUPTION BURST: at 100 corruption, store burst charge
                if (data.getSoulCorruption() >= 100) {
                    data.setBurstReady(true);
                }

                // Soul Sand Trail — capped delta check to prevent pause/teleport particle explosion
                double mdx = Math.abs(event.player.getX() - event.player.xOld);
                double mdz = Math.abs(event.player.getZ() - event.player.zOld);
                if ((mdx > 0.03 && mdx < 1.5) || (mdz > 0.03 && mdz < 1.5)) {
                    sp.serverLevel().sendParticles(ParticleTypes.SOUL,
                            sp.getX(), sp.getY() + 0.05, sp.getZ(),
                            1, 0.4, 0.03, 0.4, 0);
                }

                // Corruption aura at high corruption — reduced
                if (data.getSoulCorruption() >= 50 && event.player.tickCount % 15 == 0) {
                    sp.serverLevel().sendParticles(ParticleTypes.DRAGON_BREATH,
                            sp.getX() + (sp.getRandom().nextDouble()-0.5)*1.5,
                            sp.getY() + sp.getRandom().nextDouble()*2.2,
                            sp.getZ() + (sp.getRandom().nextDouble()-0.5)*1.5, 1, 0, 0, 0, 0);
                }

                // === CORRUPTION VISUAL STAGES (reduced particles) ===
                if (data.getSoulCorruption() >= 25 && event.player.tickCount % 60 == 0) {
                    sp.serverLevel().sendParticles(ParticleTypes.MYCELIUM,
                            sp.getX(), sp.getY() + 1.5, sp.getZ(), 1, 0.5, 0.5, 0.5, 0);
                }
                if (data.getSoulCorruption() >= 50 && event.player.tickCount % 40 == 0) {
                    sp.serverLevel().sendParticles(ParticleTypes.SOUL,
                            sp.getX(), sp.getY() + 1.0, sp.getZ(), 2, 0.8, 0.8, 0.8, 0.02);
                    if (event.player.tickCount % 120 == 0) {
                        sp.level().playSound(null, sp.blockPosition(), SoundEvents.SOUL_ESCAPE,
                                SoundSource.PLAYERS, 0.1f, 0.8f);
                    }
                }
                if (data.getSoulCorruption() >= 75 && event.player.tickCount % 20 == 0) {
                    sp.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                            sp.getX(), sp.getY() + 0.5 + sp.getRandom().nextDouble(), sp.getZ(),
                            1, 0.3, 0.3, 0.3, 0);
                    if (event.player.tickCount % 100 == 0) {
                        sp.level().playSound(null, sp.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE,
                                SoundSource.PLAYERS, 0.15f, 0.3f);
                    }
                }

                // Eclipse Presence (Unholy): 6-block aura slows nearby enemies when holding Eclipse Blade
                if ((sp.getMainHandItem().getItem() instanceof EclipseBladeItem || sp.getOffhandItem().getItem() instanceof EclipseBladeItem)
                        && sp.tickCount % 20 == 0) {
                    AABB auraArea = sp.getBoundingBox().inflate(6.0);
                    for (LivingEntity enemy : sp.level().getEntitiesOfClass(LivingEntity.class, auraArea,
                            e -> e.isAlive() && e != sp && !(e instanceof Player))) {
                        enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, true, false));
                    }
                    if (sp.tickCount % 40 == 0) {
                        spawnParticleCircleAtPlayer(sp, sp.position(), ParticleTypes.SOUL_FIRE_FLAME, 6.0, 6);
                    }
                }

                data.setStandStillTicks(0);
            }

            // Periodic sync
            if (event.player instanceof ServerPlayer sp && event.player.tickCount % 40 == 0) {
                ModNetwork.syncState(sp, data);
            }
        });
    }

    /** Re-entrancy guard so relic Smite/Corruption burst damage never retriggers onPlayerAttack. */
    private static final ThreadLocal<Boolean> IN_RELIC_BURST = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void onPlayerAttack(LivingHurtEvent event) {
        if (event.isCanceled()) return;
        if (Boolean.TRUE.equals(IN_RELIC_BURST.get())) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        LivingEntity target = event.getEntity();

        // Always track combat activity regardless of whether The Call of God is equipped.
        CombatState.markCombat(player);

        player.getCapability(PLAYER_DUALITY_DATA).ifPresent(data -> {
            data.setLastCombatTime(player.level().getGameTime());
            if (!data.hasRelicEquipped() || data.getActiveState() == null) {
                clearStateModifiers(player, data);
                return;
            }

            DualityState state = data.getActiveState();

            ServerLevel sLevel = player.serverLevel();

            if (state == DualityState.HOLY) {
                // Divine Smite: 3 hits on SAME target → light burst under the mob's feet
                long now = player.level().getGameTime();
                boolean smiteOnCooldown = false;
                Long lastSmite = SMITE_LAST_TRIGGER.get(player.getUUID());
                if (lastSmite != null && (now - lastSmite) < 10) smiteOnCooldown = true;

                UUID targetId = target.getUUID();
                Map<UUID, Integer> hitMap = SMITE_HITS.computeIfAbsent(player.getUUID(), k -> new HashMap<>());
                int hits = hitMap.getOrDefault(targetId, 0) + 1;
                hitMap.put(targetId, hits);
                data.setHolyHitCount(hits % 3);

                if (hits >= 3 && !smiteOnCooldown) {
                    hitMap.remove(targetId);
                    SMITE_LAST_TRIGGER.put(player.getUUID(), now);
                    data.setHolyHitCount(0);

                    // Smite burst — audible chime + crisp golden ring detonation directly under the mob's feet
                    sLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                            SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.0F, 1.9F);
                    sLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                            SoundEvents.CONDUIT_ACTIVATE, SoundSource.PLAYERS, 0.7F, 1.6F);
                    sLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.65F, 2.2F);

                    double footY = target.getY() + 0.12;
                    for (int i = 0; i < 14; i++) {
                        double a = Math.PI * 2.0 * i / 14.0;
                        double r = 1.35;
                        sLevel.sendParticles(ParticleTypes.END_ROD,
                                target.getX() + Math.cos(a) * r, footY, target.getZ() + Math.sin(a) * r,
                                1, 0.03, 0.10, 0.03, 0.04);
                    }
                    for (int i = 0; i < 6; i++) {
                        double a = Math.PI * 2.0 * i / 6.0;
                        double r = 0.55;
                        sLevel.sendParticles(ParticleTypes.FIREWORK,
                                target.getX() + Math.cos(a) * r, footY + 0.08, target.getZ() + Math.sin(a) * r,
                                1, 0.02, 0.18, 0.02, 0.05);
                    }
                    sLevel.sendParticles(ParticleTypes.INSTANT_EFFECT,
                            target.getX(), footY + 0.15, target.getZ(),
                            8, 0.45, 0.12, 0.45, 0.04);

                    float dmg = target.isInvertedHealAndHarm() ? 10f : 4f;
                    IN_RELIC_BURST.set(Boolean.TRUE);
                    try {
                        com.ember.duality.item.DualityDamageTypes.through(
                                target, player.level().damageSources().indirectMagic(null, player), dmg);
                    } finally {
                        IN_RELIC_BURST.remove();
                    }

                    ModNetwork.syncState(player, data);
                } else {
                    // Subtle golden stack progress pips under the mob's feet on hit 1 & hit 2
                    int pips = hits % 3;
                    for (int i = 0; i < pips; i++) {
                        double a = Math.PI * 2.0 * i / 3.0 + now * 0.12;
                        sLevel.sendParticles(ParticleTypes.END_ROD,
                                target.getX() + Math.cos(a) * 0.65,
                                target.getY() + 0.14,
                                target.getZ() + Math.sin(a) * 0.65,
                                1, 0.0, 0.04, 0.0, 0.01);
                    }
                    ModNetwork.syncState(player, data);
                }
            }

            if (state == DualityState.UNHOLY) {
                // Corruption Mark: 15% per hit
                if (player.getRandom().nextFloat() < 0.15f) {
                    UUID targetId = target.getUUID();
                    Map<UUID, Integer> marks = CORRUPTION_MARKS.computeIfAbsent(player.getUUID(), k -> new HashMap<>());
                    int markCount = marks.getOrDefault(targetId, 0) + 1;
                    marks.put(targetId, markCount);

                    // Visible mark on enemy
                    sLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                            target.getX(), target.getY() + target.getBbHeight() + 0.45, target.getZ(),
                            2, 0.08, 0.04, 0.08, 0.02);

                    if (markCount >= 3) {
                        marks.remove(targetId);
                        // Big Corruption Burst
                        sLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                                net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE, net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 0.4F);
                        sLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                                net.minecraft.sounds.SoundEvents.WITHER_HURT, net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 0.6F);

                        AABB burstArea = target.getBoundingBox().inflate(3.5);
                        IN_RELIC_BURST.set(Boolean.TRUE);
                        try {
                            for (LivingEntity e : sLevel.getEntitiesOfClass(LivingEntity.class, burstArea,
                                    e -> com.ember.duality.item.WeaponTargeting.isHostile(player, e))) {
                                com.ember.duality.item.DualityDamageTypes.through(
                                        e, player.level().damageSources().indirectMagic(null, player), 6f);
                            }
                        } finally {
                            IN_RELIC_BURST.remove();
                        }
                        // Big burst particles — broadcast properly via sendParticles
                        for (int i = 0; i < 12; i++) {
                            double a = Math.PI * 2 * i / 12;
                            sLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                                    target.getX(), target.getY() + 0.5, target.getZ(),
                                    1, Math.cos(a) * 0.3, 0.1, Math.sin(a) * 0.3, 0.08);
                        }
                        for (int i = 0; i < 8; i++) {
                            double a = Math.PI * 2 * i / 8;
                            double r = 2.0;
                            sLevel.sendParticles(ParticleTypes.DRAGON_BREATH,
                                    target.getX() + Math.cos(a) * r, target.getY() + 0.3, target.getZ() + Math.sin(a) * r,
                                    1, 0, 0.02, 0, 0.02);
                        }
                        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0, false, false));

                        data.addSoulCorruption(5);
                        ModNetwork.syncState(player, data);
                    }
                }

                // LIFE STEAL: at 50+ corruption, heal 15% of damage dealt
                if (data.getSoulCorruption() >= 50) {
                    float healAmount = event.getAmount() * 0.15f;
                    player.heal(Math.max(0.5f, healAmount));
                    // Dark energy swirl into player
                    player.serverLevel().sendParticles(ParticleTypes.SCULK_SOUL,
                            player.getX(), player.getY() + 1.0, player.getZ(), 2, 0.3, 0.2, 0.3, 0);
                }

                // CORRUPTION BURST: at 100 corruption, 2x damage + screen shake
                if (data.isBurstReady() && data.getSoulCorruption() >= 100) {
                    event.setAmount(event.getAmount() * 2.0f);
                    data.setSoulCorruption(0);
                    data.setBurstReady(false);
                    // Epic burst sound
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.5f, 0.2f);
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.4f, 0.3f);
                    // Burst ring — throttled
                    for (int ring = 0; ring < 2; ring++) {
                        double r = (ring + 1) * 2.0;
                        for (int i = 0; i < 10; i++) {
                            double a = Math.PI * 2 * i / 10;
                            player.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                                    player.getX() + Math.cos(a) * r, player.getY() + 0.3 + ring * 0.2,
                                    player.getZ() + Math.sin(a) * r, 1, 0, 0.1, 0, 0);
                        }
                    }
                    // Central pillar
                    for (int i = 0; i < 15; i++) {
                        player.serverLevel().sendParticles(ParticleTypes.DRAGON_BREATH,
                                player.getX(), player.getY() + i * 0.12, player.getZ(),
                                1, 0.2, 0.05, 0.2, 0);
                    }
                    ModNetwork.syncState(player, data);
                }
            }
        });
    }

    @SubscribeEvent
    public static void onPlayerKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;

        player.getCapability(PLAYER_DUALITY_DATA).ifPresent(data -> {
            boolean holdingEclipseBlade = player.getMainHandItem().getItem() instanceof EclipseBladeItem ||
                                          player.getOffhandItem().getItem() instanceof EclipseBladeItem;

            if (data.getActiveState() == DualityState.HOLY && holdingEclipseBlade) {
                // Soul Harvest (Holy): Kill cleanses 15 corruption
                data.setSoulCorruption(Math.max(0, data.getSoulCorruption() - 15));
                ModNetwork.syncState(player, data);
            }

            if (data.getActiveState() != DualityState.UNHOLY) return;

            // Soul Eater: heal + speed + strength + soul vortex
            player.heal(4f);
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 1, true, false));
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 80, 0, true, false));
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 40, 0, true, false));

            // Soul vortex at dead enemy
            for (int i = 0; i < 30; i++) {
                double a = Math.random() * Math.PI * 2;
                double r = Math.random() * 2;
                player.serverLevel().sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        event.getEntity().getX() + Math.cos(a) * r,
                        event.getEntity().getY() + event.getEntity().getBbHeight() / 2,
                        event.getEntity().getZ() + Math.sin(a) * r,
                        1, 0, 0.1, 0, 0);
            }
            player.level().playSound(null, player.blockPosition(),
                    SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.5f, 1.0f);

            // Spawn particles at dead enemy
            spawnParticleCircleAtPlayer(player, event.getEntity().position(), ParticleTypes.SOUL, 1.5, 15);

            // Clear marks + smite hits for dead target
            Map<UUID, Integer> marks = CORRUPTION_MARKS.get(player.getUUID());
            if (marks != null) marks.remove(event.getEntity().getUUID());
            Map<UUID, Integer> smites = SMITE_HITS.get(player.getUUID());
            if (smites != null) smites.remove(event.getEntity().getUUID());

            ModNetwork.syncState(player, data);
        });
    }

    @SubscribeEvent
    public static void onPlayerHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Always record damage & combat timestamps even when no relic is equipped.
            CombatState.markDamage(player);
            long now = player.level().getGameTime();
            player.getCapability(PLAYER_DUALITY_DATA).ifPresent(data -> {
                data.setLastDamageTime(now);
                data.setLastCombatTime(now);
            });
        }
    }

    @SubscribeEvent
    public static void onPlayerShieldBlock(ShieldBlockEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Shield blocks count as active combat even without a relic equipped.
            CombatState.markCombat(player);
            long now = player.level().getGameTime();
            player.getCapability(PLAYER_DUALITY_DATA).ifPresent(data -> data.setLastCombatTime(now));
        }
    }

    @SubscribeEvent
    public static void onPlayerHeal(LivingHealEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            player.getCapability(PLAYER_DUALITY_DATA).ifPresent(data -> {
                if (data.hasRelicEquipped() && data.getSoulCorruption() > 0) {
                    float reduction = data.getSoulCorruption() / 200f;
                    event.setAmount(event.getAmount() * (1f - reduction));
                }
            });
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        event.getOriginal().reviveCaps();
        event.getOriginal().getCapability(PLAYER_DUALITY_DATA).ifPresent(oldData ->
                event.getEntity().getCapability(PLAYER_DUALITY_DATA).ifPresent(newData -> {
                    newData.setRelicEquipped(oldData.hasRelicEquipped());
                    newData.setActiveState(oldData.getActiveState());
                    newData.setSoulCorruption(oldData.getSoulCorruption());
                    newData.setBalance(oldData.getBalance());
                    newData.setBalanceBreakTimer(oldData.getBalanceBreakTimer());
                    newData.setBalanceBreakActive(oldData.isBalanceBreakActive());
                    newData.setEquinoxCooldownEnd(oldData.getEquinoxCooldownEnd());
                    if (oldData.hasReceivedEquipMessage()) newData.markEquipMessageReceived();
                    if (oldData.hasReceivedGuideBook()) newData.markGuideBookReceived();
                    // Relic lifetime counters feed RelicWhisper affinity/dialogue. Forge does not carry
                    // capabilities through a death-respawn on its own, so they must be copied here or they
                    // reset to zero every death. Copy verbatim -- the death itself is already counted by
                    // RelicWhisper.onPlayerDeath on the original entity before this clone runs, and this
                    // handler also fires on dimension travel (no death), so adding to rDeath here would be wrong.
                    newData.setRelicDeathCount(oldData.getRelicDeathCount());
                    newData.setRelicBossKills(oldData.getRelicBossKills());
                    newData.setRelicTotalKills(oldData.getRelicTotalKills());
                    newData.setRelicPerfectCount(oldData.getRelicPerfectCount());
                    newData.setRelicBreakCount(oldData.getRelicBreakCount());
                })
        );
        event.getOriginal().invalidateCaps();

        if (event.getEntity() instanceof ServerPlayer player) {
            player.getCapability(PLAYER_DUALITY_DATA).ifPresent(data -> {
                clearStateModifiers(player, data);
                ModNetwork.syncDualityData(player);
                ModNetwork.syncState(player, data);
            });
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ModNetwork.syncDualityData(player);
            player.getCapability(PLAYER_DUALITY_DATA).ifPresent(data -> {
                ModNetwork.syncState(player, data);
                ModNetwork.syncBalance(player, data, false);
            });
            syncWorldMemoryToPlayer(player);

            // Task 1: Starter Guide Book & First Login Experience
            net.minecraft.server.level.ServerLevel level = player.serverLevel();
            var worldMemory = com.ember.duality.worldmemory.WorldMemoryData.get(level);
            String firstLoginKey = "starter_guide_given_" + player.getUUID();
            if (!worldMemory.hasEventOccurred(firstLoginKey)) {
                worldMemory.recordEvent(firstLoginKey);
                worldMemory.addChronicleEntry("The Awakened Journey", "Your journey into Duality has begun...", level.getGameTime());

                ModNetwork.sendNotification(player, "DUALITY AWAKENED", "Your journey into Duality has begun...", 0x00FFCC);
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.STATE_SWITCH.get(), net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.2F);
            }

            // The book is gated on the capability flag rather than on the world-memory key above, and it
            // is the only place in the mod that hands one out. The flag is the record whose name says what
            // it means, it travels with the player through death (see onPlayerClone), and it is already
            // true for every player who has ever ticked -- so nobody who has the book gets a second one.
            // Marking only on success matters: a world without Patchouli installed grants nothing, and the
            // player must still be able to receive the book if the mod is added later.
            player.getCapability(PLAYER_DUALITY_DATA).ifPresent(data -> {
                if (!data.hasReceivedGuideBook()) {
                    if (giveGuideBook(player)) {
                        data.markGuideBookReceived();
                    } else if (!worldMemory.hasEventOccurred(firstLoginKey + "_chat")) {
                        worldMemory.recordEvent(firstLoginKey + "_chat");
                        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                "§6[Duality] §7Find §eThe Call of God§7 in Dungeon/Bastion/End/Ancient City chests (or craft it), press §fK§7 for the Living Codex, and craft an §bEquinox Compass§7 to locate the Warden Depths."));
                    }
                }
            });
            com.ember.duality.alignment.AlignmentManager.refreshImmediate(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ModNetwork.syncDualityData(player);
            player.getCapability(PLAYER_DUALITY_DATA).ifPresent(data -> {
                ModNetwork.syncState(player, data);
                ModNetwork.syncBalance(player, data, false);
            });
            com.ember.duality.alignment.AlignmentManager.refreshImmediate(player);
            syncWorldMemoryToPlayer(player);
        }
    }

    private static void syncWorldMemoryToPlayer(ServerPlayer player) {
        net.minecraft.server.level.ServerLevel level = player.serverLevel();
        net.minecraft.nbt.CompoundTag syncTag = new net.minecraft.nbt.CompoundTag();
        syncTag.put("WorldMemory", com.ember.duality.worldmemory.WorldMemoryData.get(level).save(new net.minecraft.nbt.CompoundTag()));
        syncTag.put("EnemyMemory", com.ember.duality.enemymemory.EnemyMemoryData.get(level).save(new net.minecraft.nbt.CompoundTag()));
        syncTag.put("CodexMemory", com.ember.duality.codex.CodexMemoryData.get(level).save(new net.minecraft.nbt.CompoundTag()));
        ModNetwork.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player),
                new com.ember.duality.network.S2CSyncWorldMemoryPacket(syncTag));
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID pid = event.getEntity().getUUID();
        SMITE_HITS.remove(pid);
        SMITE_LAST_TRIGGER.remove(pid);
        CORRUPTION_MARKS.remove(pid);
    }

    // === Helpers ===

    /**
     * Hands the player their copy of the Duality Guide.
     *
     * @return true when a book actually reached the player, false when Patchouli is absent. The caller
     *         records "already given" on true only, so an install of Patchouli after the fact still works.
     */
    private static boolean giveGuideBook(ServerPlayer player) {
        var patchouliItem = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                new ResourceLocation("patchouli", "guide_book"));
        if (patchouliItem == net.minecraft.world.item.Items.AIR) return false;

        ItemStack guide = new ItemStack(patchouliItem);
        guide.getOrCreateTag().putString("patchouli:book", "duality:duality_guide");
        if (!player.getInventory().add(guide)) {
            player.drop(guide, false);
        }
        return true;
    }

    /**
     * Applies (or removes) one of the duality state's transient attribute modifiers.
     *
     * <p>STEADY STATE MUST BE FREE. This runs every tick per player from up to three call sites, and the
     * old body removed and re-added the modifier unconditionally: two attribute dirties per modifier per
     * tick, each dirty a client sync packet and a value recompute, for a value that only changes when
     * corruption or equipment does. The guard matches the idiom {@code DualityArmorEvents.applyAttribute}
     * and {@code BalanceManager} already use — the third modifier-writer site joining the other two. A
     * modifier that vanished (death resets, relog) is absent, not equal, so the add branch still fires.
     */
    private static void applyModifier(ServerPlayer player, net.minecraft.world.entity.ai.attributes.Attribute attr,
                                      UUID id, String name, double value, AttributeModifier.Operation op) {
        var instance = player.getAttribute(attr);
        if (instance == null) return;
        AttributeModifier existing = instance.getModifier(id);
        if (Math.abs(value) < 1.0e-9) {
            if (existing != null) {
                instance.removeModifier(id);
            }
            return;
        }
        if (existing != null) {
            if (existing.getOperation() == op && Math.abs(existing.getAmount() - value) < 1.0e-9) {
                return;
            }
            instance.removeModifier(id);
        }
        instance.addTransientModifier(new AttributeModifier(id, name, value, op));
    }

    /**
     * Immediately reconciles The Call of God's state modifiers and passive buffs after a state switch.
     * Never strips unrelated player potion effects.
     */
    public static void onStateSwitched(ServerPlayer sp, PlayerDualityData data) {
        if (!data.hasRelicEquipped() || data.getActiveState() == null) {
            clearStateModifiers(sp, data);
            return;
        }
        int[] counts = com.ember.duality.alignment.AlignmentManager.getItemCounts(sp.getUUID());
        int lightItems = counts[0];
        int darkItems = counts[1];

        if (data.getActiveState() == DualityState.HOLY) {
            removeUnholyModifiers(sp, data);
            applyHolyModifiers(sp, lightItems);
            refreshDivinePresenceRegen(sp);
        } else if (data.getActiveState() == DualityState.UNHOLY) {
            removeModifier(sp, Attributes.ATTACK_DAMAGE, HOLY_DAMAGE_MOD_ID);
            applyUnholyModifiers(sp, data, darkItems);
            data.setLifeStealEnabled(data.getSoulCorruption() >= 50);
            if (data.getSoulCorruption() >= 100) {
                data.setBurstReady(true);
            }
            data.setStandStillTicks(0);
        }
    }

    /** Removes all attribute modifiers owned by The Call of God's Holy/Unholy states. */
    public static void clearStateModifiers(ServerPlayer sp, PlayerDualityData data) {
        removeModifier(sp, Attributes.ATTACK_DAMAGE, HOLY_DAMAGE_MOD_ID);
        removeUnholyModifiers(sp, data);
    }

    private static void applyHolyModifiers(ServerPlayer sp, int lightItems) {
        double holyDmgBoost = BASE_DMG_BOOST + (lightItems * 0.05);
        applyModifier(sp, Attributes.ATTACK_DAMAGE, HOLY_DAMAGE_MOD_ID, "Holy power",
                holyDmgBoost, AttributeModifier.Operation.MULTIPLY_BASE);
    }

    private static void applyUnholyModifiers(ServerPlayer sp, PlayerDualityData data, int darkItems) {
        double maxDmg = BASE_DMG_BOOST + (darkItems * DMG_BOOST_PER_DARK_ITEM);
        double corruptionScale = data.getSoulCorruption() / 100.0;
        double dmgBoost = maxDmg * (0.5 + 0.5 * corruptionScale);
        applyModifier(sp, Attributes.ATTACK_DAMAGE, DAMAGE_MOD_ID, "Corrupted power",
                dmgBoost, AttributeModifier.Operation.MULTIPLY_BASE);

        double hpPenalty = darkItems * 2.0; // -2 HP (1 heart) per dark item
        applyModifier(sp, Attributes.MAX_HEALTH, DARK_FRAGILITY_MOD_ID, "Dark fragility",
                -hpPenalty, AttributeModifier.Operation.ADDITION);

        int light = sp.level().getMaxLocalRawBrightness(sp.blockPosition());
        double speedBoost = BASE_SPEED_BOOST + (light <= 7 ? DARK_SPEED_BOOST : 0.0);
        applyModifier(sp, Attributes.MOVEMENT_SPEED, SPEED_MOD_ID, "Shadow veil",
                speedBoost, AttributeModifier.Operation.MULTIPLY_BASE);
    }

    private static void removeUnholyModifiers(ServerPlayer sp, PlayerDualityData data) {
        removeModifier(sp, Attributes.ATTACK_DAMAGE, DAMAGE_MOD_ID);
        removeModifier(sp, Attributes.MOVEMENT_SPEED, SPEED_MOD_ID);
        removeModifier(sp, Attributes.MAX_HEALTH, DARK_FRAGILITY_MOD_ID);
        data.setLifeStealEnabled(false);
        data.setBurstReady(false);
    }

    private static void refreshDivinePresenceRegen(ServerPlayer sp) {
        MobEffectInstance current = sp.getEffect(MobEffects.REGENERATION);
        if (current == null || current.getDuration() < DIVINE_REGEN_REFRESH_THRESHOLD) {
            sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, DIVINE_REGEN_DURATION, 0, true, false));
        }
        AABB allyArea = sp.getBoundingBox().inflate(8.0);
        for (LivingEntity ally : sp.level().getEntitiesOfClass(LivingEntity.class, allyArea,
                e -> e instanceof Player && e != sp && e.isAlive())) {
            MobEffectInstance allyRegen = ally.getEffect(MobEffects.REGENERATION);
            if (allyRegen == null || allyRegen.getDuration() < DIVINE_REGEN_REFRESH_THRESHOLD) {
                ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, DIVINE_REGEN_DURATION, 0, true, false));
            }
        }
    }

    private static void removeModifier(ServerPlayer player, net.minecraft.world.entity.ai.attributes.Attribute attr, UUID id) {
        var instance = player.getAttribute(attr);
        if (instance != null && instance.getModifier(id) != null) instance.removeModifier(id);
    }

    private static void spawnParticleCircle(ServerPlayer player, net.minecraft.core.particles.ParticleOptions particle,
                                            double radius, int count) {
        spawnParticleCircleAtPlayer(player, player.position(), particle, radius, count);
    }

    private static void spawnParticleCircleAtPlayer(ServerPlayer player, Vec3 center,
                                                     net.minecraft.core.particles.ParticleOptions particle,
                                                     double radius, int count) {
        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2 * i) / count;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            player.serverLevel().sendParticles(particle, x, center.y + 0.5, z, 1, 0, 0, 0, 0);
        }
    }
}
