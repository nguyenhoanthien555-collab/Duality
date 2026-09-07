package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.threat.ThreatAPI;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Soulreaper's two server-side halves: when the execute fires, and when a kill is worth a soul.
 *
 * <p>They are deliberately separate. A soul is <em>kill credit</em> -- who finished a Legendary or Godlike target
 * while holding the weapon -- and an execute is a <em>threshold</em>. Neither is a condition of the other: an
 * execute on a common zombie pays nothing, and a Legendary boss ground down by ordinary swings pays its soul
 * without ever entering the window. Tying the two together is what made the ramp unreachable, because it made
 * the reward for reaching the window a condition of widening it.
 *
 * <h2>Why the execute needs three hooks and not one</h2>
 * It used to live only in {@code SoulreaperItem.hurtEnemy}, which vanilla calls from exactly one place: inside
 * {@code if (flag5)} in {@code Player.attack}, where {@code flag5 = target.hurt(source, amount)}, and only ever
 * with the main-hand stack. {@code LivingEntity.hurt} returns false whenever the ten-tick invulnerability gate
 * swallows the hit, whenever {@code isInvulnerableTo} answers, whenever the target is already dying, and
 * whenever {@code LivingAttackEvent} is cancelled -- so on those swings the execute check was never reached at
 * all. With Duality's own burn, bleed and reaction damage refreshing {@code invulnerableTime} constantly, that
 * is most of the swings on a boss, and it is the whole of the "execute only happens sometimes" report.
 *
 * <p>So the decision is taken at every point where it can be taken correctly:
 * <ul>
 *   <li>{@link #onAttack} -- before {@code hurt} is called, so no vanilla rejection can hide it, and from either
 *       hand. This is the fix; the other two are completeness.</li>
 *   <li>{@link #onDamage} -- the exact post-hit health, for the swing that pushes a target into the window.
 *       Decides only; it may not kill from there, for the reason in its own note.</li>
 *   <li>{@link #onTick} -- carries out what {@link #onDamage} decided, one tick later, outside {@code hurt}.</li>
 * </ul>
 * All three share {@link SoulreaperItem#tryExecute}, and through it the one-shot flag on the victim, so however
 * many of them fire for one swing the target dies once and the notice is sent once.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class SoulreaperEvents {

    /**
     * Per-corpse flag marking a death that has already paid a soul.
     *
     * <p>Written on the victim before the soul is banked, so one death pays once however many times the hook
     * fires -- and so a second wielder cannot bank the same corpse behind the first. A counter on the player
     * would not do this: the thing being spent is the death, and the death is what has to remember.
     */
    public static final String KEY_CREDITED = "duality_soulreaper_credited";

    /**
     * Souls on the weapon at the moment a hit decided an execute that could not be carried out yet.
     *
     * <p>Presence of this key is the pending mark; the value is the snapshot. It is a snapshot and not a re-read
     * because the weapon may gain a soul between the decision and the completion -- the same swing can finish
     * something else, or another handler can bank one -- and a completion answering from the wider threshold
     * would be executing a target that was never inside the window it was judged against.
     */
    public static final String KEY_PENDING_SOULS = "duality_soulreaper_pending_souls";

    /** Who the pending execute belongs to. Stored as an id, because the player is not the victim's to hold. */
    public static final String KEY_PENDING_BY = "duality_soulreaper_pending_by";

    private SoulreaperEvents() {
    }

    /**
     * The swing, before it lands.
     *
     * <p>This is the root-cause fix. {@code AttackEntityEvent} is fired by {@code ForgeHooks.onPlayerAttackTarget}
     * on the first line of {@code Player.attack}, before any of the four paths on which {@code LivingEntity.hurt}
     * returns false has been reached -- before the invulnerability gate, before {@code isInvulnerableTo}, before
     * {@code LivingAttackEvent}. A target already standing inside the execute window therefore dies from a swing
     * that vanilla would have swallowed entirely, which is precisely the case that used to fail.
     *
     * <p>{@code HIGHEST} so the decision is taken against the state the player swung at, before another handler
     * cancels the attack or moves the target. The event is not cancelled on a successful execute: vanilla's
     * remaining work -- the cooldown reset, the food exhaustion, the sweep -- is all harmless against a corpse,
     * since {@code hurt} simply returns false for a dying entity, and skipping it would be a behaviour change
     * wider than the bug.
     *
     * <p>The invulnerability check is the real one and not a shortcut. A target that genuinely cannot be hurt by
     * this player -- another player in a protected region, a mob under a difficulty that disables damage -- must
     * not be executable either, or the execute becomes a way round the damage rules rather than a part of them.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) return;
        if (!(player instanceof ServerPlayer server)) return;
        if (!(event.getTarget() instanceof LivingEntity target)) return;
        if (target == player) return;
        if (!target.isAlive() || !target.isAttackable()) return;
        if (target.isInvulnerableTo(server.damageSources().playerAttack(server))) return;

        ItemStack weapon = SoulreaperItem.held(player);
        if (weapon.isEmpty()) return;

        SoulreaperItem.tryExecute(server, target, SoulreaperItem.souls(weapon));
    }

    /**
     * The hit that brings a target into the window, decided exactly rather than predicted.
     *
     * <p>{@code LOWEST} because this has to be the last word on the amount. Duality reduces and amplifies damage
     * from four of its own handlers at {@code LOW} and {@code NORMAL}, and {@code ForgeHooks.onLivingDamage} is
     * itself fired from {@code actuallyHurt} after armour, enchantment protection, magic reduction and absorption
     * hearts have already come off, so at {@code LOWEST} {@code event.getAmount()} is exactly the number
     * {@code setHealth} is about to subtract. The post-hit health is arithmetic, not an estimate -- which is why
     * this hook and not {@code LivingHurtEvent}, where the amount is still provisional.
     *
     * <h2>Why this only marks, and does not kill</h2>
     * We are inside {@code LivingEntity.hurt} here, and killing from inside it breaks two vanilla invariants.
     * {@code die()} fires {@code LivingDeathEvent} <em>before</em> its own {@code !isRemoved() && !dead} guard, so
     * vanilla's trailing {@code this.die(src)} at the end of {@code hurt} would fire a second
     * {@code LivingDeathEvent} for one death -- double-counting it for every listener in the mod, soul credit
     * included. And {@code checkTotemDeathProtection} runs after us and can set health back to 1, leaving an
     * entity that is {@code dead == true} at 1 HP; since {@code tickDeath} is gated on {@code isDeadOrDying} it
     * would then never be removed. So the decision is recorded and {@link #onTick} carries it out a tick later,
     * outside {@code hurt}, where {@code die} is safe.
     *
     * <p>{@code getDirectEntity() == player} keeps this to melee. An arrow or a thrown potion from a player who
     * happens to be carrying a Soulreaper is not a Soulreaper swing.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (event.getSource().getDirectEntity() != player) return;
        if (victim == player) return;

        CompoundTag data = victim.getPersistentData();
        if (data.getBoolean(SoulreaperItem.KEY_EXECUTED)) return;

        ItemStack weapon = SoulreaperItem.held(player);
        if (weapon.isEmpty()) return;

        int souls = SoulreaperItem.souls(weapon);
        float after = SoulreaperRules.healthAfter(victim.getHealth(), event.getAmount());
        if (!SoulreaperRules.isExecutable(after, victim.getMaxHealth(), souls)) return;

        data.putInt(KEY_PENDING_SOULS, souls);
        data.putUUID(KEY_PENDING_BY, player.getUUID());
    }

    /**
     * Carry out a pending execute, at the first safe moment after the hit that decided it.
     *
     * <p>{@code LivingTickEvent} is fired by {@code ForgeHooks.onLivingTick} on the first line of
     * {@code LivingEntity.tick()}, which is outside {@code hurt} and outside {@code actuallyHurt} -- so the kill
     * here produces one {@code LivingDeathEvent}, after vanilla's own totem check has had its say, and cannot
     * strand a death-protected entity. It is also what closes the last gap in the old implementation: an off-hand
     * Soulreaper never reached {@code hurtEnemy} at all, because vanilla passes that method the main-hand stack.
     *
     * <p>The mark is cleared unconditionally, before anything is attempted. That is deliberate: a mark that
     * survived a failed completion would be retried every tick for the life of the entity, and an execute that
     * keeps retrying is a passive aura, not a swing. One hit, one attempt.
     *
     * <p>{@link SoulreaperItem#tryExecute} then re-reads live health, so a target healed back out of the window
     * in the intervening tick is spared -- the snapshot is the souls, never the health.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTick(LivingEvent.LivingTickEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;

        CompoundTag data = victim.getPersistentData();
        if (!data.contains(KEY_PENDING_SOULS)) return;

        int souls = data.getInt(KEY_PENDING_SOULS);
        UUID by = data.hasUUID(KEY_PENDING_BY) ? data.getUUID(KEY_PENDING_BY) : null;
        data.remove(KEY_PENDING_SOULS);
        data.remove(KEY_PENDING_BY);

        if (by == null) return;
        if (!(victim.level().getPlayerByUUID(by) instanceof ServerPlayer player)) return;

        SoulreaperItem.tryExecute(player, victim, souls);
    }

    /**
     * A boss died. Decide whether it was worth a soul, and to whom.
     *
     * <p>Driven off {@link net.minecraft.world.damagesource.DamageSource#getEntity()} -- who actually dealt the
     * killing blow -- and not off a claim list or a proximity scan. Soulreaper's souls are explicitly not
     * assists: the specification wants no soul when another player caused the kill, and no soul for merely
     * having damaged the boss, so the one thing the gate may read is who finished it.
     *
     * <p>{@link ThreatAPI#getTier} rather than the Boss Framework's live encounter context, because a boss that
     * has just died may no longer have one; {@code ThreatAPI} resolves from the predefined registry and the
     * entity's own rarity tag, both of which survive the death.
     *
     * <p>Nothing here asks whether the target was executed, and nothing here executes. The soul is paid for
     * finishing the target, by whatever means finished it -- see {@link SoulreaperRules#grantsSoul} for why the
     * old {@code BossAPI.isBoss} gate had to go with it.
     */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        if (!(victim.level() instanceof ServerLevel level)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;

        // Either hand, and the stack the soul is banked into is the same one the gate was answered from, so it
        // cannot pass on one Soulreaper and then fill a different board. held() searches the main hand first
        // and stops there, so two Soulreapers are one grant rather than two.
        ItemStack weapon = SoulreaperItem.held(player);
        boolean holdsSoulreaper = !weapon.isEmpty();

        CompoundTag data = victim.getPersistentData();
        boolean credited = data.getBoolean(KEY_CREDITED);

        ThreatTier tier = ThreatAPI.getTier(victim);

        if (!SoulreaperRules.grantsSoul(tier, holdsSoulreaper, credited)) return;

        // Spent before it is banked. If the flag were written after the grant, a hook that fired twice inside
        // one death would find it unset both times.
        data.putBoolean(KEY_CREDITED, true);

        // Mutates the live held stack rather than a copy, and that is the whole of the tooltip synchronisation:
        // the server's stack now differs from the client's, and ServerPlayer's containerMenu.broadcastChanges
        // compares the two with ItemStack.matches every tick -- NBT included -- so the new count and the new
        // threshold reach the tooltip on the next tick without a packet of our own.
        //
        // False at a full board: the corpse is still spent, but there is nothing to announce.
        if (!SoulreaperItem.addSoul(weapon)) return;

        announce(player, level, victim, SoulreaperItem.souls(weapon));
    }

    /**
     * Tell the wielder what the kill bought, in the same shape Godslayer's Pride announces a trophy.
     *
     * <p>The threshold is in the line rather than only the count, because the count is not the reward -- the
     * percentage is, and a player who has to open a tooltip to find out what changed has not been told.
     */
    private static void announce(ServerPlayer player, ServerLevel level, LivingEntity victim, int souls) {
        boolean full = souls >= SoulreaperItem.MAX_SOULS;

        player.displayClientMessage(Component.translatable(
                        full ? "item.duality.soulreaper.message.full"
                             : "item.duality.soulreaper.message.soul",
                        souls, SoulreaperItem.MAX_SOULS, SoulreaperRules.thresholdPercent(souls))
                .withStyle(full ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.DARK_PURPLE), true);

        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16.0;
            level.sendParticles(ParticleTypes.SOUL,
                    victim.getX() + Math.cos(a) * 0.8,
                    victim.getY() + victim.getBbHeight() * 0.5,
                    victim.getZ() + Math.sin(a) * 0.8,
                    1, -Math.cos(a) * 0.12, 0.1, -Math.sin(a) * 0.12, 0.05);
        }
        level.sendParticles(ParticleTypes.SCULK_SOUL,
                player.getX(), player.getY() + 1.0, player.getZ(),
                8, 0.3, 0.5, 0.3, 0.02);

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.SOULREAPER_EXECUTE.get(), SoundSource.PLAYERS,
                full ? 1.0f : 0.8f, full ? 0.6f : 1.3f);
    }
}
