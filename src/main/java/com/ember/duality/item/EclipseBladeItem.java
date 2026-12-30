package com.ember.duality.item;

import com.ember.duality.capability.DualityCapability;
import com.ember.duality.capability.PlayerDualityData;
import com.ember.duality.eclipse.EclipseBurstVfxPacket;
import com.ember.duality.eclipse.EclipseVisualState;
import com.ember.duality.equipment.EquipmentRarity;
import com.ember.duality.network.BladeMarksSyncPacket;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.state.DualityState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Eclipse Blade — Legendary weapon with Holy/Unholy mark stacking and detonation.
 * <p>
 * Basic attacks, mark stacking, and detonation work independently.
 * Full passive potential (state biasing, Corrupted Edge, Soul Harvest, Eclipse Presence)
 * requires The Call of God relic equipped.
 * <p>
 * Three forge stages, tracked on the stack by {@link LegendaryStage}: the blade as crafted, one of
 * two exclusive Stage 2 branches, and Eclipse Absolute. An untagged blade is Stage 1, so blades
 * crafted before the ladder existed are unaffected.
 */
public class EclipseBladeItem extends SwordItem implements GeoItem {

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private static final int MAX_MARKS = 5;

    /**
     * Upgraded v2.0.0 Eclipse Burst base damage (up from 12).
     *
     * <p>Combined with {@link #BURST_MULT_FULL_ALIGN} (2.25x), {@link #BURST_MULT_EQUILIBRIUM} (2.0x),
     * and Forge Stage multipliers ({@link #STAGE2_BURST_MULT} = 1.12x, {@link #STAGE3_BURST_MULT} = 1.25x):
     * <ul>
     *   <li>Mixed 5-mark burst: 20.0 (Stage I) / 22.4 (Stage II) / 25.0 (Stage III) — up from 12.0</li>
     *   <li>Equilibrium Collapse (Stage III 3/2 split): 50.0 — up from 21.0</li>
     *   <li>Total Eclipse Full Align (5/0 or 0/5): 45.0 (I) / 50.4 (II) / 56.25 (III) — up from 24.0</li>
     * </ul>
     * Burst damage uses {@code indirectMagic(target, player)}, which bypasses vanilla armor, credits
     * the player for loot/XP/Soul Harvest, and remains excluded from {@link EclipseBladeEvents}'s
     * melee-only Corrupted Edge multiplier.
     */
    private static final float BASE_BURST_DMG = 20f;

    /**
     * Detonation profile multipliers. Named so the tooltip and math always agree.
     */
    private static final float BURST_MULT_FULL_ALIGN = 2.25f;
    private static final float BURST_MULT_EQUILIBRIUM = 2.0f;

    /** Forge Stage burst scaling so upgrading the blade visibly empowers detonations too. */
    private static final float STAGE2_BURST_MULT = 1.12f;
    private static final float STAGE3_BURST_MULT = 1.25f;

    /** Splash AoE fraction dealt to secondary hostiles within the blast radius (up from 0.50). */
    private static final float SPLASH_MULT = 0.60f;

    /** Detonation cooldown, in ticks. Eclipse Absolute cycles faster. */
    private static final int COOLDOWN_TICKS = 30;
    private static final int COOLDOWN_TICKS_ABSOLUTE = 20;

    /**
     * Mark roll weights, and the tilt a Stage 2 branch adds.
     *
     * <p>Named for the same reason the two burst multipliers are. These were three literals in
     * {@link #rollHolyMark} and two more in the language file, with nothing tying the two sets
     * together, so the blade could be retuned and go on advertising the old odds. The aligned weight
     * does double duty: a Holy wielder rolls holy this often, and an Unholy wielder rolls unholy this
     * often, which is why the roll reads {@code 1 - HOLY_ROLL_ALIGNED} for the unholy case rather than
     * carrying a second constant that could drift out of step with the first.
     */
    private static final float HOLY_ROLL_ALIGNED = 0.75f;
    private static final float HOLY_ROLL_NEUTRAL = 0.50f;
    private static final float BRANCH_ROLL_BIAS = 0.15f;

    /** How long marks survive without a follow-up hit, in ticks. */
    private static final int MARK_DURATION = 300;
    private static final int MARK_DURATION_ABSOLUTE = 600;

    /** Minimum ticks between repeats of the "not enough marks" hint. */
    private static final int FAIL_HINT_INTERVAL = 30;

    /** How far the detonation trigger reaches along the look ray, in blocks (up from 8.0). */
    private static final double DETONATE_RANGE = 10.0;

    /**
     * Marks live on the marked entity's Forge persistent data, the same store the Aethernox Bow
     * already uses for its own marks. The previous static {@code Map<UUID, List<Boolean>>} lost every
     * mark on server restart, kept an entry alive forever for any mob that wandered off or died
     * unmarked-out, and was shared across every blade on the server. Entity data is saved with the
     * entity, travels through a dimension change, and is collected when the entity is.
     *
     * <p>Stored as a count plus a holy count rather than a list: the order marks landed in never
     * affected anything but the HUD's symbol order, and two ints serialise without a list codec.
     */
    private static final String KEY_MARKS = "duality_eclipse_marks";
    private static final String KEY_MARKS_HOLY = "duality_eclipse_marks_holy";
    private static final String KEY_MARKS_EXPIRE = "duality_eclipse_marks_expire";

