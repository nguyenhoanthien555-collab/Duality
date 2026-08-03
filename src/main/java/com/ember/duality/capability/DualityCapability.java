package com.ember.duality.capability;

import com.ember.duality.Duality;
import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.state.DualityState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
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
    private static final double BASE_SPEED_BOOST = 0.20;  // 20% speed always
    private static final double DARK_SPEED_BOOST = 0.10;  // +10% extra in darkness = 30% total
    private static final double BASE_DMG_BOOST = 0.10;    // 10% base damage
    private static final double MAX_DMG_BOOST = 0.25;     // up to 25% at max corruption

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
            // Give Duality Guide on first tick after joining
            if (!data.hasReceivedGuideBook() && event.player instanceof ServerPlayer sp) {
                data.markGuideBookReceived();
                giveGuideBook(sp);
            }

            if (!data.hasRelicEquipped()) return;

            DualityState state = data.getActiveState();
            if (state == null) return;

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

                // Divine Presence: self + allies nearby get Regen
                if (event.player.tickCount % 30 == 0) {
                    // Self & Allies (scanned once per second)
                    if (sp.tickCount % 20 == 0) {
                        if (sp.getEffect(MobEffects.REGENERATION) == null ||
                                sp.getEffect(MobEffects.REGENERATION).getDuration() < 40) {
                            sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, false));
                        }
                        AABB allyArea = sp.getBoundingBox().inflate(8.0);
                        for (LivingEntity ally : sp.level().getEntitiesOfClass(LivingEntity.class, allyArea,
                                e -> e instanceof Player && e != sp && e.isAlive())) {
                            if (ally.getEffect(MobEffects.REGENERATION) == null ||
                                    ally.getEffect(MobEffects.REGENERATION).getDuration() < 40) {
                                ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, false));
                            }
                        }
                    }
                }

                // Apply damage boost for holy
                double holyDmgBoost = 0.10 + (lightItems * 0.05);
                applyModifier(sp, Attributes.ATTACK_DAMAGE, DAMAGE_MOD_ID, "Holy power", holyDmgBoost, AttributeModifier.Operation.MULTIPLY_BASE);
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

                // DAMAGE: scales with corruption. Each dark item raises the ceiling.
                double maxDmg = 0.10 + (darkItems * 0.06); // +6% per dark item (max ~34% with 4)
                double corruptionScale = data.getSoulCorruption() / 100.0;
                double dmgBoost = maxDmg * (0.5 + 0.5 * corruptionScale);
                applyModifier(sp, Attributes.ATTACK_DAMAGE, DAMAGE_MOD_ID, "Corrupted power", dmgBoost, AttributeModifier.Operation.MULTIPLY_BASE);

                // TRADEOFF: Each dark item reduces max health
                double hpPenalty = darkItems * 2.0; // -2 HP (1 heart) per dark item
                applyModifier(sp, Attributes.MAX_HEALTH, UUID.fromString("e1a2b3c4-5001-4000-8000-000000000010"),
                        "Dark fragility", -hpPenalty, AttributeModifier.Operation.ADDITION);

                // LIFE STEAL: at 50+ corruption, attacks heal you
                data.setLifeStealEnabled(data.getSoulCorruption() >= 50);

                // CORRUPTION BURST: at 100 corruption, store burst charge
                if (data.getSoulCorruption() >= 100) {
                    data.setBurstReady(true);
                }

                // Shadow Veil speed
                int light = sp.level().getMaxLocalRawBrightness(sp.blockPosition());
                double speedBoost = BASE_SPEED_BOOST + (light <= 7 ? DARK_SPEED_BOOST : 0.0);
                applyModifier(sp, Attributes.MOVEMENT_SPEED, SPEED_MOD_ID, "Shadow veil", speedBoost, AttributeModifier.Operation.MULTIPLY_BASE);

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

            // Clean up modifiers when switching away from Unholy
            if (state != DualityState.UNHOLY && event.player instanceof ServerPlayer sp) {
                removeModifier(sp, Attributes.ATTACK_DAMAGE, DAMAGE_MOD_ID);
                removeModifier(sp, Attributes.MOVEMENT_SPEED, SPEED_MOD_ID);
                removeModifier(sp, Attributes.MAX_HEALTH, UUID.fromString("e1a2b3c4-5001-4000-8000-000000000010"));
                data.setLifeStealEnabled(false);
                data.setBurstReady(false);
            }

            // Periodic sync
            if (event.player instanceof ServerPlayer sp && event.player.tickCount % 40 == 0) {
                ModNetwork.syncState(sp, data);
            }
        });
    }

    @SubscribeEvent
    public static void onPlayerAttack(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        LivingEntity target = event.getEntity();

        player.getCapability(PLAYER_DUALITY_DATA).ifPresent(data -> {
            if (!data.hasRelicEquipped()) return;
            data.setLastCombatTime(player.level().getGameTime());

            DualityState state = data.getActiveState();
            if (state == null) return;

            if (state == DualityState.HOLY) {
                // Divine Smite: 3 hits on SAME target → burst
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

                    // Smite burst — holy explosion
                    target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                            SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.2F, 2.0F);
                    target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                            SoundEvents.CONDUIT_ACTIVATE, SoundSource.PLAYERS, 0.8F, 1.5F);
                    target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5F, 2.5F);

                    for (int i = 0; i < 12; i++) {
                        double a = Math.PI * 2 * i / 12;
                        double r = 2.0;
                        target.level().addParticle(ParticleTypes.END_ROD,
                                target.getX() + Math.cos(a) * r, target.getY() + 0.3 + i * 0.1, target.getZ() + Math.sin(a) * r, 0, 0.08, 0);
                    }
                    for (int i = 0; i < 8; i++) {
                        double a = Math.PI * 2 * i / 8;
                        double r = 2.5;
                        target.level().addParticle(ParticleTypes.INSTANT_EFFECT,
                                target.getX() + Math.cos(a) * r, target.getY() + 1.5, target.getZ() + Math.sin(a) * r, 0, 0.1, 0);
                    }

                    float dmg = target.isInvertedHealAndHarm() ? 10f : 4f;
                    target.hurt(player.level().damageSources().magic(), dmg);
                    spawnParticleCircleAtPlayer(player, target.position(), ParticleTypes.END_ROD, 3.0, 10);

                    ModNetwork.syncState(player, data);
                } else {
                    // Realtime sync dots on each hit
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
                    target.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                            target.getX(), target.getY() + target.getBbHeight() + 0.8, target.getZ(), 0, 0.03, 0);

                    if (markCount >= 3) {
                        marks.remove(targetId);
                        // Big Corruption Burst
                        target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                                net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE, net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 0.4F);
                        target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                                net.minecraft.sounds.SoundEvents.WITHER_HURT, net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 0.6F);

                        AABB burstArea = target.getBoundingBox().inflate(3.5);
                        for (LivingEntity e : target.level().getEntitiesOfClass(LivingEntity.class, burstArea,
                                e -> e != player && e.isAlive())) {
                            e.hurt(player.level().damageSources().magic(), 6f);
                        }
                        // Big burst particles — throttled
                        for (int i = 0; i < 12; i++) {
                            double a = Math.PI * 2 * i / 12;
                            target.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                                    target.getX(), target.getY() + 1.0, target.getZ(),
                                    Math.cos(a) * 0.3, 0.1, Math.sin(a) * 0.3);
                        }
                        for (int i = 0; i < 8; i++) {
                            double a = Math.PI * 2 * i / 8;
                            double r = 2.5;
                            target.level().addParticle(ParticleTypes.DRAGON_BREATH,
                                    target.getX() + Math.cos(a) * r, target.getY() + 0.5, target.getZ() + Math.sin(a) * r,
                                    0, 0.02, 0);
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
            player.getCapability(PLAYER_DUALITY_DATA).ifPresent(data -> {
                if (data.hasRelicEquipped()) {
                    data.setLastDamageTime(player.level().getGameTime());
                    data.setLastCombatTime(player.level().getGameTime());
                }
            });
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
                })
        );
        event.getOriginal().invalidateCaps();

        if (event.getEntity() instanceof ServerPlayer player) {
            player.getCapability(PLAYER_DUALITY_DATA).ifPresent(data -> {
                ModNetwork.syncDualityData(player);
                ModNetwork.syncState(player, data);
            });
            removeModifier(player, Attributes.ATTACK_DAMAGE, DAMAGE_MOD_ID);
            removeModifier(player, Attributes.MOVEMENT_SPEED, SPEED_MOD_ID);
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

                var patchouliBook = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                        new net.minecraft.resources.ResourceLocation("patchouli", "guide_book"));
                if (patchouliBook != net.minecraft.world.item.Items.AIR) {
                    net.minecraft.world.item.ItemStack guide = new net.minecraft.world.item.ItemStack(patchouliBook);
                    guide.getOrCreateTag().putString("patchouli:book", "duality:duality_guide");
                    player.getInventory().add(guide);
                }

                ModNetwork.sendNotification(player, "DUALITY AWAKENED", "Your journey into Duality has begun...", 0x00FFCC);
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.STATE_SWITCH.get(), net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.2F);
            }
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

    private static void giveGuideBook(ServerPlayer player) {
        var patchouliItem = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                new ResourceLocation("patchouli", "guide_book"));
        if (patchouliItem == net.minecraft.world.item.Items.AIR) return;

        ItemStack guide = new ItemStack(patchouliItem);
        guide.getOrCreateTag().putString("patchouli:book", "duality:duality_guide");
        if (!player.getInventory().add(guide)) {
            player.drop(guide, false);
        }
    }

    private static void applyModifier(ServerPlayer player, net.minecraft.world.entity.ai.attributes.Attribute attr,
                                      UUID id, String name, double value, AttributeModifier.Operation op) {
        var instance = player.getAttribute(attr);
        if (instance == null) return;
        instance.removeModifier(id);
        if (Math.abs(value) > 0.001) {
            instance.addTransientModifier(new AttributeModifier(id, name, value, op));
        }
    }

    private static void removeModifier(ServerPlayer player, net.minecraft.world.entity.ai.attributes.Attribute attr, UUID id) {
        var instance = player.getAttribute(attr);
        if (instance != null) instance.removeModifier(id);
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
