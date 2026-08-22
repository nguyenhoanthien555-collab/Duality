package com.ember.duality.equipment.effect.builtin;

import com.ember.duality.Duality;
import com.ember.duality.element.AfflictionSource;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.equipment.effect.EffectParams;
import com.ember.duality.equipment.effect.EquipmentEffect;
import com.ember.duality.equipment.effect.EquipmentEffectContext;
import com.ember.duality.equipment.effect.EquipmentEffectType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Applies a real elemental affliction to the entity on the other side of the trigger.
 *
 * <p>The bridge between equipment and the mod's central system. Until now the two did not touch:
 * equipment could add a percentage to elemental damage, but nothing worn could put an element
 * <em>on</em> anything. That left the reaction matrix reachable only by casting, so a melee build had
 * no way into it at all.
 *
 * <p>This is what makes an elemental relic a decision rather than a number. Applying Ice through
 * attacks sets up the reactions a Fire skill then pays off; the wearer is choosing which half of a
 * combination their equipment covers, and the other half is what they cast.
 *
 * <p>Applications are attributed with {@link AfflictionSource#itemEffect}, so the element system can
 * tell an equipment-driven application from a cast one — the two are balanced separately and a
 * reaction that fires off a relic's Ice should be traceable to the relic.
 *
 * <p>Params:
 * <ul>
 *   <li>{@code element} — namespaced element id (required)</li>
 *   <li>{@code duration} — ticks applied (default 100)</li>
 *   <li>{@code intensity} — application intensity (default 1)</li>
 *   <li>{@code self} — apply to the wearer instead of the target (default false)</li>
 *   <li>{@code particle}, {@code sound} — feedback tokens, see {@link EffectFeedback}</li>
 * </ul>
 */
public final class ApplyElementEffectType implements EquipmentEffectType {

    public static final ResourceLocation ID = new ResourceLocation(Duality.MOD_ID, "apply_element");
    public static final ApplyElementEffectType INSTANCE = new ApplyElementEffectType();

    private ApplyElementEffectType() {
    }

    @Nonnull
    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public boolean execute(@Nonnull EquipmentEffectContext context, @Nonnull EffectParams params) {
        ResourceLocation element = params.getId("element");
        if (element == null) {
            Duality.LOGGER.warn("{}: missing or unparseable 'element' param on {}", ID, context.sourceItemId());
            return false;
        }
        LivingEntity recipient = params.getBoolean("self", false) ? context.wearer() : context.target();
        if (recipient == null || !recipient.isAlive()) {
            return false;
        }
        int duration = params.getInt("duration", 100);
        if (duration <= 0) {
            return false;
        }
        boolean applied = ElementAPI.addElement(recipient, element, duration,
                params.getInt("intensity", 1),
                AfflictionSource.itemEffect(context.wearer().getUUID(), context.sourceItemId()));
        if (!applied) {
            // Refused by the element system — unregistered element, or an immunity. Not a proc.
            return false;
        }
        EffectFeedback.pip(context.level(), recipient, EffectFeedback.particle(params.getString("particle", "")));
        if (params.has("sound")) {
            EffectFeedback.play(context.level(), recipient.position(),
                    EffectFeedback.sound(params.getString("sound", "")), 0.3f, 1.5f);
        }
        return true;
    }

    @Nonnull
    @Override
    public List<Component> describe(@Nonnull EquipmentEffect effect) {
        EffectParams params = effect.params();
        ResourceLocation element = params.getId("element");
        int duration = params.getInt("duration", 100);
        if (element == null || duration <= 0) {
            return List.of();
        }
        String name = EffectDescriptions.title(element.getPath());
        int intensity = params.getInt("intensity", 1);
        String where = params.getBoolean("self", false) ? "yourself" : "the target";
        return List.of(EffectDescriptions.benefit("Applies " + name
                + (intensity > 1 ? " " + intensity : "") + " to " + where
                + " for " + EffectDescriptions.seconds(duration)));
    }
}
