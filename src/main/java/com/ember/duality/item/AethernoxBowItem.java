package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.aethernox.AethernoxVfxPacket;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.alignment.DualityStateResolver;
import com.ember.duality.capability.PlayerDualityData;
import com.ember.duality.equipment.EquipmentRarity;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.state.DualityState;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Aethernox Bow — Legendary bow built around one projectile per release.
 *
 * <h2>Why it is one projectile</h2>
 *
 * <p>This bow used to answer a release with a volley: three arrows at Stage 1, five as Aethernox
 * Resonant, each weightless, each pre-critted, each at {@code baseDamage 6.0} and {@code velocity 3.2},
 * on a ten-tick cooldown, spending no ammunition and requiring no draw at all. Vanilla resolves an
 * arrow's damage as {@code ceil(speed * baseDamage)} plus a crit roll, so that was 20-31 per arrow —
 * 60-93 per tap, 100-155 as Resonant, twice a second, at any range, forever. A fully drawn vanilla bow
 * deals 6-10. The hit handler also cleared the target's invulnerability window so that none of the
 * volley was wasted, and {@code setNoGravity(true)} meant no arc to lead and no falloff to respect.
 *
 * <p>The volley was not overtuned, it was the wrong mechanic: tapping was strictly better than charging,
 * so the charge window, the three release profiles and the whole forge ladder were decoration on a
 * machine gun. Lowering the damage, lengthening the cooldown or dropping an arrow would have left that
 * intact. So the volley is gone, and the bow is strong through the six things a volley cannot express:
 *
 * <ul>
 *   <li><b>Charge</b> — damage follows vanilla's own draw curve over this bow's window, and vanilla's
 *       own {@code power < 0.1} floor means a tap now produces nothing whatsoever.</li>
 *   <li><b>Precision</b> — one bolt, with gravity, tighter spread than a vanilla bow. It can miss.</li>
 *   <li><b>State identity</b> — the bolt spends its release placing a mark, not dealing damage. Light
 *       places Judgement, dark places Void, and balanced alternates so it holds both.</li>
 *   <li><b>Progression</b> — bolts build marks, the charged skill spends them. Neither half is the
 *       weapon on its own.</li>
 *   <li><b>Controlled burst</b> — the payoff is one aimed skill on a real cooldown, and its size is
 *       decided by the board the player built beforehand.</li>
 *   <li><b>Utility</b> — Judgement brands, Execution corrupts and detonates, Equilibrium reconciles.</li>
 * </ul>
 *
 * <h2>Which profile is live</h2>
 *
 * <p>Decided by the player's alignment <em>equipment</em>, read through {@link AlignmentManager}, and
 * only falling back to the relic's {@link DualityState} when the player carries no alignment gear at
 * all. That order matters: {@link AlignmentManager#getDominance} answers {@code BALANCED} for a player
 * wearing nothing, so reading dominance first would hand a brand new player the Equilibrium skill on
 * their first charged shot.
 *
 * <p>Three forge stages, tracked on the stack by {@link LegendaryStage}: the bow as crafted, Aethernox
 * Resonant (faster draw, harder bolts, more brand targets), and Aethernox Eternal (a second discharge
 * and a lingering field). An untagged bow is Stage 1.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public class AethernoxBowItem extends BowItem {

    // ═══════════════════════════════════════════
    // CHARGE
    // ═══════════════════════════════════════════

    /**
     * Full-draw threshold, in ticks. 27 ticks is 1.35 seconds, and this constant is the only place that
     * number lives — the {@code pull} model predicate divides the live draw by it (see
     * {@link #drawProgress}) and the tooltip prints it, so the model, the code and the text cannot drift
     * apart. Aethernox Resonant tightens it to 22 ticks (1.10s).
     */
    public static final int CHARGE_TICKS = 27;
    public static final int CHARGE_TICKS_RESONANT = 22;

    /**
     * Vanilla's own minimum-release rule, from {@link BowItem#releaseUsing}: below a tenth of full
     * power, nothing is fired and nothing is spent. This single line is what ends tap-firing — a
     * four-tick flick is now the shortest release that produces a projectile at all, and it produces a
     * two-damage one.
     */
    private static final float MIN_RELEASE_POWER = 0.1f;

    // ═══════════════════════════════════════════
    // AETHER BOLT — the normal release
    // ═══════════════════════════════════════════

    /**
     * The bolt is the setup, not the kill. Its damage is deliberately close to a vanilla bow's so that
     * spamming it is never the answer; what it is actually for is placing one mark for the charged skill
     * to spend.
     */
    private static final double BOLT_BASE_DAMAGE = 3.2;

    /** Same speed a fully drawn vanilla bow gives its arrow, so a bolt reads as an arrow, not a laser. */
    private static final float BOLT_VELOCITY = 3.0f;

    /** Tighter than the vanilla bow's 1.0: precision is what this bow trades projectile count for. */
    private static final float BOLT_INACCURACY = 0.4f;

    /**
     * Draw fraction at which a bolt crits. Vanilla crits only at exactly full draw, which a bolt can
     * never reach — full draw fires the charged skill instead — so the reward sits just below it.
     */
    private static final float BOLT_CRIT_POWER = 0.9f;

    // ═══════════════════════════════════════════
    // CHARGED SKILLS
    // ═══════════════════════════════════════════

    /** One speed for all three charged shots; they differ in what they do, not in how fast they fly. */
    private static final float CHARGED_VELOCITY = 3.5f;

    /**
     * Divine Judgement: one lance, through up to {@code LANCE_PIERCE + 1} bodies.
     *
     * <p>Down 0.5 alongside the {@link #COOLDOWN_CHARGED} cut. The recharge is what a player feels;
     * the base is what the ceiling is made of, and paying for a 1.32x faster cycle out of the base
     * keeps the sustained number honest without making the weapon feel slower to use.
     */
    private static final double LANCE_BASE_DAMAGE = 4.5;
    private static final int LANCE_PIERCE = 2;
    /** Damage the lance gains per Judgement mark it spends. */
    private static final float JUDGEMENT_PER_MARK = 0.35f;
    /** How far the lance's impact brands, and how many hostiles it may brand. */
    private static final double BRAND_RADIUS = 8.0;
    private static final int BRAND_TARGETS = 5;
    private static final int BRAND_TARGETS_RESONANT = 7;

    /** Abyssal Execution: one heavy bolt, then the corruption it left detonates. Down 0.5, see LANCE. */
    private static final double EXECUTION_BASE_DAMAGE = 5.0;
    private static final int EXECUTION_PIERCE = 1;
    /** Ticks between the bolt landing and the detonation. Long enough to keep bolting into it. */
    private static final int EXECUTION_DELAY = 40;
    private static final float EXECUTION_PER_MARK = 4.0f;
    /** The execution half: at zero remaining health the detonation is worth this much again. */
    private static final float EXECUTION_MISSING_HEALTH_SCALE = 1.0f;

    /** Equilibrium: one bolt that reconciles the two marks instead of a third kind. Down 0.5, see LANCE. */
    private static final double EQUILIBRIUM_BASE_DAMAGE = 4.0;
    private static final int EQUILIBRIUM_PIERCE = 0;
    /** Consolation when there was nothing to reconcile, so a mistimed Equilibrium is not a dead shot. */
    private static final float EQUILIBRIUM_UNMARKED_MULT = 1.25f;
    /**
     * Damage the collapse is worth per mark spent.
     *
     * <p>Lower per mark than {@link #JUDGEMENT_PER_MARK} works out to, but higher for the cycle as a whole,
     * because Equilibrium spends both currencies at once: reaching a full board costs a balanced player six
     * bolts where a Holy player needs three, and it needs the alignment loadout on top. Paying less for the
     * whole cycle as well would make the hardest setup in the weapon the weakest payoff.
     */
    private static final float RECONCILE_PER_MARK = 5.5f;
    /** Share of the collapse that lands regardless of how even the two marks were. */
    private static final float RECONCILE_FLOOR = 0.5f;

    /** Added to every base damage per forge stage above the first. */
    private static final double STAGE_DAMAGE_STEP = 0.6;

    // ═══════════════════════════════════════════
    // MARKS, COOLDOWNS, RANGES
    // ═══════════════════════════════════════════

    private static final int MAX_MARKS = 3;
    private static final int MARK_DURATION = 300;

    /** Long enough to stop a double release, short enough that the draw is the real pacing. */
    private static final int COOLDOWN_BOLT = 4;
    /**
     * The burst's actual recharge: 1.25 seconds, and it is the only thing on a real timer.
     *
     * <p>Not to be confused with {@link #CHARGE_TICKS}, which is the draw the shot has to be held
     * through before it counts as charged at all. The two are consecutive, not concurrent —
     * {@link #use} refuses to begin a draw while the cooldown runs — so a charged cycle costs
     * {@code COOLDOWN_CHARGED + chargeTicks(stack)} and the recharge is the smaller half of it.
     *
     * <p>Cut from 40. At max forge that takes a charged cycle from 62 ticks to 47, a 1.32x rate
     * increase, and left at the old base damages it would have put sustained Holy output at ~22.1
     * damage per second. Against Eclipse Blade — this repository's Legendary melee benchmark — that
     * was the wrong side of the line for a weapon that fights at range: the blade sat at 21.6 when
     * this cut was made. So the three charged base damages came down 0.5 apiece, which lands the same
     * rotation at ~20.0: a real gain on the old 17.7. Base forge, which has neither the echo nor the
     * field, goes 6.9 to 7.9.
     *
     * <p>The blade has since been raised to ~24.8, so 22.1 would no longer overtake it and that
     * particular argument for the trim has expired. The trim is kept anyway, and for a stated reason
     * rather than by inertia: at 20.0 the bow gives up 19% of the melee Legendary's output for never
     * having to be in range of what it kills, and at 22.1 it would give up 11% — a margin one
     * enchantment erases. The gap is the price of range, and the trim is what keeps it a price.
     *
     * <p>So the rate rises 32% while the output rises 13% at max forge and 15% at base forge. That
     * gap is the point rather than a shortfall: the trim is paid out of the ceiling, where a ranged
     * legendary closing on a melee one was the actual problem, and not out of how often the weapon
     * gets to do the thing it is for. Every figure here is derived from the constants and pinned by
     * {@code AethernoxBowChargedCadenceTest}.
     */
    private static final int COOLDOWN_CHARGED = 25;

    /** How far the charged skills look for a target, and how tight the aim cone is. */
    private static final double CHAIN_RANGE = 20.0;
    /** cos(28 degrees). Wide enough to be usable at range, narrow enough to be a shot you lined up. */
    private static final double AIM_CONE_COS = 0.88;

    /** Mark VFX refresh and ghost-arrow sweep interval, in ticks. */
    private static final int SWEEP_INTERVAL = 10;
    /** Arrows are swept after this long so none linger as ghosts. */
    private static final int ARROW_LIFETIME_TICKS = 120;

    // ═══════════════════════════════════════════
    // AETHERNOX ETERNAL
    // ═══════════════════════════════════════════

    /**
     * Delay before the second discharge, in ticks.
     *
     * <p>Longer than the 20-tick invulnerability window a hit opens, because the echo is a projectile
     * rather than scheduled damage: at the old eight ticks it reached a target that was still immune to
     * it and landed for nothing.
     */
    private static final int SECOND_DISCHARGE_DELAY = 24;
    private static final float SECOND_DISCHARGE_MULT = 0.6f;

    private static final int FIELD_PULSES = 6;
    private static final int FIELD_PULSE_INTERVAL = 10;
    private static final double FIELD_RADIUS = 5.0;
    private static final float FIELD_PULSE_DAMAGE = 1.5f;
    /** Where the field lands when the charged shot had no target to anchor it to. */
    private static final double FIELD_ANCHOR_DISTANCE = 6.0;

    /**
     * Which field pulse train is the live one, per player.
     *
     * <p>A field runs {@code FIELD_PULSES * FIELD_PULSE_INTERVAL} = 60 ticks, and at max forge a
     * charged cycle is 47, so consecutive shots overlap. Each pulse clears the victim's
     * invulnerability frames on purpose — that is what lets one field land six times instead of
     * once — which means two overlapping trains do not merge into a longer field, they double the
     * damage rate. The generation counter is what makes a second charged shot <em>refresh</em> the
     * field: the older train sees it no longer owns the number and stops.
     *
     * <p>Server-side only, keyed by player UUID, and removed when the newest train finishes, which
     * is the same shape as the reaction state managers.
     */
    private static final Map<UUID, Long> FIELD_GENERATION = new ConcurrentHashMap<>();

    /** Lightweight live-arrow list driving throttled 10Hz comet trails and expiry with zero idle world scans. */
    private static final List<WeakReference<AbstractArrow>> TRACKED_ARROWS = new java.util.ArrayList<>();

    private static void sendVfx(ServerLevel level, double x, double y, double z, AethernoxVfxPacket pkt) {
        ModNetwork.CHANNEL.send(
                PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(x, y, z, 64.0, level.dimension())),
                pkt);
    }

    private static void trackArrow(AbstractArrow arrow) {
        if (TRACKED_ARROWS.size() < 64) {
            TRACKED_ARROWS.add(new WeakReference<>(arrow));
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || TRACKED_ARROWS.isEmpty()) return;
        java.util.Iterator<WeakReference<AbstractArrow>> it = TRACKED_ARROWS.iterator();
        while (it.hasNext()) {
            AbstractArrow arrow = it.next().get();
            if (arrow == null || arrow.isRemoved() || arrow.onGround() || !(arrow.level() instanceof ServerLevel level)) {
                it.remove();
                continue;
            }
            if (arrow.getPersistentData().getBoolean(TAG_ARROW)
                    && level.getGameTime() >= arrow.getPersistentData().getLong(TAG_EXPIRE)) {
                arrow.discard();
                it.remove();
                continue;
            }
            if ((arrow.tickCount & 1) != 0) continue;
            String shot = arrow.getPersistentData().getString(TAG_SHOT);
            double x = arrow.getX(), y = arrow.getY(), z = arrow.getZ();
            switch (shot) {
                case SHOT_BOLT_LIGHT -> level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.02, 0.02, 0.02, 0.0);
                case SHOT_BOLT_VOID -> level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 1, 0.02, 0.02, 0.02, 0.0);
                case SHOT_LANCE -> level.sendParticles(ParticleTypes.END_ROD, x, y, z, 2, 0.04, 0.04, 0.04, 0.01);
                case SHOT_EXECUTION -> level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 2, 0.04, 0.04, 0.04, 0.01);
                case SHOT_EQUILIBRIUM -> {
                    boolean flip = ((arrow.tickCount >> 1) & 1) == 0;
                    level.sendParticles(flip ? ParticleTypes.END_ROD : ParticleTypes.SOUL_FIRE_FLAME,
                            x, y, z, 2, 0.05, 0.05, 0.05, 0.01);
                }
                default -> {}
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        TRACKED_ARROWS.clear();
        FIELD_GENERATION.clear();
    }

    // ═══════════════════════════════════════════
    // NBT KEYS
    // ═══════════════════════════════════════════

    // Arrow identity. TAG_ARROW is what AethernoxProjectileHandler reads to pin an Enderman, and what
    // the ghost sweep collects on; TAG_EXPIRE is an absolute game time rather than a countdown so the
    // sweep cannot decrement one arrow once per online player. TAG_STAGE travels on the arrow rather
    // than being read off the player's hand on impact, because the bow can be put away mid-flight.
    public static final String TAG_ARROW = "aethernox_arrow";
    public static final String TAG_EXPIRE = "aethernox_expire";
    public static final String TAG_SHOT = "aethernox_shot";
    public static final String TAG_STAGE = "aethernox_stage";

    /** Which mark a balanced bolt places next. Lives on the bow, so it travels with the weapon. */
    public static final String TAG_ALTERNATE = "duality_bow_alternate";

    public static final String SHOT_BOLT_LIGHT = "bolt_light";
    public static final String SHOT_BOLT_VOID = "bolt_void";
    public static final String SHOT_LANCE = "judgement_lance";
    public static final String SHOT_EXECUTION = "abyssal_execution";
    public static final String SHOT_EQUILIBRIUM = "equilibrium";

    /** The two currencies. Every state trades in these; none of them has a third of its own. */
    private static final String MARK_LIGHT = "duality_light_chain";
    private static final String MARK_VOID = "duality_void_mark";
    private static final String KEY_MARKS_BY_OWNER = "duality_aethernox_marks_by_owner";
    private static final String KEY_EXPIRE = "_expire";

    /**
     * The three release profiles, each carrying its own charged shot. Wider than {@link DualityState},
     * which has no balanced side.
     */
    enum BowState {
        HOLY(SHOT_LANCE, LANCE_BASE_DAMAGE, LANCE_PIERCE),
        UNHOLY(SHOT_EXECUTION, EXECUTION_BASE_DAMAGE, EXECUTION_PIERCE),
        BALANCED(SHOT_EQUILIBRIUM, EQUILIBRIUM_BASE_DAMAGE, EQUILIBRIUM_PIERCE);

        private final String shot;
        private final double baseDamage;
        private final int pierce;

        BowState(String shot, double baseDamage, int pierce) {
            this.shot = shot;
            this.baseDamage = baseDamage;
            this.pierce = pierce;
        }
    }

    public AethernoxBowItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant().durability(2048));
    }

    // ═══════════════════════════════════════════
    // STAGE-DEPENDENT NUMBERS
    // ═══════════════════════════════════════════

    /** Ticks of draw needed for the charged skill. */
    public static int chargeTicks(ItemStack stack) {
        return LegendaryStage.of(stack) >= LegendaryStage.STAGE_ADVANCED
                ? CHARGE_TICKS_RESONANT : CHARGE_TICKS;
    }

    /**
     * Draw progress in {@code [0,1]} — the single value the charged-shot check and the {@code pull}
     * model predicate both read.
     *
     * @param drawTicks ticks the bow has been held, i.e. {@code getUseDuration() - remainingTicks}
     */
    public static float drawProgress(ItemStack stack, int drawTicks) {
        return Mth.clamp((float) drawTicks / chargeTicks(stack), 0.0f, 1.0f);
    }

    /**
     * Vanilla's draw curve, taken over this bow's charge window rather than a fixed 20 ticks.
     *
     * <p>{@link BowItem#getPowerForTime} divides by 20. Aethernox arms at {@link #CHARGE_TICKS} and
     * Resonant at {@link #CHARGE_TICKS_RESONANT}, so the curve is applied to {@link #drawProgress}
     * instead: Resonant reaches full power sooner rather than overshooting the top of the curve.
     */
    private static float releasePower(float draw) {
        return (draw * draw + draw * 2.0f) / 3.0f;
    }

    /** Extra base damage from the forge ladder. Stage 1 adds nothing. */
    private static double stageBonus(int stage) {
        return (stage - LegendaryStage.STAGE_BASE) * STAGE_DAMAGE_STEP;
    }

    /** How many hostiles a Judgement Lance impact may brand. Resonant reaches further across the field. */
    private static int brandTargets(int stage) {
        return stage >= LegendaryStage.STAGE_ADVANCED ? BRAND_TARGETS_RESONANT : BRAND_TARGETS;
    }

    // ═══════════════════════════════════════════
    // STATE RESOLUTION
    // ═══════════════════════════════════════════

    /**
     * The live release profile.
     *
     * <p>Alignment equipment decides first, and only when the player is actually wearing some: an empty
     * loadout reads {@code {0,0,0}} from {@link AlignmentManager#getItemCounts}, and dominance would
     * answer {@code BALANCED} for it. Falling through to the relic's two-sided state instead is what
     * keeps Equilibrium something a player builds toward rather than something they get by owning
     * nothing.
     *
     * <p>That rule now lives in {@link DualityStateResolver}, unchanged, because Eclipse Armor reacts to
     * the same three states and a second copy would be a second chance for the bow and the armour to
     * disagree about what the player is. This method is the {@link BowState} projection of it.
     */
    static BowState resolveState(Player player) {
        return switch (DualityStateResolver.resolve(player)) {
            case LIGHT -> BowState.HOLY;
            case DARK -> BowState.UNHOLY;
            case BALANCED -> BowState.BALANCED;
        };
    }

    // ═══════════════════════════════════════════
    // USE / RELEASE
    // ═══════════════════════════════════════════

    /**
     * Starts the draw whether or not the player carries ammunition — Eternal Quiver conjures a bolt for
     * an empty quiver, so vanilla's "no arrows, no draw" check does not apply here.
     */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        // Draw cue, so the player hears the bow wake up rather than only seeing the model bend.
        if (!level.isClientSide) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.AETHERNOX_DRAW.get(), SoundSource.PLAYERS, 0.7f, 1.0f);
        }
        return InteractionResultHolder.consume(stack);
    }

    /**
     * Charge-state feedback: one chime on the tick the draw completes, not once per tick after it.
     *
     * <p>Gated on the exact tick so the cue fires once no matter how long the player keeps holding. This
     * is the bow's only "the skill is armed" tell, and it matters more now than it did — full draw is
     * what decides which of the two release tiers the player gets.
     */
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingTicks) {
        super.onUseTick(level, entity, stack, remainingTicks);
        if (level.isClientSide) return;
        int drawn = getUseDuration(stack) - remainingTicks;
        int threshold = chargeTicks(stack);

        // Subtle mid-draw harmonic tension cue so charging feels tactile and alive.
        if (drawn == threshold / 2) {
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.30f, 1.15f);
            return;
        }
        if (drawn != threshold) return;

        level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                ModSounds.AETHERNOX_CHARGE_READY.get(), SoundSource.PLAYERS, 0.85f, 1.0f);
        if (level instanceof ServerLevel serverLevel && entity instanceof Player player) {
            spawnDrawRing(serverLevel, player, resolveState(player));
            sendVfx(serverLevel, player.getX(), player.getY() + 0.9, player.getZ(),
                    AethernoxVfxPacket.point(AethernoxVfxPacket.KIND_DRAW_READY,
                            player.getX(), player.getY() + 0.9, player.getZ(),
                            resolveState(player).ordinal(), 3, LegendaryStage.of(stack)));
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (level.isClientSide) return;
        if (!(entity instanceof Player player)) return;
        if (player.getCooldowns().isOnCooldown(this)) return;

        float draw = drawProgress(stack, getUseDuration(stack) - timeLeft);
        float power = releasePower(draw);
        // Nothing is fired, nothing is spent and no cooldown is taken: a flick of the button is not a
        // shot. The bow used to fire a full volley for a single tick of draw.
        if (power < MIN_RELEASE_POWER) return;

        boolean charged = draw >= 1.0f;
        BowState state = resolveState(player);

        ItemStack quiver = player.getProjectile(stack);
        ItemStack ammo = quiver.isEmpty() ? null : quiver;

        if (charged) {
            fireCharged(level, player, stack, state, ammo);
        } else {
            fireBolt(level, player, stack, state, ammo, power);
        }

        // Eternal Quiver spends nothing it conjured and nothing plain; anything carrying a payload of
        // its own is paid for. See isFreeAmmo.
        if (ammo != null && !isFreeAmmo(ammo) && !player.getAbilities().instabuild) {
            ammo.shrink(1);
            if (ammo.isEmpty()) {
                player.getInventory().removeItem(ammo);
            }
        }

        player.getCooldowns().addCooldown(this, charged ? COOLDOWN_CHARGED : COOLDOWN_BOLT);
        stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(player.getUsedItemHand()));
    }

    /**
     * True when Eternal Quiver may fire this stack without spending it.
     *
     * <p>The test is the one {@link ArrowItem#isInfinite} uses — {@code getClass() == ArrowItem.class} —
     * minus its Infinity requirement, because Eternal Quiver <em>is</em> this bow's Infinity. Vanilla
     * draws the line exactly there so that a tipped or spectral arrow, which carries a payload of its
     * own, still has to be paid for. This bow used to spend nothing at all while firing three to five
     * arrows built from the carried stack, which made one tipped arrow an endless source of its potion,
     * applied up to five times per release.
     */
    private static boolean isFreeAmmo(ItemStack ammo) {
        return ammo.getItem().getClass() == ArrowItem.class;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    // ═══════════════════════════════════════════
    // AETHER BOLT
    // ═══════════════════════════════════════════

    /**
     * One bolt, along the player's own aim, with gravity and draw-scaled speed.
     *
     * <p>Damage comes out of vanilla's {@code ceil(speed * baseDamage)}, so scaling the speed by the
     * draw curve is what makes charging matter: a quarter-drawn bolt is worth about a fifth of a nearly
     * full one, and the shortest legal release is worth two points of damage.
     */
    private void fireBolt(Level level, Player player, ItemStack bow, BowState state,
                          @Nullable ItemStack ammo, float power) {
        AbstractArrow bolt = buildArrow(level, player, bow, ammo, boltShot(bow, state), boltBaseDamage(bow));
        if (power >= BOLT_CRIT_POWER) {
            bolt.setCritArrow(true);
        }
        bolt.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f,
                power * BOLT_VELOCITY, BOLT_INACCURACY);
        level.addFreshEntity(bolt);

        // Vanilla's release pitch rises with the draw; near-full bolts add a crisp harmonic glint.
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARROW_SHOOT,
                SoundSource.PLAYERS, 1.0f,
                1.0f / (level.getRandom().nextFloat() * 0.4f + 1.2f) + power * 0.5f);
        if (power >= BOLT_CRIT_POWER) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 0.35f, 1.85f);
        }
    }

    private static double boltBaseDamage(ItemStack bow) {
        return BOLT_BASE_DAMAGE + stageBonus(LegendaryStage.of(bow));
    }

    /**
     * Which mark the next bolt places.
     *
     * <p>Holy and Unholy each own one currency. Balanced owns both and alternates, which is what gives
     * its charged skill something to reconcile — and what the bow's own lore promises when it says it
     * answers with both. The flip is stored on the bow's stack, so it survives being put down and
     * travels with the weapon the way its forge stage does.
     */
    private static String boltShot(ItemStack bow, BowState state) {
        return switch (state) {
            case HOLY -> SHOT_BOLT_LIGHT;
            case UNHOLY -> SHOT_BOLT_VOID;
            case BALANCED -> {
                CompoundTag tag = bow.getOrCreateTag();
                boolean voidNext = tag.getBoolean(TAG_ALTERNATE);
                tag.putBoolean(TAG_ALTERNATE, !voidNext);
                yield voidNext ? SHOT_BOLT_VOID : SHOT_BOLT_LIGHT;
            }
        };
    }

    // ═══════════════════════════════════════════
    // CHARGED RELEASE — the three skills
    // ═══════════════════════════════════════════

    /**
     * One aimed shot, then — for Aethernox Eternal only — an echo of it and a lingering field. The
     * profile has already been resolved, so {@code BALANCED} reaching here means the player genuinely
     * holds balanced alignment gear.
     */
    private void fireCharged(Level level, Player player, ItemStack bow, BowState state, @Nullable ItemStack ammo) {
        launchChargedShot(level, player, bow, state, ammo, 1.0f, null);

        playReleaseSound(level, player, state);
        if (level instanceof ServerLevel serverLevel) {
            int stage = LegendaryStage.of(bow);
            spawnReleaseVfx(serverLevel, player, state, stage);
            Vec3 muzzle = player.getEyePosition().add(player.getLookAngle().scale(1.55)).add(0.0, -0.22, 0.0);
            sendVfx(serverLevel, muzzle.x, muzzle.y, muzzle.z,
                    AethernoxVfxPacket.point(AethernoxVfxPacket.KIND_RELEASE_BURST,
                            muzzle.x, muzzle.y, muzzle.z, state.ordinal(), 3, stage));
        }

        if (LegendaryStage.of(bow) >= LegendaryStage.STAGE_ABSOLUTE && level instanceof ServerLevel serverLevel) {
            scheduleSecondDischarge(serverLevel, player, bow, state);
            LivingEntity anchorTarget = nearestAimed(player);
            Vec3 anchor = anchorTarget == null
                    ? player.position().add(player.getLookAngle().scale(FIELD_ANCHOR_DISTANCE))
                    : anchorTarget.position();
            scheduleField(serverLevel, player, state, anchor);
        }
    }

    /**
     * Builds and launches the state's charged shot.
     *
     * @param mult   damage scale, below 1 for the Eternal echo
     * @param toward the entity to fire at, or {@code null} to fire along the player's own aim. The
     *               player aimed the first shot themselves; the echo arrives later and re-acquires, so
     *               it cannot be left pointing where the player used to be looking.
     */
    private void launchChargedShot(Level level, Player player, ItemStack bow, BowState state,
                                   @Nullable ItemStack ammo, float mult, @Nullable LivingEntity toward) {
        double damage = (state.baseDamage + stageBonus(LegendaryStage.of(bow))) * mult;
        AbstractArrow shot = buildArrow(level, player, bow, ammo, state.shot, damage);
        // Weightless and pre-critted, unlike a bolt: these are the bow's conjured light and void, and
        // the commitment of a full draw is what buys the player a shot that does not have to be led.
        shot.setNoGravity(true);
        shot.setCritArrow(true);
        shot.setPierceLevel((byte) state.pierce);

        if (toward == null) {
            shot.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0f, CHARGED_VELOCITY, 0.0f);
        } else {
            Vec3 origin = player.getEyePosition();
            shot.setPos(origin.x, origin.y, origin.z);
            shot.shoot(toward.getX() - origin.x,
                    toward.getY(0.5) - origin.y,
                    toward.getZ() - origin.z,
                    CHARGED_VELOCITY, 0.0f);
        }
        level.addFreshEntity(shot);
    }

    /**
     * Aethernox Eternal's second discharge — re-aimed on arrival, so it cannot fire at a corpse.
     *
     * <p>Always a conjured arrow, never the player's ammunition: the echo is the bow's own power, and
     * routing the carried stack through it would apply a tipped arrow's potion a second time off a
     * single arrow. It is also fired at base density rather than Eternal's, so it reads as an echo of
     * the discharge and not a second one at full weight.
     */
    private void scheduleSecondDischarge(ServerLevel level, Player player, ItemStack bow, BowState state) {
        MinecraftServer server = level.getServer();
        if (server == null) return;
        server.tell(new TickTask(server.getTickCount() + SECOND_DISCHARGE_DELAY, () -> {
            if (player.isRemoved() || player.level() != level) return;
            launchChargedShot(level, player, bow, state, null, SECOND_DISCHARGE_MULT, nearestAimed(player));
            // Echo release audio (ethereal softer tail) + 3D astral mandala burst.
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    switch (state) {
                        case HOLY -> ModSounds.AETHERNOX_HOLY_RELEASE.get();
                        case UNHOLY -> ModSounds.AETHERNOX_UNHOLY_RELEASE.get();
                        case BALANCED -> ModSounds.AETHERNOX_BALANCE_RELEASE.get();
                    }, SoundSource.PLAYERS, 0.72f, 1.22f);
            spawnReleaseVfx(level, player, state, LegendaryStage.STAGE_BASE);
            Vec3 muzzle = player.getEyePosition().add(player.getLookAngle().scale(1.55)).add(0.0, -0.22, 0.0);
            sendVfx(level, muzzle.x, muzzle.y, muzzle.z,
                    AethernoxVfxPacket.point(AethernoxVfxPacket.KIND_RELEASE_BURST,
                            muzzle.x, muzzle.y, muzzle.z, state.ordinal(), 2, LegendaryStage.STAGE_BASE));
        }));
    }

    // ═══════════════════════════════════════════
    // HIT HANDLER
    // ═══════════════════════════════════════════

    /**
     * Every Aethernox arrow lands here.
     *
     * <p>Nothing in this handler calls {@link LivingEntity#hurt} on the entity being hurt, or on any
     * other entity. Modifications to the landing hit go through {@link LivingHurtEvent#setAmount};
     * genuinely separate hits are handed to {@link #hurtLater}. Calling {@code hurt} from inside this
     * event posts a nested {@code LivingHurtEvent} while one is still in flight, which is how the
     * balanced main arrow used to run its own handler again and stack its multipliers twice.
     *
     * <p>The target's invulnerability window is no longer cleared here. It was cleared so that all
     * three to five arrows of a volley would register inside one window; with one projectile per release
     * that line only served to let two quick bolts bypass i-frames the way no vanilla bow can.
     */
    @SubscribeEvent
    public static void onArrowHit(LivingHurtEvent event) {
        if (!(event.getSource().getDirectEntity() instanceof AbstractArrow arrow)) return;
        if (!(event.getSource().getEntity() instanceof Player player)) return;

        CompoundTag data = arrow.getPersistentData();
        if (!data.getBoolean(TAG_ARROW) || !data.contains(TAG_SHOT)) return;

        LivingEntity target = event.getEntity();
        if (target.level().isClientSide) return;

        switch (data.getString(TAG_SHOT)) {
            case SHOT_BOLT_LIGHT -> onLightBolt(player, target);
            case SHOT_BOLT_VOID -> onVoidBolt(player, target);
            case SHOT_LANCE -> onJudgementLance(player, target, event, data.getInt(TAG_STAGE));
            case SHOT_EXECUTION -> onAbyssalExecution(player, target, event);
            case SHOT_EQUILIBRIUM -> onEquilibrium(player, target, event);
            default -> { /* an arrow from an older build; the base hit still applies */ }
        }
    }

    // ── BOLTS: place a mark, nothing else ──

    /**
     * The Judgement mark.
     *
     * <p>No damage of its own and none bled sideways. The volley this replaced stacked a mark and then
     * pushed a quarter of its damage into every already-marked entity within eight blocks, which made a
     * tap-fired mark an area attack in its own right and meant the light profile never needed to charge.
     */
    private static void onLightBolt(Player player, LivingEntity target) {
        addMark(target, player, MARK_LIGHT, MARK_DURATION, MAX_MARKS);
        int stacks = getMark(target, player, MARK_LIGHT);
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, MARK_DURATION, 0, false, false));
        spawnPurificationVfx(target);
        if (target.level() instanceof ServerLevel level) {
            double midY = target.getY() + Math.max(1.8, target.getBbHeight()) * 0.55;
            sendVfx(level, target.getX(), midY, target.getZ(),
                    AethernoxVfxPacket.point(AethernoxVfxPacket.KIND_MARK_HIT,
                            target.getX(), midY, target.getZ(), 0, stacks, 1));
            if (stacks >= MAX_MARKS) {
                level.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                        SoundSource.PLAYERS, 0.55f, 1.65f);
            }
        }
    }

    /**
     * Spawns a restrained vertical descending column of holy particles over the target
     * with clean holy purification impact audio.
     */
    private static void spawnPurificationVfx(LivingEntity target) {
        if (target.level() instanceof ServerLevel level) {
            double x = target.getX();
            double y = target.getY();
            double z = target.getZ();
            double height = Math.max(1.8, target.getBbHeight());
            for (double dy = height + 1.8; dy >= 0.0; dy -= 0.3) {
                level.sendParticles(ParticleTypes.END_ROD, x, y + dy, z, 1, 0.05, 0.0, 0.05, 0.01);
            }
            level.sendParticles(ParticleTypes.GLOW, x, y + height * 0.5, z, 6, 0.25, 0.4, 0.25, 0.02);
            level.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 0.8f, 1.8f);
            level.playSound(null, target.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                    SoundSource.PLAYERS, 0.4f, 2.0f);
        }
    }

    /** The Void mark: brief darkness, 3D void sigil, and deepening abyssal chime per stack. */
    private static void onVoidBolt(Player player, LivingEntity target) {
        addMark(target, player, MARK_VOID, MARK_DURATION, MAX_MARKS);
        int stacks = getMark(target, player, MARK_VOID);
        target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
        spawnParticles(target, ParticleTypes.SOUL, 8);
        if (target.level() instanceof ServerLevel level) {
            double midY = target.getY() + target.getBbHeight() * 0.55;
            sendVfx(level, target.getX(), midY, target.getZ(),
                    AethernoxVfxPacket.point(AethernoxVfxPacket.KIND_MARK_HIT,
                            target.getX(), midY, target.getZ(), 1, stacks, 1));
        }
        float pitch = 1.05f - 0.16f * Math.max(0, stacks - 1);
        target.level().playSound(null, target.blockPosition(), SoundEvents.SOUL_ESCAPE,
                SoundSource.PLAYERS, 0.65f, pitch);
        target.level().playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.35f, Math.max(0.55f, pitch * 0.85f));
        if (stacks >= MAX_MARKS) {
            target.level().playSound(null, target.blockPosition(), SoundEvents.SCULK_CLICKING,
                    SoundSource.PLAYERS, 0.55f, 0.65f);
        }
    }

    // ── HOLY: JUDGEMENT LANCE ──

    /**
     * Divine Judgement — precision, then a board for the next one.
     *
     * <p>Spends every Judgement mark the player placed on this target, and brands the hostiles around
     * the impact instead of damaging them. Branding rather than splashing is the point: the lance's own
     * damage stays on the line the player aimed, and what it leaves behind is the setup for the next
     * lance. The number of hostiles it may brand is the number the tooltip advertises — the rain this
     * replaced advertised "up to 5 targets" while distributing a fixed five arrows among however many it
     * found, so at five targets each one took a single arrow.
     */
    private static void onJudgementLance(Player player, LivingEntity target, LivingHurtEvent event, int stage) {
        int marks = getMark(target, player, MARK_LIGHT);
        if (marks > 0) {
            event.setAmount(event.getAmount() * (1.0f + marks * JUDGEMENT_PER_MARK));
            clearMark(target, player, MARK_LIGHT);
            target.removeEffect(MobEffects.GLOWING);
        }

        int limit = brandTargets(stage);
        int branded = 0;
        for (LivingEntity other : target.level().getEntitiesOfClass(LivingEntity.class,
                target.getBoundingBox().inflate(BRAND_RADIUS),
                e -> e != target && WeaponTargeting.isAutoTargetable(player, e))) {
            if (branded >= limit) break;
            addMark(other, player, MARK_LIGHT, MARK_DURATION, MAX_MARKS);
            other.addEffect(new MobEffectInstance(MobEffects.GLOWING, MARK_DURATION, 0, false, false));
            if (target.level() instanceof ServerLevel serverLevel) {
                drawChain(serverLevel, target, other);
                sendVfx(serverLevel, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                        new AethernoxVfxPacket(AethernoxVfxPacket.KIND_LANCE_CHAIN,
                                target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                                other.getX(), other.getY() + other.getBbHeight() * 0.55, other.getZ(),
                                0, Math.max(1, marks), stage));
            }
            branded++;
        }

        if (target.level() instanceof ServerLevel serverLevel) {
            double midY = target.getY() + target.getBbHeight() * 0.55;
            sendVfx(serverLevel, target.getX(), midY, target.getZ(),
                    AethernoxVfxPacket.point(AethernoxVfxPacket.KIND_LANCE_IMPACT,
                            target.getX(), midY, target.getZ(), 0, Math.max(1, marks), stage));
        }
        spawnParticles(target, ParticleTypes.END_ROD, 12);
        target.level().playSound(null, target.blockPosition(), SoundEvents.BEACON_POWER_SELECT,
                SoundSource.PLAYERS, 0.72f, 1.85f);
        target.level().playSound(null, target.blockPosition(), SoundEvents.TRIDENT_THUNDER,
                SoundSource.PLAYERS, 0.36f, 1.90f);
    }

    // ── UNHOLY: ABYSSAL EXECUTION ──

    /**
     * Abyssal Execution — corruption now, detonation later.
     *
     * <p>The bolt fills the Void mark rather than spending it, then schedules the detonation. The marks
     * are counted when the detonation arrives, not here, so bolting into a corrupted target during the
     * delay makes the payoff larger: the shot commits the player to a follow-up instead of resolving on
     * impact. The detonation itself scales with how much health the target has already lost, which is
     * the execution half of the name.
     */
    private static void onAbyssalExecution(Player player, LivingEntity target, LivingHurtEvent event) {
        // One stack, not a full mark. Filling it outright would mean the execution never needed the
        // bolts that precede it, and an Unholy player could open with the charged skill on a clean target
        // for the same payoff a Holy player has to place three marks to earn.
        addMark(target, player, MARK_VOID, MARK_DURATION + EXECUTION_DELAY, MAX_MARKS);
        target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, EXECUTION_DELAY + 40, 0, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, EXECUTION_DELAY + 40, 0, false, false));
        spawnParticles(target, ParticleTypes.SOUL, 16);
        if (target.level() instanceof ServerLevel serverLevel) {
            double midY = target.getY() + target.getBbHeight() * 0.55;
            sendVfx(serverLevel, target.getX(), midY, target.getZ(),
                    AethernoxVfxPacket.point(AethernoxVfxPacket.KIND_EXECUTION_ARM,
                            target.getX(), midY, target.getZ(), 1,
                            Math.max(1, getMark(target, player, MARK_VOID)), 1));
        }
        target.level().playSound(null, target.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM,
                SoundSource.PLAYERS, 0.45f, 0.42f);
        // Accelerating abyssal heartbeat ticks telegraphing the upcoming detonation.
        afterTicks(target, EXECUTION_DELAY / 2, () ->
                target.level().playSound(null, target.blockPosition(), SoundEvents.SOUL_ESCAPE,
                        SoundSource.PLAYERS, 0.55f, 0.85f));
        afterTicks(target, (EXECUTION_DELAY * 4) / 5, () ->
                target.level().playSound(null, target.blockPosition(), SoundEvents.SCULK_CLICKING,
                        SoundSource.PLAYERS, 0.65f, 1.45f));

        afterTicks(target, EXECUTION_DELAY, () -> detonateVoid(player, target));
    }

    /** The scheduled half of Abyssal Execution. Reads the marks as they stand on arrival. */
    private static void detonateVoid(Player player, LivingEntity target) {
        int stacks = getMark(target, player, MARK_VOID);
        if (stacks <= 0) return;

        float missing = 1.0f - target.getHealth() / Math.max(1.0f, target.getMaxHealth());
        float amount = EXECUTION_PER_MARK * stacks * (1.0f + EXECUTION_MISSING_HEALTH_SCALE * missing);

        clearMark(target, player, MARK_VOID);
        target.removeEffect(MobEffects.DARKNESS);
        if (target.level() instanceof ServerLevel serverLevel) {
            double midY = target.getY() + target.getBbHeight() * 0.55;
            sendVfx(serverLevel, target.getX(), midY, target.getZ(),
                    AethernoxVfxPacket.point(AethernoxVfxPacket.KIND_EXECUTION_DETONATE,
                            target.getX(), midY, target.getZ(), 1, stacks, 2));
        }
        spawnParticles(target, ParticleTypes.SOUL_FIRE_FLAME, 14);
        target.level().playSound(null, target.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM,
                SoundSource.PLAYERS, 0.55f, 0.58f);
        target.level().playSound(null, target.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK,
                SoundSource.PLAYERS, 0.70f, 0.55f);
        hurtLater(target, player, amount, 1);
    }

    // ── BALANCED: EQUILIBRIUM ──

    /**
     * Equilibrium — reconcile, or convert.
     *
     * <p>Two branches, and which one runs is the whole skill. If the target carries both of the player's
     * marks, they are spent together and collapse into one burst that is largest when they were even —
     * so a balanced player is rewarded for actually alternating rather than stacking whichever side is
     * convenient. If it carries only one, or none, the shot places the complement instead, leaving both
     * halves present for the next Equilibrium to collapse.
     *
     * <p>The main arrow this replaced had neither branch. It multiplied its own damage, applied Weakness
     * and Slowness, detonated a damage bank that only its own volley could fill, and then removed a
     * Glowing effect that nothing on the balanced path had ever applied.
     */
    private static void onEquilibrium(Player player, LivingEntity target, LivingHurtEvent event) {
        int light = getMark(target, player, MARK_LIGHT);
        int dark = getMark(target, player, MARK_VOID);

        if (light > 0 && dark > 0) {
            int total = light + dark;
            float evenness = 1.0f - (float) Math.abs(light - dark) / Math.max(light, dark);
            float collapse = RECONCILE_PER_MARK * total
                    * (RECONCILE_FLOOR + (1.0f - RECONCILE_FLOOR) * evenness);

            clearMark(target, player, MARK_LIGHT);
            clearMark(target, player, MARK_VOID);
            target.removeEffect(MobEffects.GLOWING);
            target.removeEffect(MobEffects.DARKNESS);
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1, false, false));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1, false, false));

            hurtLater(target, player, collapse, 1);
            if (target.level() instanceof ServerLevel serverLevel) {
                double midY = target.getY() + target.getBbHeight() * 0.55;
                sendVfx(serverLevel, target.getX(), midY, target.getZ(),
                        AethernoxVfxPacket.point(AethernoxVfxPacket.KIND_EQUILIBRIUM_COLLAPSE,
                                target.getX(), midY, target.getZ(), 2, Math.min(3, Math.max(1, total / 2)), 3));
            }
            spawnParticles(target, ParticleTypes.END_ROD, 10);
            target.level().playSound(null, target.blockPosition(), SoundEvents.BELL_RESONATE,
                    SoundSource.PLAYERS, 0.85f, 1.35f);
            target.level().playSound(null, target.blockPosition(), SoundEvents.BEACON_POWER_SELECT,
                    SoundSource.PLAYERS, 0.70f, 0.90f);
            target.level().playSound(null, target.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL,
                    SoundSource.PLAYERS, 0.32f, 1.65f);
            return;
        }

        event.setAmount(event.getAmount() * EQUILIBRIUM_UNMARKED_MULT);
        String seeded = light > 0 ? MARK_VOID : MARK_LIGHT;
        addMark(target, player, seeded, MARK_DURATION, MAX_MARKS);
        if (MARK_LIGHT.equals(seeded)) {
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, MARK_DURATION, 0, false, false));
        } else {
            target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
        }
        if (target.level() instanceof ServerLevel serverLevel) {
            double midY = target.getY() + target.getBbHeight() * 0.55;
            sendVfx(serverLevel, target.getX(), midY, target.getZ(),
                    AethernoxVfxPacket.point(AethernoxVfxPacket.KIND_EQUILIBRIUM_SEED,
                            target.getX(), midY, target.getZ(), 2, 1, 1));
        }
        spawnParticles(target, ParticleTypes.ENCHANT, 10);
        target.level().playSound(null, target.blockPosition(), SoundEvents.BELL_BLOCK,
                SoundSource.PLAYERS, 0.65f, 1.6f);
    }

    // ═══════════════════════════════════════════
    // DEFERRED WORK
    // ═══════════════════════════════════════════

    /**
     * Runs {@code action} on the server thread after {@code delay} ticks, if the target is still there.
     *
     * <p>The one place this class defers work to. A tick's remove from the {@link LivingHurtEvent} that
     * asked for it is enough to leave that event, so anything scheduled here posts its own event cleanly
     * rather than nesting inside one still in flight.
     */
    private static void afterTicks(LivingEntity target, int delay, Runnable action) {
        MinecraftServer server = target.level().getServer();
        if (server == null) return;
        server.tell(new TickTask(server.getTickCount() + delay, () -> {
            if (!target.isAlive() || target.isRemoved()) return;
            action.run();
        }));
    }

    /**
     * Applies {@code amount} as its own hit, {@code delay} ticks later.
     *
     * <p>The invulnerability window is cleared deliberately: this is a scheduled skill payoff arriving
     * inside the window opened by the hit that armed it, and without this it would be silently absorbed.
     * The source is indirect magic, so the kill is still credited to the player.
     */
    private static void hurtLater(LivingEntity target, Player source, float amount, int delay) {
        if (amount <= 0f) return;
        afterTicks(target, delay, () -> {
            target.invulnerableTime = 0;
            target.hurt(target.damageSources().indirectMagic(null, source), amount);
        });
    }

    /**
     * Aethernox Eternal's lingering field: {@value #FIELD_PULSES} pulses at
     * {@value #FIELD_PULSE_INTERVAL}-tick spacing, so roughly three seconds of state-specific ground
     * effect after the discharge lands. Each pulse re-schedules the next rather than queueing all six up
     * front, so the chain stops the moment the player leaves or the dimension changes.
     */
    private void scheduleField(ServerLevel level, Player player, BowState state, Vec3 center) {
        MinecraftServer server = level.getServer();
        if (server == null) return;
        // One field per player, and this shot's is now the one. See FIELD_GENERATION: at the recharge
        // this bow now has, the next charged shot lands while the previous field still has pulses
        // owed to it, and two live pulse trains would each be zeroing invulnerability frames ten
        // ticks apart. That is a doubled drip rather than a longer field, and it is a rate the
        // damage was never budgeted for.
        long generation = FIELD_GENERATION.merge(player.getUUID(), 1L, Long::sum);
        pulseField(server, level, player, state, center, FIELD_PULSES, generation);
    }

    private void pulseField(MinecraftServer server, ServerLevel level, Player player,
                            BowState state, Vec3 center, int remaining, long generation) {
        if (remaining <= 0) {
            // The last pulse of the newest field: stop tracking this player rather than leaving a
            // counter behind for every player who ever fired the bow.
            FIELD_GENERATION.remove(player.getUUID(), generation);
            return;
        }
        server.tell(new TickTask(server.getTickCount() + FIELD_PULSE_INTERVAL, () -> {
            if (player.isRemoved() || player.level() != level) {
                FIELD_GENERATION.remove(player.getUUID(), generation);
                return;
            }
            // Superseded by a later charged shot: this train stops here and the new one carries on.
            // Refresh, not stack.
            Long current = FIELD_GENERATION.get(player.getUUID());
            if (current == null || current != generation) return;
            applyFieldPulse(level, player, state, center);
            pulseField(server, level, player, state, center, remaining - 1, generation);
        }));
    }

    private void applyFieldPulse(ServerLevel level, Player player, BowState state, Vec3 center) {
        double radiusSqr = FIELD_RADIUS * FIELD_RADIUS;
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(center, FIELD_RADIUS * 2, FIELD_RADIUS * 2, FIELD_RADIUS * 2),
                e -> WeaponTargeting.isAutoTargetable(player, e))) {
            // The box is only the broadphase; the radius is the field. Without this the field documented
            // and advertised as 5 blocks reached 8.66 into its own corners.
            if (victim.getBoundingBox().getCenter().distanceToSqr(center) > radiusSqr) continue;
            // Pulses land ten ticks apart, inside the 20-tick window each one opens, so a field that
            // respected i-frames would be a single pulse wearing five more.
            victim.invulnerableTime = 0;
            victim.hurt(victim.damageSources().indirectMagic(victim, player), FIELD_PULSE_DAMAGE);
            switch (state) {
                case HOLY -> victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false));
                case UNHOLY -> victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
                case BALANCED -> {
                    victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0, false, false));
                    victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, false, false));
                }
            }
        }
        spawnFieldVfx(level, state, center);
        sendVfx(level, center.x, center.y, center.z,
                AethernoxVfxPacket.point(AethernoxVfxPacket.KIND_FIELD_PULSE,
                        center.x, center.y, center.z, state.ordinal(), 2, 3));
        level.playSound(null, center.x, center.y, center.z,
                switch (state) {
                    case HOLY -> SoundEvents.AMETHYST_BLOCK_CHIME;
                    case UNHOLY -> SoundEvents.SOUL_ESCAPE;
                    case BALANCED -> SoundEvents.BELL_RESONATE;
                }, SoundSource.PLAYERS, 0.22f, state.ordinal() == 1 ? 0.78f : 1.55f);
    }

    // ═══════════════════════════════════════════
    // ARROW FACTORY
    // ═══════════════════════════════════════════

    /**
     * The one place an Aethernox arrow is built.
     *
     * <p>{@code ammo} is the stack the player is actually carrying, so a tipped arrow keeps its potion
     * and a spectral arrow is still a {@link net.minecraft.world.entity.projectile.SpectralArrow} —
     * {@link ArrowItem#createArrow} is what applies that, and it is also what lets modded ammo work.
     * Every arrow then picks up the bow's own Power, Punch and Flame, so enchanting the Aethernox is not
     * silently pointless, and every arrow is tagged for the Enderman pin and the ghost sweep.
     *
     * <p>Gravity, crit and pierce are left to the caller: a bolt is a thrown arrow and a charged shot is
     * conjured light, and the difference between them is most of the weapon.
     *
     * <p>{@link AbstractArrow.Pickup#DISALLOWED} without exception. The bow can conjure a bolt out of an
     * empty quiver, so a recoverable arrow would be an arrow duplicator.
     */
    private static AbstractArrow buildArrow(Level level, Player player, ItemStack bow,
                                            @Nullable ItemStack ammo, String shot, double baseDamage) {
        AbstractArrow arrow = ammo != null && ammo.getItem() instanceof ArrowItem ammoItem
                ? ammoItem.createArrow(level, ammo, player)
                : new Arrow(level, player);

        arrow.setBaseDamage(baseDamage);
        applyBowEnchantments(arrow, bow);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;

        CompoundTag data = arrow.getPersistentData();
        data.putBoolean(TAG_ARROW, true);
        data.putLong(TAG_EXPIRE, level.getGameTime() + ARROW_LIFETIME_TICKS);
        data.putString(TAG_SHOT, shot);
        data.putInt(TAG_STAGE, LegendaryStage.of(bow));
        if (!level.isClientSide) {
            trackArrow(arrow);
        }
        return arrow;
    }

    /** Power, Punch and Flame, read off the bow exactly as vanilla {@link BowItem} reads them. */
    private static void applyBowEnchantments(AbstractArrow arrow, ItemStack bow) {
        int power = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.POWER_ARROWS, bow);
        if (power > 0) {
            arrow.setBaseDamage(arrow.getBaseDamage() + power * 0.5 + 0.5);
        }
        int punch = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.PUNCH_ARROWS, bow);
        if (punch > 0) {
            arrow.setKnockback(punch);
        }
        if (EnchantmentHelper.getItemEnchantmentLevel(Enchantments.FLAMING_ARROWS, bow) > 0) {
            arrow.setSecondsOnFire(100);
        }
    }

    @Override
    public boolean isValidRepairItem(ItemStack toRepair, ItemStack repair) {
        return repair.is(com.ember.duality.registry.ModItems.CELESTIAL_INGOT.get())
                || repair.is(com.ember.duality.registry.ModItems.SOLAR_ESSENCE.get())
                || super.isValidRepairItem(toRepair, repair);
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, net.minecraft.world.item.enchantment.Enchantment enchantment) {
        if (enchantment == Enchantments.INFINITY_ARROWS) {
            return false;
        }
        return super.canApplyAtEnchantingTable(stack, enchantment);
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        if (EnchantmentHelper.getEnchantments(book).containsKey(Enchantments.INFINITY_ARROWS)) {
            return false;
        }
        return super.isBookEnchantable(stack, book);
    }

    // ═══════════════════════════════════════════
    // TARGETING
    // ═══════════════════════════════════════════

    /**
     * Hostile entities the player is actually aiming at, nearest first.
     *
     * <p>The look cone from {@link WeaponTargeting} makes the skill follow the crosshair, and
     * {@link WeaponTargeting#isAutoTargetable} keeps it off allies and idle animals. Nothing here picks
     * what gets hit: the charged shot is a projectile the player aimed, and this list only decides where
     * Eternal anchors its field and what its echo re-acquires.
     */
    private static List<LivingEntity> aimedEnemies(Player player, double range, int max) {
        Vec3 eye = player.getEyePosition();
        return player.level().getEntitiesOfClass(LivingEntity.class,
                        player.getBoundingBox().inflate(range),
                        e -> WeaponTargeting.isAutoTargetable(player, e)
                                && WeaponTargeting.isInLookCone(player, e, AIM_CONE_COS))
                .stream()
                .sorted(Comparator.comparingDouble(e -> e.distanceToSqr(eye)))
                .limit(max)
                .toList();
    }

    @Nullable
    private static LivingEntity nearestAimed(Player player) {
        List<LivingEntity> aimed = aimedEnemies(player, CHAIN_RANGE, 1);
        return aimed.isEmpty() ? null : aimed.get(0);
    }

    // ═══════════════════════════════════════════
    // TICK: player aura, mark VFX, ghost sweep
    // ═══════════════════════════════════════════

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Player player = event.player;
        boolean holding = player.getMainHandItem().getItem() instanceof AethernoxBowItem
                || player.getOffhandItem().getItem() instanceof AethernoxBowItem;

        if (player.level().isClientSide) {
            if (holding && player.tickCount % 8 == 0) {
                double ox = (player.getRandom().nextDouble() - 0.5) * 0.8;
                double oy = player.getRandom().nextDouble();
                double oz = (player.getRandom().nextDouble() - 0.5) * 0.8;
                player.level().addParticle(ParticleTypes.ENTITY_EFFECT,
                        player.getX() + ox, player.getY() + 1.2 + oy, player.getZ() + oz, 1.0, 0.08, 0.7);
                if (player.getRandom().nextFloat() < 0.15f) {
                    player.level().addParticle(ParticleTypes.END_ROD,
                            player.getX() + ox * 0.5, player.getY() + 1.2 + oy * 0.5, player.getZ() + oz * 0.5,
                            0, 0.01, 0);
                }
            }
            return;
        }

        if (player.tickCount % SWEEP_INTERVAL != 0) return;
        ServerLevel level = (ServerLevel) player.level();

        // Only this player's own marks, which is also why two players near the same mob no longer draw
        // the same mark twice per sweep. Gated on holding: the mark glow is the bow's own readout, and
        // scanning a 40-block radius every sweep for players who have never drawn it is pure waste.
        // The ghost sweep below is deliberately not gated — it is cleanup, and arrows fired a moment
        // before a hotbar swap still have to expire.
        // Mark glow only when holding the bow; arrow expiry is handled by TRACKED_ARROWS in onServerTick
        // (eliminating the unconditional 128x128x128 AbstractArrow world scan for every player).
        if (!holding) return;
        for (LivingEntity marked : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(20), e -> e.isAlive() && !(e instanceof Player))) {
            if (getMark(marked, player, MARK_LIGHT) > 0) {
                level.sendParticles(ParticleTypes.END_ROD,
                        marked.getX(), marked.getY() + marked.getBbHeight() + 0.5, marked.getZ(),
                        2, 0.15, 0.15, 0.15, 0);
            }
            if (getMark(marked, player, MARK_VOID) > 0) {
                level.sendParticles(ParticleTypes.SOUL,
                        marked.getX(), marked.getY() + marked.getBbHeight() + 0.3, marked.getZ(),
                        2, 0.2, 0.2, 0.2, 0);
            }
        }
    }

    // ═══════════════════════════════════════════
    // MARK STORE
    // ═══════════════════════════════════════════

    /**
     * Reads a mark strictly scoped to {@code owner}'s UUID inside {@value #KEY_MARKS_BY_OWNER}
     * so multiple archers never overwrite each other's stacks on a shared target.
     */
    private static int getMark(LivingEntity e, Player owner, String key) {
        CompoundTag data = e.getPersistentData();
        if (!data.contains(KEY_MARKS_BY_OWNER, 10)) return 0;
        CompoundTag byOwner = data.getCompound(KEY_MARKS_BY_OWNER);
        String ownerKey = owner.getUUID().toString();
        if (!byOwner.contains(ownerKey, 10)) return 0;
        CompoundTag entry = byOwner.getCompound(ownerKey);
        if (e.level().getGameTime() >= entry.getLong(key + KEY_EXPIRE)) return 0;
        return entry.getInt(key);
    }

    private static void setMark(LivingEntity e, Player owner, String key, int value, int duration) {
        CompoundTag data = e.getPersistentData();
        CompoundTag byOwner = data.getCompound(KEY_MARKS_BY_OWNER);
        String ownerKey = owner.getUUID().toString();
        CompoundTag entry = byOwner.getCompound(ownerKey);
        entry.putInt(key, value);
        entry.putLong(key + KEY_EXPIRE, e.level().getGameTime() + duration);
        byOwner.put(ownerKey, entry);
        data.put(KEY_MARKS_BY_OWNER, byOwner);
    }

    private static void addMark(LivingEntity e, Player owner, String key, int duration, int max) {
        setMark(e, owner, key, Math.min(getMark(e, owner, key) + 1, max), duration);
    }

    private static void clearMark(LivingEntity e, Player owner, String key) {
        CompoundTag data = e.getPersistentData();
        if (!data.contains(KEY_MARKS_BY_OWNER, 10)) return;
        CompoundTag byOwner = data.getCompound(KEY_MARKS_BY_OWNER);
        String ownerKey = owner.getUUID().toString();
        if (!byOwner.contains(ownerKey, 10)) return;
        CompoundTag entry = byOwner.getCompound(ownerKey);
        entry.remove(key);
        entry.remove(key + KEY_EXPIRE);
        if (entry.isEmpty()) {
            byOwner.remove(ownerKey);
        } else {
            byOwner.put(ownerKey, entry);
        }
        if (byOwner.isEmpty()) {
            data.remove(KEY_MARKS_BY_OWNER);
        } else {
            data.put(KEY_MARKS_BY_OWNER, byOwner);
        }
    }

    // ═══════════════════════════════════════════
    // AUDIO
    // ═══════════════════════════════════════════

    /**
     * Charged-release audio. All five Aethernox events — draw, charge-ready and the three discharges —
     * are Duality sound events composed from vanilla sound files in {@code sounds.json}; the bow
     * references no custom .ogg asset.
     */
    private void playReleaseSound(Level level, Player player, BowState state) {
        var event = switch (state) {
            case HOLY -> ModSounds.AETHERNOX_HOLY_RELEASE.get();
            case UNHOLY -> ModSounds.AETHERNOX_UNHOLY_RELEASE.get();
            case BALANCED -> ModSounds.AETHERNOX_BALANCE_RELEASE.get();
        };
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                event, SoundSource.PLAYERS, 1.0f, 1.0f);
    }

    // ═══════════════════════════════════════════
    // VFX
    // ═══════════════════════════════════════════

    /** Full ring at the player's feet when the draw completes. */
    private static void spawnDrawRing(ServerLevel level, Player player, BowState state) {
        ParticleOptions particle = statePrimary(state);
        int steps = 20;
        for (int i = 0; i < steps; i++) {
            double a = Math.PI * 2 * i / steps;
            level.sendParticles(particle,
                    player.getX() + Math.cos(a) * 2, player.getY() + 0.5, player.getZ() + Math.sin(a) * 2,
                    1, 0, 0.05, 0, 0);
        }
    }

    /**
     * Three release shapes, not three palettes.
     *
     * <p>Holy rains straight down in columns, unholy crawls along the ground and converges inward, and
     * balanced turns two helices against each other. Vanilla particle types through
     * {@link ServerLevel#sendParticles}, which is what the Eclipse Blade's detonation uses and what
     * every server-side Duality weapon effect uses — no custom {@code ParticleType} is registered for an
     * effect that vanilla vocabulary already expresses.
     *
     * <p>Called once per charged release, and once more for Eternal's echo. It is no longer possible for
     * one release to run it per arrow.
     */
    private static void spawnReleaseVfx(ServerLevel level, Player player, BowState state, int stage) {
        double cx = player.getX();
        double cy = player.getY();
        double cz = player.getZ();
        // Eternal pushes more of everything.
        int density = stage >= LegendaryStage.STAGE_ABSOLUTE ? 2 : 1;

        level.sendParticles(ParticleTypes.FLASH, cx, cy + 1.0, cz, 1, 0, 0, 0, 0);

        switch (state) {
            case HOLY -> {
                // Descending columns: light falling in, not blooming out.
                int columns = 8 * density;
                for (int i = 0; i < columns; i++) {
                    double a = Math.PI * 2 * i / columns;
                    double x = cx + Math.cos(a) * 2.5;
                    double z = cz + Math.sin(a) * 2.5;
                    for (int step = 0; step < 8; step++) {
                        level.sendParticles(ParticleTypes.END_ROD,
                                x, cy + 6.0 - step * 0.7, z,
                                1, 0.03, 0.0, 0.03, -0.35);
                    }
                }
                level.sendParticles(ParticleTypes.FIREWORK, cx, cy + 0.2, cz,
                        6 * density, 0.4, 0.05, 0.4, 0.02);
            }
            case UNHOLY -> {
                // Ground-hugging shards dragged inward toward the wielder.
                int spokes = 14 * density;
                for (int i = 0; i < spokes; i++) {
                    double a = Math.PI * 2 * i / spokes;
                    double x = Math.cos(a);
                    double z = Math.sin(a);
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                            cx + x * 4.0, cy + 0.15, cz + z * 4.0,
                            1, -x * 0.35, 0.0, -z * 0.35, 0.5);
                    level.sendParticles(ParticleTypes.SOUL,
                            cx + x * 2.5, cy + 0.1, cz + z * 2.5,
                            1, -x * 0.25, 0.0, -z * 0.25, 0.4);
                }
                level.sendParticles(ParticleTypes.DRAGON_BREATH, cx, cy + 0.05, cz,
                        8 * density, 0.6, 0.0, 0.6, 0.01);
            }
            case BALANCED -> {
                // Twin helices turning against each other: light rising clockwise, dark falling widdershins.
                int steps = 24 * density;
                for (int i = 0; i < steps; i++) {
                    double a = Math.PI * 4 * i / steps;
                    double y = cy + 2.6 * i / steps;
                    level.sendParticles(ParticleTypes.END_ROD,
                            cx + Math.cos(a) * 1.3, y, cz + Math.sin(a) * 1.3,
                            1, -Math.sin(a) * 0.18, 0.06, Math.cos(a) * 0.18, 0.5);
                    level.sendParticles(ParticleTypes.GLOW,
                            cx + Math.cos(-a) * 1.3, cy + 2.6 - 2.6 * i / steps, cz + Math.sin(-a) * 1.3,
                            1, Math.sin(-a) * 0.18, -0.06, -Math.cos(-a) * 0.18, 0.5);
                }
            }
        }
    }

    /** Field pulse VFX, in the same visual language as that state's release. */
    private static void spawnFieldVfx(ServerLevel level, BowState state, Vec3 center) {
        switch (state) {
            case HOLY -> {
                for (int i = 0; i < 10; i++) {
                    double a = Math.PI * 2 * i / 10;
                    level.sendParticles(ParticleTypes.END_ROD,
                            center.x + Math.cos(a) * FIELD_RADIUS * 0.7, center.y + 4.0,
                            center.z + Math.sin(a) * FIELD_RADIUS * 0.7,
                            1, 0.05, 0.0, 0.05, -0.3);
                }
            }
            case UNHOLY -> {
                for (int i = 0; i < 10; i++) {
                    double a = Math.PI * 2 * i / 10;
                    double x = Math.cos(a);
                    double z = Math.sin(a);
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                            center.x + x * FIELD_RADIUS, center.y + 0.15, center.z + z * FIELD_RADIUS,
                            1, -x * 0.25, 0.0, -z * 0.25, 0.4);
                }
            }
            case BALANCED -> {
                for (int i = 0; i < 12; i++) {
                    double a = Math.PI * 2 * i / 12;
                    level.sendParticles(ParticleTypes.END_ROD,
                            center.x + Math.cos(a) * 1.6, center.y + 1.4, center.z + Math.sin(a) * 1.6,
                            1, -Math.sin(a) * 0.15, 0.0, Math.cos(a) * 0.15, 0.4);
                    level.sendParticles(ParticleTypes.GLOW,
                            center.x + Math.cos(-a) * 1.6, center.y + 0.6, center.z + Math.sin(-a) * 1.6,
                            1, Math.sin(-a) * 0.15, 0.0, -Math.cos(-a) * 0.15, 0.4);
                }
            }
        }
    }

    private static ParticleOptions statePrimary(BowState state) {
        return switch (state) {
            case HOLY -> ParticleTypes.END_ROD;
            case UNHOLY -> ParticleTypes.SOUL;
            case BALANCED -> ParticleTypes.ENCHANT;
        };
    }

    private static void spawnParticles(LivingEntity target, ParticleOptions particle, int count) {
        if (target.level() instanceof ServerLevel level) {
            level.sendParticles(particle,
                    target.getX(), target.getY() + target.getBbHeight() / 2, target.getZ(),
                    count, 0.2, 0.2, 0.2, 0.05);
        }
    }

    private static void drawChain(ServerLevel level, LivingEntity from, LivingEntity to) {
        Vec3 a = from.getEyePosition();
        Vec3 b = to.getEyePosition();
        Vec3 direction = b.subtract(a).normalize();
        double length = a.distanceTo(b);
        // A charged chain can travel the full 20-block targeting range.  A particle every 0.3 blocks made
        // one link alone send 67 packets, and a multi-target discharge compounded that cost without adding
        // readable detail. Thirty-two evenly spaced nodes still read as a continuous electrical bridge.
        int segments = Math.max(1, Math.min(32, (int) Math.ceil(length / 0.55)));
        for (int i = 0; i <= segments; i++) {
            double d = length * i / segments;
            level.sendParticles(ParticleTypes.END_ROD,
                    a.x + direction.x * d, a.y + direction.y * d, a.z + direction.z * d, 1, 0, 0, 0, 0);
        }
    }

    // ═══════════════════════════════════════════
    // DISPLAY
    // ═══════════════════════════════════════════

    /** Stage-specific names, following {@link EclipseBladeItem}'s precedent of overriding the name. */
    @Override
    public Component getName(ItemStack stack) {
        int stage = LegendaryStage.of(stack);
        if (stage >= LegendaryStage.STAGE_ABSOLUTE) {
            return Component.translatable("item.duality.aethernox_bow.stage3");
        }
        if (stage == LegendaryStage.STAGE_ADVANCED) {
            return Component.translatable("item.duality.aethernox_bow.stage2");
        }
        return super.getName(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return LegendaryStage.of(stack) >= LegendaryStage.STAGE_ADVANCED || super.isFoil(stack);
    }

    /**
     * Tooltip is translated end to end, and every number in it is read from the constant that governs
     * the behaviour — including the two that used to be advertised and never delivered: the charged
     * skill's target count, which was a cap on an arrow budget rather than on targets, and the field's
     * radius.
     */
    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendDualIdentity(tooltip, EquipmentRarity.LEGENDARY);
        int stage = LegendaryStage.of(stack);
        String chargeSeconds = String.format("%.2f", chargeTicks(stack) / 20.0);

        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.title")
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.stage",
                        stage, LegendaryStage.STAGE_ABSOLUTE, stageName(stage))
                .withStyle(ChatFormatting.AQUA));
        // The rungs above this stack, priced from the bench's own step table. Without it the stage
        // line is a claim about a path the game never shows the door to.
        ForgeTooltip.appendNextForge(tooltip, stack);
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.lore1")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.lore2")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.bolt.header")
                .withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.bolt.draw")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.bolt.holy", MAX_MARKS)
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.bolt.unholy", MAX_MARKS)
                .withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.bolt.balanced")
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.charged.header",
                        // Two decimals, matching chargeSeconds: 25 ticks is 1.25s, and "%.1f" would
                        // round it to 1.3 on the tooltip while the cooldown ran for 1.25.
                        chargeSeconds, String.format("%.2f", COOLDOWN_CHARGED / 20.0))
                .withStyle(ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.charged.holy",
                        LANCE_PIERCE + 1, pct(JUDGEMENT_PER_MARK), brandTargets(stage))
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.charged.unholy",
                        EXECUTION_PIERCE + 1, String.format("%.1f", EXECUTION_DELAY / 20.0))
                .withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.charged.balanced")
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.charged.requires")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.charged.aim")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.quiver")
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.quiver.detail")
                .withStyle(ChatFormatting.GRAY));

        if (stage >= LegendaryStage.STAGE_ADVANCED) {
            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.forge.resonant",
                            chargeSeconds, BRAND_TARGETS_RESONANT)
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (stage >= LegendaryStage.STAGE_ABSOLUTE) {
            tooltip.add(Component.translatable("item.duality.aethernox_bow.tooltip.forge.eternal",
                            String.format("%.1f", FIELD_PULSES * FIELD_PULSE_INTERVAL / 20.0),
                            plain(FIELD_RADIUS))
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    /** {@code 0.35f} as "35", so a tooltip percentage reads the way a player writes it. */
    private static int pct(float fraction) {
        return Math.round(fraction * 100);
    }

    /** {@code 5.0} as "5", so a tooltip distance reads the way a player writes it. */
    private static String plain(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    private static Component stageName(int stage) {
        if (stage >= LegendaryStage.STAGE_ABSOLUTE) {
            return Component.translatable("item.duality.aethernox_bow.stage3");
        }
        if (stage == LegendaryStage.STAGE_ADVANCED) {
            return Component.translatable("item.duality.aethernox_bow.stage2");
        }
        return Component.translatable("item.duality.aethernox_bow");
    }
}
