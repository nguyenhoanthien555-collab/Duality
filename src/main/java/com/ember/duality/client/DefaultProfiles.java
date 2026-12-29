package com.ember.duality.client;

import com.ember.duality.Duality;
import com.ember.duality.codex.CodexCategory;
import com.ember.duality.codex.CodexRegistry;
import com.ember.duality.combatfeel.*;
import com.ember.duality.elite.EliteProfile;
import com.ember.duality.elite.EliteRegistry;
import com.ember.duality.encounter.HiddenHunterRules;
import com.ember.duality.item.AethernoxBowItem;
import com.ember.duality.item.GodslayersPrideItem;
import com.ember.duality.item.StormchainItem;
import com.ember.duality.item.ThunderheartItem;
import com.ember.duality.registry.ModItems;
import com.ember.duality.sound.*;
import com.ember.duality.threat.ThreatTier;
import com.ember.duality.ui.*;
import com.ember.duality.vfx.*;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Auto-registers all built-in default profiles at client startup.
 *
 * Every well-known preset is registered during FMLClientSetupEvent.
 * Content packs and future relics follow the same pattern —
 * call the appropriate Registry.register().
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DefaultProfiles {

    private DefaultProfiles() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        registerAll();
        // ItemProperties is a plain HashMap that the render thread reads, so writes belong on the main
        // thread — which is what enqueueWork exists for. Kept out of registerAll() because that method
        // is public and safe to call from anywhere; this is not.
        event.enqueueWork(DefaultProfiles::registerItemProperties);
    }

    // ===== ITEM MODEL PREDICATES =====

    /**
     * Draw predicates for the Aethernox Bow.
     *
     * <p>{@code aethernox_bow.json} overrides on {@code pulling} and {@code pull} to swap in its three
     * drawing models, and without these two functions registered both predicates read 0 forever: the
     * bow would bend in the hand of a vanilla bow and never in its own. Vanilla registers the same pair
     * for {@link net.minecraft.world.item.Items#BOW} in {@code ItemProperties}' static initialiser,
     * which only covers vanilla items.
     *
     * <p>{@code pull} divides by the bow's own charge window via
     * {@link AethernoxBowItem#drawProgress}, not by a hardcoded 20, so Aethernox Resonant's shorter draw
     * is reflected in the animation instead of the model finishing early and sitting there.
     *
     * <p>The overrides are keyed off {@code pull} alone so they stay correct for both charge windows.
     * {@code pull: 0.5} is the midpoint of whichever window applies — tick 14 of 27, tick 11 of 22 — and
     * {@code pull: 1.0} can only be reached once {@link AethernoxBowItem#drawProgress} clamps, which is
     * the same tick {@link AethernoxBowItem#chargeTicks} declares and the same tick that fires
     * {@code AETHERNOX_CHARGE_READY} and the draw ring. The third model is therefore the arming tell
     * rather than an approximation of it: no draw state shows a fully bent bow while a release would
     * still produce the bolt.
     */
    private static void registerItemProperties() {
        ItemProperties.register(ModItems.AETHERNOX_BOW.get(), new ResourceLocation("pull"),
                (stack, level, entity, seed) -> {
                    if (entity == null || entity.getUseItem() != stack) return 0.0f;
                    int drawTicks = stack.getUseDuration() - entity.getUseItemRemainingTicks();
                    return AethernoxBowItem.drawProgress(stack, drawTicks);
                });
        ItemProperties.register(ModItems.AETHERNOX_BOW.get(), new ResourceLocation("pulling"),
                (stack, level, entity, seed) ->
                        entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1.0f : 0.0f);

        // Godslayer's Pride: its five sprites are selected by trophy stage. Namespaced, unlike the bow's two,
        // because "pull" and "pulling" are vanilla predicate names this is deliberately reusing and
        // "trophy_stage" is ours -- an unnamespaced one would sit in minecraft: alongside every other mod's.
        //
        // The value is GodslayersPrideItem.stage(stack) verbatim, 1..5, not a normalised fraction. Model
        // predicates compare with >=, and godslayers_pride.json lists its four overrides at 2, 3, 4 and 5, so
        // the integers are the thresholds and there is no scaling factor in two places to disagree about.
        // Entity and level are ignored on purpose: the trophies are on the stack, which is what makes the
        // weapon show its own history in a chest, on the ground and in another player's hand.
        ItemProperties.register(ModItems.GODSLAYERS_PRIDE.get(),
                new ResourceLocation(Duality.MOD_ID, "trophy_stage"),
                (stack, level, entity, seed) -> GodslayersPrideItem.stage(stack));

        // These two resources live on their own stacks and are synchronized by normal inventory updates, so
        // they are safe model predicates. The thresholds deliberately mirror the mechanics: Stormchain only
        // shows overload at a full bar, while Thunderheart is armed at exactly its full Energize value.
        ItemProperties.register(ModItems.STORMCHAIN.get(), new ResourceLocation(Duality.MOD_ID, "overload"),
                (stack, level, entity, seed) -> StormchainItem.charge(stack) >= StormchainItem.CHARGE_FULL ? 1.0f : 0.0f);
        ItemProperties.register(ModItems.THUNDERHEART.get(), new ResourceLocation(Duality.MOD_ID, "energized"),
                (stack, level, entity, seed) -> ThunderheartItem.isEnergized(stack) ? 1.0f : 0.0f);

        // Voidforged Aegis: the raised guard. This one line is what makes a real block look like one.
        // ItemInHandRenderer gives UseAnim.BLOCK no transform of its own -- its BLOCK case falls through to
        // the same branch as NONE -- so vanilla's raised shield is not renderer behaviour at all, it is
        // shield_blocking.json selected by this predicate, and ItemProperties' static initialiser registers
        // it for Items.SHIELD alone. Unregistered, voidforged_aegis.json's blocking override is unreachable:
        // the Aegis holds a genuine 72000-tick use state, ItemInHandRenderer.itemUsed zeroes the hand height
        // once at the start, and the plate then sits in its idle position for the rest of the guard -- the
        // single flicker with no sustained shield.
        //
        // Unnamespaced like the bow's pull/pulling, and for the same reason: "blocking" is a vanilla
        // predicate name being deliberately reused, not one of ours.
        //
        // Read only from the use state, never from the stack: getUseItem() == stack is the same identity
        // check LivingEntity.updatingUsingItem makes every tick, so the model is raised for exactly as long
        // as the block is live and drops the tick it ends. Nothing here touches the ward stacks -- those live
        // in entity persistent data via WeaponStacks, so presentation and passive stay independent.
        ItemProperties.register(ModItems.VOIDFORGED_AEGIS.get(), new ResourceLocation("blocking"),
                (stack, level, entity, seed) ->
                        entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1.0f : 0.0f);
    }

    /** Register all built-in profiles. Safe to call multiple times (idempotent). */
    public static void registerAll() {
        Duality.LOGGER.info("DefaultProfiles: registering built-in presets");
        registerSoundProfiles();
        registerVFXProfiles();
        registerCombatFeelProfiles();
        registerUIProfiles();
        registerHiddenHunterLore();
        Duality.LOGGER.info("DefaultProfiles: S={} V={} CF={} UI={} total",
                SoundRegistry.size(), VFXRegistry.size(),
                CombatFeelRegistry.size(), UIRegistry.size());
    }

    // ===== HIDDEN HUNTERS (C1) =====

    /**
     * The two named duelists who ambush the progressed player (tasks/plan.md C1). Everything about
     * their arithmetic lives in {@link HiddenHunterRules}; everything about their identity lives
     * here, in the same registration lane as every other built-in profile — split across two
     * methods along the one line that matters for the JVM: {@link #registerHiddenHunterLore()}
     * (Codex entries — plain data, part of {@link #registerAll()}) and
     * {@link #registerHiddenHunterElites()} (the EliteRegistry profiles — the only lane that needs
     * live Forge registries, registered by the content reload listener beside {@code registerAll()}).
     */

    /**
     * The hunters' Codex entries — the plain-data half, registered with everything else in
     * {@link #registerAll()}.
     *
     * <p><strong>Codex entries</strong> — BESTIARY, the same plain-title convention every other
     * entry in that category uses. The descriptions are the player-facing half of the "teachable
     * combat read" the card asks each registration to document: first sight unlocks the entry at
     * the manifest, and the description says what the duel is about before the first exchange.
     *
     * <p>The hunters' material drops themselves are appended by HiddenHunterTracker's
     * LivingDropsEvent handler (the MobRarityLoot add-drop idiom) against
     * {@link HiddenHunterRules#LOOT_TAG} — the ItemStacks are the record, with no separate ledger.
     */
    private static void registerHiddenHunterLore() {
        CodexRegistry.register(CodexRegistry.Definition.builder()
                .entryId(HiddenHunterRules.LUCEN_ID)
                .category(CodexCategory.BESTIARY)
                .titleKey("Lucen the Dawnblade")
                .descriptionKey("A duel. Her guard rises like your own, and her blades reach any range — "
                        + "fleeing and turtling both lose. Stand, parry, and never fight her in Overload.")
                .build());
        CodexRegistry.register(CodexRegistry.Definition.builder()
                .entryId(HiddenHunterRules.VESPER_ID)
                .category(CodexCategory.BESTIARY)
                .titleKey("Vesper the Duskbow")
                .descriptionKey("A skirmish that punishes stillness. Her bolts find you far, the rot "
                        + "finds you close — there is no safe distance, only a walking rhythm.")
                .build());
    }

    /**
     * The hunters' EliteRegistry profiles — the runtime-only half, and the reason the hunters
     * register through a separate entry point from {@link #registerAll()}: {@code EliteRegistry}'s
     * class initializer binds vanilla entity types (live registries), while {@code registerAll()}
     * doubles as the headless tests' fixture entry and must stay constructible in a plain JVM.
     * {@code ContentReloadListener} calls this beside {@code registerAll()} so both halves come
     * back on {@code /reload} — the reason neither half lives in {@code EliteRegistry}'s own
     * static block, which a clear-and-reload cycle would not re-run.
     *
     * <p><strong>By ID only, on purpose.</strong> These are the only {@code EliteRegistry.register(profile)}
     * calls in the codebase that deliberately skip the entity-type overload: the two-argument
     * overload is what makes {@code MobRarityEvents.rollElite} able to roll an elite naturally, so
     * binding Lucen to {@code EntityType.VINDICATOR} would make ordinary night vindicators
     * sometimes spawn as her. The hunters are gated ambushes, never spawn-table residents — the
     * manifest driver ({@code HiddenHunterTracker}) is the only thing that attaches these profiles.
     *
     * <p><strong>The combat reads, documented here because the registration is the design record.</strong>
     * Both hunters wear a vanilla body with rarity and elite multipliers stacked
     * ({@code MobRarityApplier} then {@code EliteManager.attach}), so their numbers sit inside the
     * band natural rolls already produce — the authored part is which knobs are turned, not how
     * far.
     * <ul>
     *   <li><strong>Lucen the Dawnblade</strong> — Light, LEGENDARY vindicator. The duel: no
     *       attack-damage modifier at all (the LEGENDARY rarity multiplier is already her burst;
     *       adding more would one-shot mid-game armor), a little health and a little speed so the
     *       duel has length and she cannot be simply outrun. Her two abilities are the lesson:
     *       {@code arrow_volley} means fleeing is not safe — her light reaches any range — and
     *       {@code bone_shield} means she guards the way the player can: her Resistance windows
     *       are the parry rhythm mirrored back. The intended read: stand and duel, parry her
     *       strikes, and never fight her in Overload — the gauge's own −25% damage and −15% speed
     *       penalties are exactly what a duelist of her speed punishes. Mirror of the Arbiter's
     *       §7 pressure.</li>
     *   <li><strong>Vesper the Duskbow</strong> — Dark, EPIC pillager. The skirmish that
     *       punishes stillness: {@code arrow_volley} on a shorter cooldown finds a stationary
     *       target at range, and {@code plague_aura} poisons anything that camps her melee range.
     *       There is no safe distance — only motion. Mirror of Sacred Ground's opposite.</li>
     * </ul>
     */
    public static void registerHiddenHunterElites() {
        // Lucen the Dawnblade — Light half of the pair, LEGENDARY band, the duel.
        EliteRegistry.register(EliteProfile.builder()
                .eliteId(new ResourceLocation(HiddenHunterRules.LUCEN_ID))
                .displayName("Lucen the Dawnblade")
                .title("The Duel of Dawn")
                .rarity("legendary")
                .threatTier(ThreatTier.LEGENDARY)
                .targetMobType(HiddenHunterRules.LUCEN_TYPE)
                .addTag("hidden_hunter").addTag("light")
                // No attack-damage modifier on purpose — see the method-level combat-read note.
                .addStatModifier("generic.max_health", "multiply", 1.5)
                .addStatModifier("generic.movement_speed", "multiply", 1.10)
                .aiModifiers(new EliteProfile.AiModifiers("high", "duelist", "melee", "relentless"))
                .addAbility("arrow_volley", 160, 1.0)
                .addAbility("bone_shield", 600, 1.0)
                .addLootTag(HiddenHunterRules.LOOT_TAG)
                .codexEntryId(HiddenHunterRules.LUCEN_ID)
                .uiHints(new EliteProfile.UiHints("#FFD700", true))
                .putConfig("combatRead", "Duel her: parry, manage the gauge, never fight in Overload. "
                        + "Fleeing eats her arrows; turtling waits out her guard either way.")
                .build());

        // Vesper the Duskbow — Dark half of the pair, EPIC band, the skirmish.
        EliteRegistry.register(EliteProfile.builder()
                .eliteId(new ResourceLocation(HiddenHunterRules.VESPER_ID))
                .displayName("Vesper the Duskbow")
                .title("The Longest Hour")
                .rarity("epic")
                .threatTier(ThreatTier.EPIC)
                .targetMobType(HiddenHunterRules.VESPER_TYPE)
                .addTag("hidden_hunter").addTag("dark")
                // No attack-damage modifier here either: the EPIC multiplier plus her crossbow is
                // the pressure; the lesson is movement, not burst.
                .addStatModifier("generic.max_health", "multiply", 2.0)
                .addStatModifier("generic.movement_speed", "multiply", 1.15)
                .aiModifiers(new EliteProfile.AiModifiers("high", "skirmisher", "ranged", "kiting"))
                .addAbility("arrow_volley", 100, 1.1)
                .addAbility("plague_aura", 160, 1.0)
                .addLootTag(HiddenHunterRules.LOOT_TAG)
                .codexEntryId(HiddenHunterRules.VESPER_ID)
                .uiHints(new EliteProfile.UiHints("#7A5FB5", true))
                .putConfig("combatRead", "Keep moving: her bolts find you far, the rot finds you close. "
                        + "There is no safe distance, only a walking rhythm.")
                .build());
    }

    // ===== SOUND =====

    private static void registerSoundProfiles() {
        SoundRegistry.register(SoundProfile.music(id("music.exploration"), 0.6f));
        SoundRegistry.register(SoundProfile.builder().id(id("music.combat"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.LOW).volume(0.8f)
                .loop(true).fadeInTicks(40).fadeOutTicks(60).addTag("combat").build());
        SoundRegistry.register(SoundProfile.builder().id(id("music.boss"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.LOW).volume(0.9f)
                .loop(true).fadeInTicks(40).fadeOutTicks(60).addTag("boss").build());
        SoundRegistry.register(SoundProfile.builder().id(id("music.boss_phase_2"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.LOW).volume(0.95f)
                .loop(true).fadeInTicks(20).fadeOutTicks(40).addTag("boss_phase_2").build());
        SoundRegistry.register(SoundProfile.builder().id(id("music.boss_phase_3"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.LOW).volume(1.0f)
                .loop(true).fadeInTicks(20).fadeOutTicks(40).addTag("boss_phase_3").build());
        SoundRegistry.register(SoundProfile.builder().id(id("music.enraged"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.NORMAL).volume(1.0f)
                .loop(true).fadeInTicks(10).fadeOutTicks(30).addTag("enraged").build());
        SoundRegistry.register(SoundProfile.builder().id(id("music.victory"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.NORMAL).volume(0.85f)
                .loop(false).fadeInTicks(20).fadeOutTicks(40).addTag("victory").build());
        SoundRegistry.register(SoundProfile.builder().id(id("music.ambient"))
                .category(SoundCategory.MUSIC).priority(SoundPriority.LOW).volume(0.4f)
                .loop(true).fadeInTicks(60).fadeOutTicks(60).addTag("ambient").build());

        // Voice (CRITICAL, never interrupted)
        String[] voices = {"first","curious","ancient","warm","dark","light","break","death","victory","overload"};
        for (String v : voices) {
            SoundRegistry.register(SoundProfile.voice(id("voice.relic_" + v)));
        }

        SoundRegistry.register(SoundProfile.builder().id(id("ambient.presence"))
                .category(SoundCategory.AMBIENT).priority(SoundPriority.LOW).volume(0.3f)
                .loop(true).radius(48.0).addTag("presence").build());

        SoundRegistry.register(SoundProfile.combat(id("combat.melee_hit"), 0.7f));
        SoundRegistry.register(SoundProfile.combat(id("combat.heavy_hit"), 0.85f));
        SoundRegistry.register(SoundProfile.combat(id("combat.crit_hit"), 0.9f));
        SoundRegistry.register(SoundProfile.combat(id("combat.block"), 0.6f));
        SoundRegistry.register(SoundProfile.combat(id("combat.parry"), 0.8f));

        SoundRegistry.register(SoundProfile.ui(id("ui.loot_drop")));
        SoundRegistry.register(SoundProfile.ui(id("ui.codex_discovery")));
        SoundRegistry.register(SoundProfile.ui(id("ui.toast_success")));
        SoundRegistry.register(SoundProfile.ui(id("ui.toast_failure")));

        // Use a real vanilla ambient sound event so ManagedSoundInstance does not log
        // "Unable to play unknown soundEvent: duality:world.event_storm" at world entry.
        SoundRegistry.register(SoundProfile.builder()
                .id(ResourceLocation.fromNamespaceAndPath("minecraft", "ambient.crimson_forest.mood"))
                .category(SoundCategory.WORLD).priority(SoundPriority.LOW).volume(0.5f)
                .loop(true).radius(64.0).addTag("event").build());
        SoundRegistry.register(SoundProfile.builder().id(id("world.event_echo"))
                .category(SoundCategory.WORLD).priority(SoundPriority.LOW).volume(0.4f)
                .loop(true).radius(64.0).addTag("event").build());
    }

    // ===== VFX =====

    private static void registerVFXProfiles() {
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.aura.boss_spawn"))
                .category(VFXCategory.AURA).priority(VFXPriority.NORMAL)
                .particlePreset("legendary").radius(32.0).loop(true).followEntity(true)
                .addTag("boss").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.aura.godlike"))
                .category(VFXCategory.AURA).priority(VFXPriority.HIGH)
                .particlePreset("godlike").radius(64.0).loop(true).followEntity(true)
                .addTag("boss").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.aura.presence"))
                .category(VFXCategory.AURA).priority(VFXPriority.NORMAL)
                .particlePreset("enchant").radius(20.0).loop(true).followEntity(false)
                .addTag("presence").build());

        VFXRegistry.register(VFXProfile.builder().id(id("vfx.phase.transition"))
                .category(VFXCategory.PARTICLE).priority(VFXPriority.HIGH)
                .particlePreset("firework").radius(24.0).durationTicks(40)
                .addTag("phase_transition").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.phase.phase_2"))
                .category(VFXCategory.AREA).priority(VFXPriority.HIGH)
                .particlePreset("end_rod").radius(32.0).durationTicks(60)
                .addTag("boss_phase_2").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.phase.phase_3"))
                .category(VFXCategory.AREA).priority(VFXPriority.HIGH)
                .particlePreset("soul_fire").radius(40.0).durationTicks(80)
                .addTag("boss_phase_3").build());

        VFXRegistry.register(VFXProfile.particle(id("vfx.combat.holy_hit"), "holy_spark", 2.0));
        VFXRegistry.register(VFXProfile.particle(id("vfx.combat.dark_hit"), "dark_mote", 2.0));
        VFXRegistry.register(VFXProfile.particle(id("vfx.combat.balance_hit"), "balance_spark", 3.0));
        VFXRegistry.register(VFXProfile.particle(id("vfx.combat.default_hit"), "crit", 1.5));

        VFXRegistry.register(VFXProfile.builder().id(id("vfx.screen.balance_break"))
                .category(VFXCategory.SCREEN).priority(VFXPriority.CRITICAL)
                .screenPreset("balance_break").durationTicks(20).build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.screen.enraged"))
                .category(VFXCategory.SCREEN).priority(VFXPriority.HIGH)
                .screenPreset("enraged_red").durationTicks(60).addTag("enraged").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.screen.godlike"))
                .category(VFXCategory.SCREEN).priority(VFXPriority.HIGH)
                .screenPreset("godlike_presence").durationTicks(100).addTag("boss").build());

        VFXRegistry.register(VFXProfile.camera(id("vfx.camera.boss_slam"), "boss_slam", 12));
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.camera.enraged"))
                .category(VFXCategory.CAMERA).priority(VFXPriority.HIGH)
                .cameraPreset("enraged").durationTicks(40).addTag("enraged").build());
        VFXRegistry.register(VFXProfile.camera(id("vfx.camera.light_shake"), "light_shake", 6));

        VFXRegistry.register(VFXProfile.builder().id(id("vfx.world.blood_moon"))
                .category(VFXCategory.WORLD).priority(VFXPriority.LOW)
                .shaderPreset("blood_moon").radius(128.0).loop(true).durationTicks(200)
                .addTag("event").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.world.divine_storm"))
                .category(VFXCategory.WORLD).priority(VFXPriority.LOW)
                .shaderPreset("divine_light").radius(96.0).loop(true).durationTicks(200)
                .addTag("event").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.world.corruption"))
                .category(VFXCategory.WORLD).priority(VFXPriority.LOW)
                .shaderPreset("corruption_spread").radius(80.0).loop(true).durationTicks(200)
                .addTag("event").build());

        VFXRegistry.register(VFXProfile.builder().id(id("vfx.loot.beam"))
                .category(VFXCategory.PARTICLE).priority(VFXPriority.NORMAL)
                .particlePreset("firework").radius(1.5).durationTicks(10)
                .addTag("loot").build());
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.codex.glow"))
                .category(VFXCategory.PARTICLE).priority(VFXPriority.LOW)
                .particlePreset("enchant").radius(1.0).durationTicks(8)
                .addTag("codex_discovery").build());

        // Encounter area
        VFXRegistry.register(VFXProfile.builder().id(id("vfx.area.encounter"))
                .category(VFXCategory.AREA).priority(VFXPriority.NORMAL)
                .particlePreset("arena").radius(24.0).loop(true).durationTicks(100)
                .addTag("encounter").build());
    }

    // ===== COMBAT FEEL =====

    private static void registerCombatFeelProfiles() {
        CombatFeelRegistry.register(CombatFeelProfile.hitStop(id("feel.hitstop.light"), 0.3f, 2));
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.hitstop.default"))
                .category(CombatFeelCategory.HIT_STOP).priority(CombatFeelPriority.NORMAL)
                .durationTicks(3).strength(0.5f).addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.hitStop(id("feel.hitstop.heavy"), 0.7f, 5));
        CombatFeelRegistry.register(CombatFeelProfile.hitStop(id("feel.hitstop.crit"), 1.0f, 8));

        CombatFeelRegistry.register(CombatFeelProfile.camera(id("feel.camera.light"), 0.2f, 4));
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.camera.default"))
                .category(CombatFeelCategory.CAMERA_IMPULSE).priority(CombatFeelPriority.NORMAL)
                .durationTicks(6).strength(0.4f).addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.camera(id("feel.camera.heavy"), 0.7f, 8));

        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.spark.holy"))
                .category(CombatFeelCategory.HIT_SPARK).priority(CombatFeelPriority.NORMAL)
                .durationTicks(4).strength(0.5f).radius(1.5).preset("holy").addTag("holy").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.spark.dark"))
                .category(CombatFeelCategory.HIT_SPARK).priority(CombatFeelPriority.NORMAL)
                .durationTicks(4).strength(0.5f).radius(1.5).preset("dark").addTag("dark").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.spark.default"))
                .category(CombatFeelCategory.HIT_SPARK).priority(CombatFeelPriority.NORMAL)
                .durationTicks(4).strength(0.6f).radius(2.0).preset("metal").addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.spark.boss"))
                .category(CombatFeelCategory.HIT_SPARK).priority(CombatFeelPriority.HIGH)
                .durationTicks(6).strength(0.8f).radius(3.0).preset("boss").addTag("boss").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.spark.godlike"))
                .category(CombatFeelCategory.HIT_SPARK).priority(CombatFeelPriority.CRITICAL)
                .durationTicks(8).strength(1.0f).radius(4.0).preset("godlike").addTag("godlike").build());

        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.trail.default"))
                .category(CombatFeelCategory.WEAPON_TRAIL).priority(CombatFeelPriority.LOW)
                .durationTicks(6).strength(0.5f).followEntity(true).preset("single_slash")
                .addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.trail.greatsword"))
                .category(CombatFeelCategory.WEAPON_TRAIL).priority(CombatFeelPriority.LOW)
                .durationTicks(8).strength(0.8f).followEntity(true).preset("greatsword").build());

        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.impact.default"))
                .category(CombatFeelCategory.GROUND_IMPACT).priority(CombatFeelPriority.HIGH)
                .durationTicks(10).strength(0.6f).radius(3.0).addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.impact.enraged"))
                .category(CombatFeelCategory.GROUND_IMPACT).priority(CombatFeelPriority.CRITICAL)
                .durationTicks(12).strength(0.9f).radius(6.0).addTag("enraged").build());

        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.dodge.default"))
                .category(CombatFeelCategory.PERFECT_DODGE).priority(CombatFeelPriority.HIGH)
                .durationTicks(12).strength(0.8f).addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.parry.default"))
                .category(CombatFeelCategory.PERFECT_PARRY).priority(CombatFeelPriority.HIGH)
                .durationTicks(10).strength(0.7f).addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.kill.default"))
                .category(CombatFeelCategory.KILL_IMPACT).priority(CombatFeelPriority.CRITICAL)
                .durationTicks(20).strength(1.0f).addTag("default").build());
        CombatFeelRegistry.register(CombatFeelProfile.builder().id(id("feel.execution.default"))
                .category(CombatFeelCategory.EXECUTION).priority(CombatFeelPriority.EXECUTION)
                .durationTicks(40).strength(1.0f).interruptible(false).addTag("default").build());
    }

    // ===== UI =====

    private static void registerUIProfiles() {
        UIRegistry.register(UIProfile.builder().id(id("ui.boss.health_bar"))
                .category(UICategory.BOSS).priority(UIPriority.NORMAL)
                .anchor("top_center").persistent(true).layer(5).addTag("health_bar").build());
        UIRegistry.register(UIProfile.builder().id(id("ui.boss.phase_banner"))
                .category(UICategory.BOSS).priority(UIPriority.HIGH)
                .anchor("center").durationTicks(60).layer(15).addTag("phase_banner").build());

        UIRegistry.register(UIProfile.builder().id(id("ui.toast.loot"))
                .category(UICategory.TOAST).priority(UIPriority.LOW)
                .durationTicks(60).anchor("top_right").layer(10).addTag("loot").build());
        UIRegistry.register(UIProfile.builder().id(id("ui.toast.codex"))
                .category(UICategory.TOAST).priority(UIPriority.LOW)
                .durationTicks(80).anchor("top_right").layer(10).addTag("codex_discovery").build());
        UIRegistry.register(UIProfile.builder().id(id("ui.toast.world_event"))
                .category(UICategory.TOAST).priority(UIPriority.NORMAL)
                .durationTicks(100).anchor("top_center").layer(10).addTag("world_event").build());
        UIRegistry.register(UIProfile.toast(id("ui.toast.success"), 60));
        UIRegistry.register(UIProfile.toast(id("ui.toast.failure"), 60));

        UIRegistry.register(UIProfile.builder().id(id("ui.overlay.balance_break"))
                .category(UICategory.OVERLAY).priority(UIPriority.CRITICAL)
                .durationTicks(20).fullscreen(true).layer(30).addTag("enraged").build());
        UIRegistry.register(UIProfile.overlay(id("ui.overlay.death"), 40));

        UIRegistry.register(UIProfile.builder().id(id("ui.hud.encounter"))
                .category(UICategory.HUD).priority(UIPriority.LOW)
                .anchor("top_center").persistent(true).layer(0).addTag("encounter").build());
        UIRegistry.register(UIProfile.builder().id(id("ui.hud.presence"))
                .category(UICategory.HUD).priority(UIPriority.LOW)
                .anchor("top_right").persistent(true).layer(0).addTag("presence").build());
        UIRegistry.register(UIProfile.builder().id(id("ui.hud.subtitle"))
                .category(UICategory.HUD).priority(UIPriority.LOW)
                .anchor("bottom_center").persistent(true).layer(0).addTag("subtitle").build());
        UIRegistry.register(UIProfile.builder().id(id("ui.hud.combat_decision"))
                .category(UICategory.COMBAT).priority(UIPriority.NORMAL)
                .anchor("center_right").durationTicks(40).layer(10).addTag("decision").build());
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(Duality.MOD_ID, path);
    }
}
