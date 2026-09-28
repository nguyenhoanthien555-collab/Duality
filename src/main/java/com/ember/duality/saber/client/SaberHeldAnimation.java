package com.ember.duality.saber.client;

import com.ember.duality.saber.SaberCombat;
import com.ember.duality.saber.SaberSlashPacket;
import com.ember.duality.saber.SecretSaberItem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoItem;

/**
 * The mesh half of a received swing: starts the held saber's slash clip.
 *
 * <p>{@link SaberSlashPacket} already reaches every tracking client at trigger time — it is what
 * drives the slash ribbon — so the held weapon's clip is triggered from the same packet, on the
 * same client tick. One wire message per swing, one clock: the clip's frame 0 is the swing's tick 0,
 * which is what keeps the mesh, the ribbon and the server's hit window describing the same cut
 * instead of three approximations of one.
 *
 * <p>This is a trigger and nothing more — no state is kept here, and no timing is decided here. The
 * server's {@code SaberAttackState} is the only authority on when a swing starts and when its hit
 * window is open; the clip mirrors those phases because it was authored to them (windup 0–2, active
 * 3–8, recovery 9–13, in ticks at 20 fps).
 *
 * <p>Both tiers share the one clip set — GREEN and BLACK differ in material, never in moveset — so
 * there is nothing tier-aware on this path; the trigger resolves the wielder's held stack, asks
 * GeckoLib for that specific stack's animation manager (the same per-stack id the renderer keys
 * on), and fires the direction's clip on the {@code main} controller.
 */
public final class SaberHeldAnimation {

    private SaberHeldAnimation() {}

    /**
     * Client side, main thread (the packet handler enqueues). Resolves the wielder, finds their
     * saber, and triggers the clip. A wielder this client cannot see, or a saber no longer in their
     * hands, is a stale swing arriving late — silently dropped, exactly like the ribbon treats one.
     */
    public static void onSwing(SaberSlashPacket packet) {
        Player wielder = Minecraft.getInstance().level == null ? null
                : Minecraft.getInstance().level.getPlayerByUUID(packet.wielderId());
        if (wielder == null) return;

        ItemStack stack = SaberCombat.held(wielder);
        if (!(stack.getItem() instanceof SecretSaberItem saber)) return;

        saber.getAnimatableInstanceCache()
                .getManagerForId(GeoItem.getId(stack))
                .tryTriggerAnimation("main", SecretSaberItem.slashClip(packet.direction()));
    }
}