    /** Hint throttle, on the player rather than in a static map for the same reasons. */
    private static final String KEY_FAIL_HINT = "duality_eclipse_fail_hint";

    /**
     * Game time of the wielder's last detonation, so one right-click can only ever fire one burst.
     *
     * <p>Kept alongside the hint throttle rather than derived from the cooldown, because the cooldown is a
     * balance number and this is a correctness guard: a stage that cooled down instantly would still owe
     * the player exactly one burst per click.
     */
    private static final String KEY_LAST_DETONATE = "duality_eclipse_last_detonate";

    /**
     * The raw stat line: 9.0 damage at 1.8 swings a second.
     *
     * <p>The damage bonus is up from 3, and that 3 was the problem. A netherite sword is
     * {@code Tiers.NETHERITE} plus 3 as well, so this blade and the sword a player already owns hit for
     * exactly the same 8.0, and the only thing on the tooltip separating a Legendary from a crafting-table
     * commodity was 0.2 attack speed. Nothing about the mark board or the detonation is visible at the
     * point of comparison, so the weapon read as a reskin before it ever got to prove otherwise.
     *
     * <p>At 4 the line reads 9.0 against the sword's 8.0, and with the faster swing that is 16.2 damage a
     * second against 12.8 — 1.27x on the numbers alone, before a single mark is placed. The speed is left
     * at -2.2F: this is a sword, and buying the difference in swing rate instead would have edged it
     * toward the attack-speed niche that {@code Bloodfire Reaver} is being built to own.
     */
    public EclipseBladeItem() {
        super(Tiers.NETHERITE, 4, -2.2F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    // ---- Mark store ----

    /**
     * {@code {total, holy}} for a target, after expiry. Returns {@code {0, 0}} for an unmarked or
     * lapsed target and clears the lapsed tags on the way out so nothing accumulates.
     *
     * <p>A lapse is broadcast, not just cleared. It used to be cleared silently, which left every
     * watching client showing the marks the server had already dropped — the HUD read "READY" against a
     * target with no marks left on it, and the right-click that followed correctly did nothing. The
     * clock and the display now lapse together.
     */
    private static int[] readMarks(LivingEntity target) {
        CompoundTag data = target.getPersistentData();
        if (!data.contains(KEY_MARKS)) return new int[]{0, 0};
        if (target.level().getGameTime() > data.getLong(KEY_MARKS_EXPIRE)) {
            clearMarks(target);
            broadcastMarksClear(target);
            return new int[]{0, 0};
        }
        return new int[]{data.getInt(KEY_MARKS), data.getInt(KEY_MARKS_HOLY)};
    }

    private static void writeMarks(LivingEntity target, int total, int holy, int duration) {
        CompoundTag data = target.getPersistentData();
        data.putInt(KEY_MARKS, total);
        data.putInt(KEY_MARKS_HOLY, holy);
        data.putLong(KEY_MARKS_EXPIRE, target.level().getGameTime() + duration);
    }

    /** Drop every mark on a target. Safe to call on an unmarked entity. */
    public static void clearMarks(LivingEntity target) {
        CompoundTag data = target.getPersistentData();
        data.remove(KEY_MARKS);
        data.remove(KEY_MARKS_HOLY);
        data.remove(KEY_MARKS_EXPIRE);
    }

    /** Holy marks first, then unholy — the HUD only reads this to pick a symbol per slot. */
    private static List<Boolean> markList(int total, int holy) {
        List<Boolean> out = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            out.add(i < holy);
        }
        return out;
    }

    private static int markDuration(int stage) {
        return stage >= LegendaryStage.STAGE_ABSOLUTE ? MARK_DURATION_ABSOLUTE : MARK_DURATION;
    }

    // ---- Attack: apply mark ----
    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) return super.hurtEnemy(stack, target, attacker);
        if (player.level().isClientSide()) return super.hurtEnemy(stack, target, attacker);

        int[] marks = readMarks(target);
        int stage = LegendaryStage.of(stack);
        if (!isDetonatableTarget(player, target)) return super.hurtEnemy(stack, target, attacker);

        // At the cap the hit adds no mark, but it must still wind the clock. writeMarks is the only
        // writer of the expiry stamp, and this used to return before reaching it: once a target hit five
        // marks the timer froze at whatever the fifth hit set and could not be refreshed by any amount of
        // further fighting, so a set the wielder was actively holding would silently lapse mid-fight and
        // the detonation they had earned went with it. onMaxStacksReached deliberately does not run again
        // — the pre-detonation debuff and its particle burst mark crossing the threshold, not standing at
        // it.
        if (marks[0] >= MAX_MARKS) {
            writeMarks(target, marks[0], marks[1], markDuration(stage));
            broadcastMarks(target, markList(marks[0], marks[1]));
            return super.hurtEnemy(stack, target, attacker);
        }

        // Mark type biased by player's duality state when relic is equipped, and by the forge branch
        boolean isHoly = rollHolyMark(player, stack);
        int total = marks[0] + 1;
        int holy = marks[1] + (isHoly ? 1 : 0);
        writeMarks(target, total, holy, markDuration(stage));

