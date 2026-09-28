package com.ember.duality.element.reaction.executor;

import com.ember.duality.Duality;
import com.ember.duality.element.reaction.ReactionContext;
import com.ember.duality.element.reaction.ReactionExecutor;
import com.ember.duality.element.reaction.ReactionResult;
import com.ember.duality.element.reaction.effect.ReactionEffect;
import com.ember.duality.element.reaction.effect.ReactionEffects;
import com.ember.duality.element.reaction.entity.StormCell;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Built-in executor for Storm Cell reaction (Lightning + Wind).
 *
 * <p>Storm Cell deals no damage of its own. It spawns exactly one roaming {@link StormCell} at the
 * reaction contact point; that cell drifts around its anchor for ~4 seconds and discharges a small
 * capped Lightning splash twice - once mid-life, once at expiry. All Storm Cell damage lives at
 * those discharges.
 *
 * <p>The Wind hit that triggered this reaction is untouched: reactions run off
 * {@code ElementEvents.ElementApplied} - a different pipeline from the damage event - and
 * {@code cancelIncoming} stays {@code false}.
 *
 * <p>Both Lightning and Wind are consumed.
 */
public final class StormCellReaction implements ReactionExecutor {

    public static final StormCellReaction INSTANCE = new StormCellReaction();

    private StormCellReaction() {}

    @Override
    public ReactionResult execute(ReactionContext context) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("storm_cell", true);

        LivingEntity target = context.entity();
        if (target != null && !target.level().isClientSide()) {
            // Exactly one cell. ReactionManager calls the executor once per triggered match and
            // breaks out of both loops after consumption, and PROCESSING_ENTITIES blocks
            // re-entrancy, so a single spawn here is structurally guaranteed.
            StormCell cell = new StormCell(target.level());
            cell.moveTo(target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 0.0f, 0.0f);
            cell.setAnchor(target.getX(), target.getZ());
            // The author of the triggering element never gets zapped by their own storm.
            cell.setAuthorId(context.source() == null ? null : context.source().entityId());
            target.level().addFreshEntity(cell);

            Duality.LOGGER.debug("[DUALITY-ELEMENT-TRACE] stage=STORM_CELL_SPAWN target={} pos={},{},{} lifetime={}",
                    target.getUUID(), cell.getX(), cell.getY(), cell.getZ(), StormCell.LIFETIME_TICKS);
        }

        // No DIRECT_DAMAGE effect: the discharges own all Storm Cell damage, so nothing is dealt on
        // contact.
        List<ReactionEffect> effects = List.of(
                ReactionEffects.metadata("storm_cell", true)
        );

        return ReactionResult.of(
                true,  // triggered
                true,  // consume Lightning
                true,  // consume Wind
                false, // cancel incoming - the source Wind damage/effect is never cancelled
                true,  // state changed
                tag,
                effects
        );
    }
}