        // 1-2 subtle particles at target center (Holy: END_ROD, Unholy: SOUL)
        applyMarkParticle(player, target, isHoly);
        broadcastMarks(target, markList(total, holy));

        if (total >= MAX_MARKS) {
            onMaxStacksReached(player, target, holy);
        }

        return super.hurtEnemy(stack, target, attacker);
    }

    private void applyMarkParticle(ServerPlayer player, LivingEntity target, boolean isHoly) {
        double cx = target.getX();
        double cy = target.getY() + target.getBbHeight() * 0.55;
        double cz = target.getZ();
        var primary = isHoly ? ParticleTypes.END_ROD : ParticleTypes.SOUL_FIRE_FLAME;
        var accent = isHoly ? ParticleTypes.GLOW : ParticleTypes.SOUL;
        for (int i = 0; i < 4; i++) {
            double a = Math.PI * 0.5 * i + player.getRandom().nextDouble() * 0.35;
            player.serverLevel().sendParticles(i % 2 == 0 ? primary : accent,
                    cx + Math.cos(a) * 0.52,
                    cy + (player.getRandom().nextDouble() - 0.5) * 0.32,
                    cz + Math.sin(a) * 0.52,
                    1, 0.02, 0.04, 0.02, 0.01);
        }
        player.level().playSound(null, cx, cy, cz,
                isHoly ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.SOUL_ESCAPE,
                SoundSource.PLAYERS, 0.30f, isHoly ? 1.55f : 1.20f);
    }

    private void onMaxStacksReached(ServerPlayer player, LivingEntity target, int holyCount) {
        float holyRatio = (float) holyCount / MAX_MARKS;
        float unholyRatio = 1f - holyRatio;
        double cx = target.getX();
        double cy = target.getY() + target.getBbHeight() * 0.55;
        double cz = target.getZ();

        // Clean 6-point lock-in halo matching the dominant mark bias (alternating on balanced 3/2).
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2 * i / 6.0;
            var p = holyRatio > 0.5f && unholyRatio > 0.3f
                    ? (i % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.SOUL_FIRE_FLAME)
                    : (holyRatio >= 0.6f ? ParticleTypes.END_ROD : ParticleTypes.SOUL_FIRE_FLAME);
            player.serverLevel().sendParticles(p,
                    cx + Math.cos(a) * 0.68,
                    cy,
                    cz + Math.sin(a) * 0.68,
                    1, 0.01, 0.05, 0.01, 0.01);
        }
        player.level().playSound(null, cx, cy, cz,
                SoundEvents.AMETHYST_BLOCK_RESONATE,
                SoundSource.PLAYERS, 0.45f, 1.35f);

        // Pre-detonation debuff, leaning to whichever side actually landed
        if (holyRatio >= 0.6f) {
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, holyRatio >= 0.8f ? 2 : 1, false, false));
        }
        if (unholyRatio >= 0.6f) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, unholyRatio >= 0.8f ? 2 : 1, false, false));
        }
    }

    // ---- Right-click: Eclipse Burst ----

    /**
     * The detonation trigger, and the only place that decides a right-click did nothing.
     *
     * <p>Two dispatch paths reach the blade on a right-click, and which one arrives depends only on how
     * far away the target is. Inside the vanilla entity pick range of roughly three blocks the client
     * resolves an entity hit and {@link #interactLivingEntity} runs; past it there is no entity hit and
     * only this runs — and the blade reaches {@value #DETONATE_RANGE} blocks, so most detonations are
     * decided here. Both paths now funnel into {@link #detonate}, which is the only code that fires a
     * burst.
     */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.pass(stack);

        LivingEntity target = findMarkedTarget(sp);
        if (target != null && detonate(sp, target, stack)) {
            return InteractionResultHolder.success(stack);
        }

        // The hint is worth showing only when the wielder was plainly aiming at something. A right-click
        // at open air or a wall stays silent; a right-click at a hostile that is not ready explains
        // itself. detonatedThisTick keeps the message off the screen when interactLivingEntity already
        // burst this tick and left nothing for the look search to find.
        if (!detonatedThisTick(sp) && findAimedHostile(sp) != null) {
            hintNotReady(sp);
        }
        return InteractionResultHolder.pass(stack);
    }

    /**
     * Right-click landing directly on a mob.
     *
     * <p>Everything that is not an actual detonation returns {@code PASS} now, on both sides. It used to
     * return {@code sidedSuccess(isClientSide())} for anything the blade did not handle, which is
     * {@code CONSUME} on the server and {@code SUCCESS} on the client — so pointing at a villager, a
     * tamed wolf or an armour stand swallowed the right-click whole: the client never fell through to
     * {@code useItem}, no use packet was sent, and the blade did nothing at all. It returned
     * {@code CONSUME} for an under-marked hostile too, which stopped {@link #use} from looking past it at
     * the marked target standing behind it.
     *
     * <p>The client also has nothing to decide with. Marks live in the target's server-side persistent
     * data, so a client-side call would read zero no matter what — it passes and lets the server answer.
     */
    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResult.PASS;
        if (!isDetonatableTarget(player, target)) return InteractionResult.PASS;
        return detonate(sp, target, stack) ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    /**
     * Explicit primary-target eligibility for Eclipse Blade marks and direct detonation.
     *
     * <p>Eclipse stacks work on every living non-player mob the wielder deliberately strikes
     * (including golems, neutral mobs, test dummies, villagers, and bosses), while never marking
     * players, armor stands, the wielder, or allied team members. Secondary splash AoE in
     * {@link #triggerEclipse} stays gated on {@link WeaponTargeting#isHostile} so allies and
     * bystanders are never harmed accidentally.
     */
    private static boolean isDetonatableTarget(Player wielder, LivingEntity target) {
        if (target == null || !target.isAlive() || target.isSpectator()) return false;
        if (target instanceof Player) return false;
        if (target instanceof net.minecraft.world.entity.decoration.ArmorStand) return false;
        if (wielder != null) {
            if (target == wielder) return false;
            if (target.isAlliedTo(wielder) || wielder.isAlliedTo(target)) return false;
        }
        return true;
    }

    /**
     * Clear, burst, cool down — the whole detonation, in one place on the server.
     *
     * <p>{@link #use} and {@link #interactLivingEntity} each used to carry their own copy of this
     * sequence. Beyond the duplication that meant two places to keep in step with the cooldown and with
     * the mark broadcast, and no single point at which "exactly once" could be enforced.
     *
     * <p>A single right-click legitimately produces two server packets in the same tick — an interact
     * packet from the entity hit and a use packet from the fall-through — so both paths can arrive for
     * one player action. The cooldown set at the end of the first stops the second, and
     * {@link #claimDetonation} stops it again for the case where the cooldown is zero or a future stage
     * makes it so. Returns whether a burst actually happened, so the caller can report the interaction
     * honestly instead of consuming an action it did not use.
     */
    private boolean detonate(ServerPlayer player, LivingEntity target, ItemStack stack) {
        int[] marks = readMarks(target);
        if (marks[0] < MAX_MARKS) return false;
        if (!claimDetonation(player)) return false;

        clearMarks(target);
        broadcastMarksClear(target);
        triggerEclipse(player, target, marks[1], stack);
        player.getCooldowns().addCooldown(this, cooldownTicks(stack));
        return true;
    }

    private int cooldownTicks(ItemStack stack) {
        return LegendaryStage.of(stack) >= LegendaryStage.STAGE_ABSOLUTE
                ? COOLDOWN_TICKS_ABSOLUTE
                : COOLDOWN_TICKS;
    }

    private static boolean detonatedThisTick(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        // contains() rather than a zero check: game time is genuinely 0 on the first tick of a new world.
        return data.contains(KEY_LAST_DETONATE)
                && data.getLong(KEY_LAST_DETONATE) == player.level().getGameTime();
    }

    /** Take the tick's one detonation, or report that it is already taken. */
    private static boolean claimDetonation(ServerPlayer player) {
        if (detonatedThisTick(player)) return false;
        player.getPersistentData().putLong(KEY_LAST_DETONATE, player.level().getGameTime());
        return true;
    }

    private static void hintNotReady(ServerPlayer player) {
        long now = player.level().getGameTime();
        CompoundTag data = player.getPersistentData();
        long last = data.getLong(KEY_FAIL_HINT);
        if (last == 0L || now - last > FAIL_HINT_INTERVAL || now < last) {
            data.putLong(KEY_FAIL_HINT, now);
            player.displayClientMessage(Component.translatable("message.duality.eclipse_blade.not_ready", MAX_MARKS)
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC), true);
        }
    }

    /**
     * The detonation, in three profiles.
     *
     * <p>The split used to be inert: holy damage and unholy damage were computed from the two ratios
     * and then added back together, so every detonation dealt the same total and applied both Weakness
     * and Slowness at the same amplifier no matter which marks had landed. Five holy marks and five
     * unholy marks were the same attack with different particles.
     *
     * <p>Now the ratio picks the shape. Holy widens the blast and lengthens Weakness; unholy tightens
     * it and stacks Slowness by the number of unholy marks. The Stage 2 branch adds its side's own
     * sustain — allies healed for Holy, life drained for Unholy — and Eclipse Absolute alone can read a
     * near-even split as a third outcome instead of a diluted one.
     */
    private void triggerEclipse(ServerPlayer player, LivingEntity target, int holyCount, ItemStack stack) {
        int stage = LegendaryStage.of(stack);
        boolean holyForged = stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isHolyBranch(stack);
        boolean unholyForged = stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isUnholyBranch(stack);

        int unholyCount = MAX_MARKS - holyCount;
        float holyRatio = (float) holyCount / MAX_MARKS;
        float unholyRatio = 1f - holyRatio;

        boolean fullAlign = (holyCount == MAX_MARKS || unholyCount == MAX_MARKS);
        // Five marks can never split evenly, so 3/2 is as close to the eclipse as the blade gets.
        boolean equilibrium = stage >= LegendaryStage.STAGE_ABSOLUTE && Math.abs(holyCount - unholyCount) <= 1;

        float mult = equilibrium ? BURST_MULT_EQUILIBRIUM : fullAlign ? BURST_MULT_FULL_ALIGN : 1.0f;
        float stageMult = stage >= LegendaryStage.STAGE_ABSOLUTE
                ? STAGE3_BURST_MULT
                : stage == LegendaryStage.STAGE_ADVANCED ? STAGE2_BURST_MULT : 1.0f;
        float totalDmg = BASE_BURST_DMG * mult * stageMult;

        double radius = equilibrium ? 5.0 : 2.5 + 2.0 * holyRatio;
        if (holyForged) radius += 1.0;

        AABB area = target.getBoundingBox().inflate(radius);
        List<LivingEntity> hit = target.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> e == target || WeaponTargeting.isHostile(player, e));

        // Attributed to the wielder rather than to anonymous magic. damageSources().magic() returns a
        // cached entity-less source, so getEntity() was null for every detonation kill and the whole
        // on-kill chain silently did nothing: Soul Harvest bailed at its ServerPlayer check, MobRarityLoot
        // failed its player-kill gate so rarity drops never rolled, and the mob awarded no XP or
        // player-credited loot. The target stays the direct entity, which is what keeps the blast out of
        // Corrupted Edge — EclipseBladeEvents.onAttack scales melee only, gating on getDirectEntity().
        // indirectMagic also belongs to #minecraft:bypasses_armor, giving burst clean armor penetration.
        var blast = player.level().damageSources().indirectMagic(target, player);

        double knockStrength = (fullAlign || equilibrium) ? 0.65 : 0.38;
        float dealt = 0f;
        for (LivingEntity e : hit) {
            boolean primary = e == target;
            float dmg = primary ? totalDmg : totalDmg * SPLASH_MULT;
            // Clear hit invulnerability so right-clicking immediately after the 5th swing always deals
            // full Eclipse Burst damage instead of being swallowed or reduced by vanilla hurtTime.
            e.invulnerableTime = 0;
            e.hurt(blast, dmg);
            dealt += dmg;

            // Crisp radial shockwave knockback + subtle upward lift for tangible detonation feel.
            double kx = e.getX() - target.getX();
            double kz = e.getZ() - target.getZ();
            double kLen = Math.sqrt(kx * kx + kz * kz);
            if (primary || kLen < 1.0e-4) {
                kx = target.getX() - player.getX();
                kz = target.getZ() - player.getZ();
                kLen = Math.sqrt(kx * kx + kz * kz);
            }
            if (kLen > 1.0e-4) {
                double falloff = primary ? 1.0 : 0.72;
                e.push((kx / kLen) * knockStrength * falloff, primary ? 0.24 : 0.18, (kz / kLen) * knockStrength * falloff);
                e.hurtMarked = true;
            }

            // Brief micro-stagger (hitstop punch) on Total Eclipse / Equilibrium primary hits.
            if (primary && (fullAlign || equilibrium)) {
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 12, 3, false, false));
            }

            if (equilibrium || holyCount > 0) {
                int amp = equilibrium ? 2 : holyRatio >= 0.8f ? 2 : holyRatio >= 0.5f ? 1 : 0;
                int duration = equilibrium ? 140 : (int) (40 + 100 * holyRatio);
                e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, amp, false, false));
            }
            if (equilibrium || unholyCount > 0) {
                // Slowness stacks with the unholy marks that actually landed, not with the blast.
                int amp = equilibrium ? 2 : Mth.clamp(unholyCount - 1 + (unholyForged ? 1 : 0), 0, 3);
                int duration = equilibrium ? 140 : (int) (40 + 100 * unholyRatio);
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, amp, false, false));
            }
        }

        // Stage 2 Holy: the blast mends whoever stands with the wielder.
        if (holyForged && (equilibrium || holyRatio >= 0.6f)) {
            float heal = equilibrium ? 6f : (2f + 4f * holyRatio);
            player.heal(heal);
            for (LivingEntity ally : target.level().getEntitiesOfClass(LivingEntity.class, area,
                    e -> WeaponTargeting.isAlly(player, e))) {
                ally.heal(heal * 0.5f);
            }
        }

        // Stage 2 Unholy: the blast feeds back what it took.
        if (unholyForged && (equilibrium || unholyCount > 0) && dealt > 0f) {
            player.heal(dealt * 0.15f * (equilibrium ? 1f : unholyRatio));
        }

        playDetonationSound(player, target, equilibrium, fullAlign, holyRatio);
        spawnDetonationVfx(player.serverLevel(), target, equilibrium, holyRatio, stage);
        ModNetwork.CHANNEL.send(
                net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY.with(() -> target),
                new EclipseBurstVfxPacket(
                        target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                        player.getYRot(), player.getXRot(),
                        EclipseVisualState.fromBurstProfile(equilibrium, holyRatio),
                        MAX_MARKS, stage, fullAlign, equilibrium));
    }

    /**
     * Detonation audio. All three cues are Duality sound events composed from vanilla sound files in
     * {@code sounds.json}; no custom .ogg asset is referenced.
     */
    private void playDetonationSound(ServerPlayer player, LivingEntity target,
                                     boolean equilibrium, boolean fullAlign, float holyRatio) {
        var event = equilibrium ? ModSounds.ECLIPSE_DETONATE_BALANCE.get()
                : holyRatio >= 0.5f ? ModSounds.ECLIPSE_DETONATE_HOLY.get()
                : ModSounds.ECLIPSE_DETONATE_UNHOLY.get();
        float volume = equilibrium ? 1.0f : fullAlign ? 0.9f : 0.7f;
        player.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                event, SoundSource.PLAYERS, volume, equilibrium ? 1.0f : fullAlign ? 1.4f : 1.2f);
    }

    /**
     * Three detonation shapes, not three palettes: Holy throws a vertical column upward, Unholy blooms
     * outward along the ground, and Eclipse Absolute's equilibrium draws two orbits turning against
     * each other. Vanilla particle types dispatched through {@link ServerLevel#sendParticles}, which is
     * what every other server-side Duality weapon effect uses.
     */
    private void spawnDetonationVfx(ServerLevel level, LivingEntity target,
                                    boolean equilibrium, float holyRatio, int stage) {
        double cx = target.getX();
        double cy = target.getY();
        double cz = target.getZ();
        double mid = cy + target.getBbHeight() * 0.5;
        // Eclipse Absolute pushes more of everything.
        int density = stage >= LegendaryStage.STAGE_ABSOLUTE ? 2 : 1;

        level.sendParticles(ParticleTypes.FLASH, cx, mid, cz, 1, 0, 0, 0, 0);

        if (equilibrium) {
            // Counter-rotating twin orbit: white END_ROD one way, silver GLOW the other.
            int steps = 16 * density;
            for (int i = 0; i < steps; i++) {
                double a = Math.PI * 2 * i / steps;
                double r = 1.1;
                level.sendParticles(ParticleTypes.END_ROD,
                        cx + Math.cos(a) * r, mid + 0.25, cz + Math.sin(a) * r,
                        1, -Math.sin(a) * 0.22, 0.0, Math.cos(a) * 0.22, 0.6);
                level.sendParticles(ParticleTypes.GLOW,
                        cx + Math.cos(-a) * r, mid - 0.25, cz + Math.sin(-a) * r,
                        1, Math.sin(-a) * 0.22, 0.0, -Math.cos(-a) * 0.22, 0.6);
            }
            level.sendParticles(ParticleTypes.FIREWORK, cx, mid, cz, 6 * density, 0.2, 0.2, 0.2, 0.05);
            return;
        }

        if (holyRatio >= 0.5f) {
            // Rising column of light plus a firework flash at its head.
            int height = 8 * density;
            for (int i = 0; i < height; i++) {
                double y = cy + i * 0.35;
                level.sendParticles(ParticleTypes.END_ROD, cx, y, cz,
                        2, 0.12, 0.02, 0.12, 0.02);
            }
            level.sendParticles(ParticleTypes.FIREWORK,
                    cx, cy + height * 0.35, cz, 8 * density, 0.25, 0.1, 0.25, 0.08);
            return;
        }

        // Ground bloom: soul fire driven outward flat, dragon breath pooling where it lands.
        int spokes = 12 * density;
        for (int i = 0; i < spokes; i++) {
            double a = Math.PI * 2 * i / spokes;
            double vx = Math.cos(a) * 0.3;
            double vz = Math.sin(a) * 0.3;
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    cx + Math.cos(a) * 0.4, cy + 0.15, cz + Math.sin(a) * 0.4,
                    1, vx, 0.0, vz, 0.5);
            level.sendParticles(ParticleTypes.DRAGON_BREATH,
                    cx + Math.cos(a) * 1.2, cy + 0.05, cz + Math.sin(a) * 1.2,
                    2, 0.15, 0.0, 0.15, 0.01);
        }
    }

    /**
     * Push a target's mark state to every client tracking it, or clear it with a null list — the signal
     * {@link BladeMarksSyncPacket} already defines.
     *
     * <p>Addressed to the trackers rather than the wielder because the store lives on the marked entity,
     * not on the blade. Sending only to the attacker meant a second player with a blade saw whatever
     * their own last hit had put in their client map, which for a target someone else had brought to five
     * marks was nothing at all; and after a dimension change or a relog the wielder's own map was empty
     * while the entity still carried the marks. One store, one broadcast, one view of it.
     */
    private static void broadcastMarks(LivingEntity target, List<Boolean> marks) {
        if (target.level().isClientSide()) return;
        ModNetwork.CHANNEL.send(
                net.minecraftforge.network.PacketDistributor.TRACKING_ENTITY.with(() -> target),
                new BladeMarksSyncPacket(target.getId(), marks));
    }

    private static void broadcastMarksClear(LivingEntity target) {
        broadcastMarks(target, null);
    }


    /**
     * Mark type roll. The relic's active state is the main lever; a Stage 2 branch tilts it further,
     * which is what makes the branch visible before the detonation ever happens.
     *
     * <p>Eclipse Absolute drops the branch tilt on purpose — its signature profile needs a near-even
     * split, and a blade that keeps forcing one side cannot reach one.
     */
    private boolean rollHolyMark(ServerPlayer player, ItemStack stack) {
        PlayerDualityData data = player.getCapability(DualityCapability.PLAYER_DUALITY_DATA).orElse(null);
        DualityState state = (data != null && data.hasRelicEquipped()) ? data.getActiveState() : null;

        float holyChance;
        if (state == DualityState.HOLY) {
            holyChance = HOLY_ROLL_ALIGNED;
        } else if (state == DualityState.UNHOLY) {
            holyChance = 1f - HOLY_ROLL_ALIGNED;
        } else {
            holyChance = HOLY_ROLL_NEUTRAL;
        }

        if (LegendaryStage.of(stack) == LegendaryStage.STAGE_ADVANCED) {
            if (LegendaryStage.isHolyBranch(stack)) holyChance += BRANCH_ROLL_BIAS;
            else if (LegendaryStage.isUnholyBranch(stack)) holyChance -= BRANCH_ROLL_BIAS;
        }

        return player.getRandom().nextFloat() < Mth.clamp(holyChance, 0.05f, 0.95f);
    }

    /**
     * The target a right-click should detonate: the aimed hostile that is actually carrying a full set of
     * marks.
     *
     * <p>This is the reported bug. The search used to consider every hostile and only afterwards check
     * whether the one it had settled on was marked, so a single unmarked mob anywhere near the look ray
     * — a skeleton wandering between the wielder and the target, a zombie shoulder to shoulder with it —
     * became the answer, reported zero marks, and printed "not ready" while the marked target stood
     * plainly in view. The requirement belongs in the candidate filter, not after the fact: if it is not
     * ready to detonate it is not a detonation target, and the search should look past it.
     */
    @Nullable
    private LivingEntity findMarkedTarget(ServerPlayer player) {
        return selectAimedHostile(player, entity -> readMarks(entity)[0] >= MAX_MARKS);
    }

    /** Any aimed hostile, marked or not. Only used to decide whether the "not ready" hint is warranted. */
    @Nullable
    private LivingEntity findAimedHostile(ServerPlayer player) {
        return selectAimedHostile(player, entity -> true);
    }

    /**
     * Nearest hostile the wielder is aiming at within {@value #DETONATE_RANGE} blocks, in line of sight
     * and passing {@code requirement}.
     *
     * <p>The geometry lives in {@link EclipseBladeTargeting}, which mirrors how the rest of Duality
     * resolves a single target and can be asserted headlessly. This method's job is only to decide who is
     * eligible.
     *
     * <p>Occlusion is checked twice over, and deliberately. The look segment stops at the first solid
     * block, which keeps the ray a line rather than letting it march through terrain; and every candidate
     * must also pass {@code hasLineOfSight}, which is what keeps the cone fallback honest — the cone is
     * given the blade's full range on purpose, because a wall two blocks ahead should not hide a target
     * off to one side standing in the open. Fluids are ignored in both, so detonating into water works.
     */
    @Nullable
    private LivingEntity selectAimedHostile(ServerPlayer player, Predicate<LivingEntity> requirement) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 far = eye.add(look.scale(DETONATE_RANGE));

        BlockHitResult wall = player.level().clip(new ClipContext(eye, far,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double reach = wall.getType() == HitResult.Type.MISS
                ? DETONATE_RANGE
                : eye.distanceTo(wall.getLocation());

        AABB searchBox = player.getBoundingBox().inflate(DETONATE_RANGE);
        List<LivingEntity> candidates = player.level().getEntitiesOfClass(LivingEntity.class, searchBox,
                e -> isDetonatableTarget(player, e) && player.hasLineOfSight(e) && requirement.test(e));
        if (candidates.isEmpty()) return null;

        List<AABB> boxes = new ArrayList<>(candidates.size());
        for (LivingEntity candidate : candidates) {
            boxes.add(candidate.getBoundingBox());
        }

        int picked = EclipseBladeTargeting.pick(eye, look, reach, DETONATE_RANGE, boxes);
        return picked == EclipseBladeTargeting.NONE ? null : candidates.get(picked);
    }

    // ---- Display ----

    /**
     * Stage-specific names, following {@link ElementSigilItem}'s precedent of overriding the display
     * name rather than registering a second item per stage.
     */
    @Override
    public Component getName(ItemStack stack) {
        int stage = LegendaryStage.of(stack);
        if (stage >= LegendaryStage.STAGE_ABSOLUTE) {
            return Component.translatable("item.duality.eclipse_blade.stage3");
        }
        if (stage == LegendaryStage.STAGE_ADVANCED) {
            if (LegendaryStage.isHolyBranch(stack)) {
                return Component.translatable("item.duality.eclipse_blade.stage2.holy");
            }
            if (LegendaryStage.isUnholyBranch(stack)) {
                return Component.translatable("item.duality.eclipse_blade.stage2.unholy");
            }
        }
        return super.getName(stack);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return LegendaryStage.of(stack) >= LegendaryStage.STAGE_ADVANCED || super.isFoil(stack);
    }

    /**
     * Tooltip is translated end to end. It used to be eighteen hardcoded {@code Component.literal}
     * lines, which no language pack could reach and which described Corrupted Edge as damage that
     * "scales with soul corruption" without ever saying that a Holy wielder's scaling is downward.
     */
    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendDualIdentity(tooltip, EquipmentRarity.LEGENDARY);
        int stage = LegendaryStage.of(stack);
        boolean absolute = stage >= LegendaryStage.STAGE_ABSOLUTE;
        int cooldown = absolute ? COOLDOWN_TICKS_ABSOLUTE : COOLDOWN_TICKS;

        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.title")
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.stage",
                        stage, LegendaryStage.STAGE_ABSOLUTE, stageName(stack, stage))
                .withStyle(ChatFormatting.AQUA));
        // The rungs above this stack, priced from the bench's own step table. Without it the stage
        // line is a claim about a path the game never shows the door to.
        ForgeTooltip.appendNextForge(tooltip, stack);
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.relic")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.lore1")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.lore2")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.marks.header", MAX_MARKS)
                .withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.marks.roll",
                        pct(HOLY_ROLL_ALIGNED), pct(HOLY_ROLL_ALIGNED),
                        pct(HOLY_ROLL_NEUTRAL), pct(1f - HOLY_ROLL_NEUTRAL))
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.marks.duration",
                        markDuration(stage) / 20)
                .withStyle(ChatFormatting.DARK_GRAY));
        if (stage == LegendaryStage.STAGE_ADVANCED && LegendaryStage.isHolyBranch(stack)) {
            tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.marks.bias_holy",
                            pct(BRANCH_ROLL_BIAS))
                    .withStyle(ChatFormatting.DARK_GRAY));
        } else if (stage == LegendaryStage.STAGE_ADVANCED && LegendaryStage.isUnholyBranch(stack)) {
            tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.marks.bias_unholy",
                            pct(BRANCH_ROLL_BIAS))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.add(Component.empty());

        // The base is stated, not just the multiplier it is multiplied by. "x2 damage" on the line below
        // had nothing to be twice of anywhere on the tooltip, so the detonation's size was the one number
        // a player could only learn by hitting something and reading the health bar.
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.detonate.header",
                        MAX_MARKS, plain(BASE_BURST_DMG), String.format("%.1f", cooldown / 20.0))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.detonate.holy")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.detonate.unholy")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.detonate.full",
                        MAX_MARKS, plain(BURST_MULT_FULL_ALIGN))
                .withStyle(ChatFormatting.GOLD));
        if (absolute) {
            tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.detonate.balance",
                            plain(BURST_MULT_EQUILIBRIUM))
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.detonate.allies")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.empty());

        // The branch gift survives the final forge — triggerEclipse gates it on STAGE_ADVANCED or
        // better, and LegendaryStage.upgrade has Stage 3 inherit the one branch it was forged from
        // rather than gaining both. This block used to be Stage 2 only, so an Absolute blade listed
        // no gift at all while its own line claimed it had "both forge gifts": the branch it does
        // carry was invisible, and the branch it does not was advertised.
        if (stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isHolyBranch(stack)) {
            tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.branch.holy")
                    .withStyle(ChatFormatting.YELLOW));
        } else if (stage >= LegendaryStage.STAGE_ADVANCED && LegendaryStage.isUnholyBranch(stack)) {
            tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.branch.unholy")
                    .withStyle(ChatFormatting.DARK_PURPLE));
        }
        if (absolute) {
            tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.branch.absolute")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (stage >= LegendaryStage.STAGE_ADVANCED) {
            tooltip.add(Component.empty());
        }

        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.header")
                .withStyle(ChatFormatting.DARK_PURPLE));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.edge_unholy",
                        (int) (EclipseBladeEvents.UNHOLY_MAX_BONUS * 100f))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.edge_holy",
                        (int) (EclipseBladeEvents.HOLY_MAX_PENALTY * 100f))
                .withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.harvest_holy",
                        EclipseBladeEvents.HARVEST_HOLY_CLEANSE)
                .withStyle(ChatFormatting.GRAY));
        // Split in two because the Unholy half charges corruption for the heal, and one line reading
        // "restore health / cleanse corruption" implied both sides only gave.
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.harvest_unholy",
                        plain(EclipseBladeEvents.HARVEST_UNHOLY_HEAL / 2f),
                        EclipseBladeEvents.HARVEST_UNHOLY_CORRUPTION)
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.duality.eclipse_blade.tooltip.passives.presence",
                        plain((float) EclipseBladeEvents.PRESENCE_RADIUS))
                .withStyle(ChatFormatting.GRAY));
    }

    /** {@code 2.0f} as "2" and {@code 1.75f} as "1.75", so a tooltip multiplier reads the way a player writes it. */
    private static String plain(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }

    /** {@code 0.75f} as "75", so a tooltip percentage reads the way a player writes it. */
    private static int pct(float fraction) {
        return Math.round(fraction * 100f);
    }

    private static Component stageName(ItemStack stack, int stage) {
        if (stage >= LegendaryStage.STAGE_ABSOLUTE) {
            return Component.translatable("item.duality.eclipse_blade.stage3");
        }
        if (stage == LegendaryStage.STAGE_ADVANCED) {
            if (LegendaryStage.isHolyBranch(stack)) {
                return Component.translatable("item.duality.eclipse_blade.stage2.holy");
            }
            if (LegendaryStage.isUnholyBranch(stack)) {
                return Component.translatable("item.duality.eclipse_blade.stage2.unholy");
            }
        }
        return Component.translatable("item.duality.eclipse_blade");
    }

    // ---- 3D GeckoLib poly_mesh item renderer (static rig, clean vanilla arm swings only) ----

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private final BlockEntityWithoutLevelRenderer renderer =
                    new com.ember.duality.eclipse.client.EclipseBladeItemRenderer();

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return this.renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Intentionally empty: static sculpted solar-lunar greatsword uses clean vanilla arm swings only.
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
