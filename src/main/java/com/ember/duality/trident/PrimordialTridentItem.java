package com.ember.duality.trident;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.function.Consumer;

/**
 * The ONE item class behind all nine Primordial Trident items, and a vanilla {@link TridentItem}
 * through and through: the melee is the vanilla trident's, the throw is the vanilla charge-and-
 * release, Riptide works if a player anvils it on. The design brief was explicit — the weapon
 * flies out of the hand, but it <em>fights</em> like a trident, so the flight is vanilla
 * projectile physics and this class changes exactly one thing about the throw: the entity it
 * spawns is {@link TridentStrikeEntity}, the weapon's own body.
 *
 * <p>Which Aspect a stack is, is which item it is — {@link #getAspect()} — so the stack itself
 * carries no NBT, and nine registrations of this class share one behaviour surface. The Aspect's
 * effects ride every validated hit: melee through {@link #hurtEnemy}, the throw through the
 * strike entity's {@code onHitEntity}. For the eight unimplemented Aspects everything degrades to
 * an honest "not yet attuned": a plain legendary trident, no effects, one info line in the
 * tooltip.
 *
 * <p>The held weapon is the locked Phase 1 mesh, not a flat sprite: {@link GeoItem} hands the
 * render to the GeckoLib item renderer, which loops the Phase 2 IDLE while the weapon is in hand.
 */
public class PrimordialTridentItem extends TridentItem implements GeoItem {

    /** NBT flag marking an Awakened Tier 2 Primordial Trident. */
    public static final String TAG_AWAKENED = "duality_trident_awakened";

    /** Tier 1 (Primordial) & Tier 2 (Awakened) combat stats. */
    public static final float BASE_MELEE_DAMAGE = 11.0f;
    public static final float BASE_MELEE_SPEED = 1.3f;
    public static final float BASE_THROWN_DAMAGE = 12.0f;
    public static final int BASE_DURABILITY = 1561;

    public static final float AWAKENED_MELEE_DAMAGE = 13.0f;
    public static final float AWAKENED_MELEE_SPEED = 1.4f;
    public static final float AWAKENED_THROWN_DAMAGE = 15.0f;
    public static final int AWAKENED_DURABILITY = 2031;
    public static final double AWAKENED_LOYALTY_SPEED_MULT = 1.40D;

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("IDLE");
    private static final RawAnimation ANIM_COMMAND = RawAnimation.begin().thenPlayAndHold("COMMAND");
    private static final RawAnimation ANIM_ATTACK = RawAnimation.begin().thenPlay("ATTACK_SLASH");

    private static final java.util.UUID EARTH_TOUGHNESS_UUID =
            java.util.UUID.fromString("9e3d5210-1b4c-4c88-9021-41e000000101");
    private static final java.util.UUID EARTH_KB_UUID =
            java.util.UUID.fromString("9e3d5210-1b4c-4c88-9021-41e000000102");
    private static final java.util.UUID LIGHTNING_SPEED_UUID =
            java.util.UUID.fromString("9e3d5210-1b4c-4c88-9021-41e000000103");

    private final TridentAspect aspect;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public PrimordialTridentItem(TridentAspect aspect, Properties properties) {
        super(properties);
        this.aspect = aspect;
    }

    public TridentAspect getAspect() {
        return this.aspect;
    }

    public static boolean isAwakened(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.hasTag()
                && stack.getTag().getBoolean(TAG_AWAKENED);
    }

    public static void setAwakened(ItemStack stack, boolean awakened) {
        if (stack == null || stack.isEmpty()) return;
        if (awakened) {
            stack.getOrCreateTag().putBoolean(TAG_AWAKENED, true);
        } else if (stack.hasTag()) {
            stack.getTag().remove(TAG_AWAKENED);
        }
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return isAwakened(stack) ? AWAKENED_DURABILITY : BASE_DURABILITY;
    }

    @Override
    public boolean isValidRepairItem(ItemStack toRepair, ItemStack repair) {
        return repair.is(net.minecraft.world.item.Items.PRISMARINE_SHARD)
                || repair.is(com.ember.duality.registry.ModItems.PRISMATIC_GEM.get())
                || super.isValidRepairItem(toRepair, repair);
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, net.minecraft.world.item.enchantment.Enchantment enchantment) {
        if (enchantment == net.minecraft.world.item.enchantment.Enchantments.LOYALTY
                || enchantment == net.minecraft.world.item.enchantment.Enchantments.CHANNELING) {
            return false;
        }
        return super.canApplyAtEnchantingTable(stack, enchantment);
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        var enchants = net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantments(book);
        if (enchants.containsKey(net.minecraft.world.item.enchantment.Enchantments.LOYALTY)
                || enchants.containsKey(net.minecraft.world.item.enchantment.Enchantments.CHANNELING)) {
            return false;
        }
        return super.isBookEnchantable(stack, book);
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        if (slot != EquipmentSlot.MAINHAND) {
            return super.getAttributeModifiers(slot, stack);
        }
        boolean awakened = isAwakened(stack);
        double dmg = awakened ? AWAKENED_MELEE_DAMAGE : BASE_MELEE_DAMAGE;
        double spd = awakened ? AWAKENED_MELEE_SPEED : BASE_MELEE_SPEED;
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                BASE_ATTACK_DAMAGE_UUID, "Weapon modifier",
                dmg - 1.0, AttributeModifier.Operation.ADDITION));
        builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(
                BASE_ATTACK_SPEED_UUID, "Weapon modifier",
                spd - 4.0 + (TridentAspectRegistry.WIND.id().equals(this.aspect.id())
                        ? (awakened ? 0.22 : 0.14) : 0.0),
                AttributeModifier.Operation.ADDITION));
        if (TridentAspectRegistry.EARTH.id().equals(this.aspect.id())) {
            builder.put(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(
                    EARTH_TOUGHNESS_UUID, "Worldshard toughness",
                    awakened ? 3.0 : 2.0, AttributeModifier.Operation.ADDITION));
            builder.put(Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(
                    EARTH_KB_UUID, "Worldshard poise",
                    awakened ? 0.35 : 0.25, AttributeModifier.Operation.ADDITION));
        } else if (TridentAspectRegistry.LIGHTNING.id().equals(this.aspect.id())) {
            builder.put(Attributes.MOVEMENT_SPEED, new AttributeModifier(
                    LIGHTNING_SPEED_UUID, "Stormcall stride",
                    awakened ? 0.18 : 0.12, AttributeModifier.Operation.MULTIPLY_BASE));
        }
        return builder.build();
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return isAwakened(stack) || super.isFoil(stack);
    }

    /**
     * The throw — vanilla {@link TridentItem#releaseUsing} with one substitution: the spawned entity
     * is {@link TridentStrikeEntity}, the weapon's own body. The whole trident leaves the hand
     * (removed in survival, kept in creative, exactly as vanilla) and flies as one; it homes back and
     * is caught the vanilla way, so exactly one stack returns. Riptide is preserved unchanged. The
     * launch is the strike-command sound (trident_attack) layered with the mechanical detach — the
     * prongs snapping into flight formation — at low volume so the composite reads as one sound.
     */
    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) {
            return;
        }
        int charge = this.getUseDuration(stack) - timeLeft;
        if (charge < THROW_THRESHOLD_TIME) {
            return;
        }
        int riptide = EnchantmentHelper.getRiptide(stack);
        if (riptide > 0 && !player.isInWaterOrRain()) {
            return;
        }
        if (!level.isClientSide) {
            stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(entity.getUsedItemHand()));
            if (riptide == 0) {
                TridentStrikeEntity strike = new TridentStrikeEntity(level, player, stack);
                strike.shootFromRotation(player, player.getXRot(), player.getYRot(),
                        0.0F, SHOOT_POWER + riptide * 0.5F, 1.0F);
                level.addFreshEntity(strike);
                level.playSound(null, strike, com.ember.duality.registry.ModSounds.TRIDENT_THROW.get(),
                        SoundSource.PLAYERS, 0.95F, isAwakened(stack) ? 1.15F : 1.0F);
                level.playSound(null, strike, com.ember.duality.registry.ModSounds.TRIDENT_ATTACK.get(),
                        SoundSource.PLAYERS, 1.0F, 1.0F);
                level.playSound(null, strike, com.ember.duality.registry.ModSounds.TRIDENT_DETACH.get(),
                        SoundSource.PLAYERS, 0.5F, 1.1F);
                // The whole weapon flew: remove it from the hand in survival, exactly as vanilla
                // TridentItem.releaseUsing does. The strike entity now carries the real stack and
                // returns it on the homecoming; a creative wielder keeps this copy and the entity's
                // pickup is CREATIVE_ONLY, so nothing is ever minted.
                if (!player.getAbilities().instabuild) {
                    player.getInventory().removeItem(stack);
                }
            }
        }

        player.awardStat(Stats.ITEM_USED.get(this));
        if (riptide > 0) {
            float yaw = player.getYRot();
            float pitch = player.getXRot();
            float lx = -Mth.sin(yaw * ((float) Math.PI / 180F)) * Mth.cos(pitch * ((float) Math.PI / 180F));
            float ly = -Mth.sin(pitch * ((float) Math.PI / 180F));
            float lz = Mth.cos(yaw * ((float) Math.PI / 180F)) * Mth.cos(pitch * ((float) Math.PI / 180F));
            float len = Mth.sqrt(lx * lx + ly * ly + lz * lz);
            float power = 3.0F * ((1.0F + riptide) / 4.0F);
            player.push(lx * power / len, ly * power / len, lz * power / len);
            player.startAutoSpinAttack(20);
            if (player.onGround()) {
                player.move(MoverType.SELF, new net.minecraft.world.phys.Vec3(0.0D, 1.1999999F, 0.0D));
            }
            level.playSound(null, player, riptide >= 3 ? SoundEvents.TRIDENT_RIPTIDE_3
                            : riptide == 2 ? SoundEvents.TRIDENT_RIPTIDE_2 : SoundEvents.TRIDENT_RIPTIDE_1,
                    SoundSource.PLAYERS, 1.0F, 1.0F);
        }
    }

    /**
     * DORMANT presentation for the held weapon. A single tinted core mote in the Aspect's colour
     * gathers at the hand on the Phase 2.7 idle throttle while the trident rests in the wielder's
     * grip. Server-side and presentational only — it emits for the selected stack alone, never one
     * merely pocketed, and does nothing to gameplay.
     */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (level.isClientSide) {
            return;
        }
        // DORMANT — the whole weapon rests in the wielder's hand. A single tinted core mote in the
        // Aspect's colour, on the Phase 2.7 idle throttle, only for the held stack (selected), not
        // one pocketed. While thrown the weapon is gone from the hand entirely, so there is no held
        // stack to tick and nothing to gate against.
        if (selected && entity instanceof Player wielder
                && level instanceof ServerLevel dormantLevel
                && entity.tickCount % TridentAspectVfx.DORMANT_INTERVAL_TICKS == 0) {
            net.minecraft.world.phys.Vec3 look = wielder.getLookAngle();
            net.minecraft.world.phys.Vec3 right = new net.minecraft.world.phys.Vec3(-look.z, 0.0, look.x).normalize();
            net.minecraft.world.phys.Vec3 at = wielder.getEyePosition()
                    .add(look.scale(0.85)).add(right.scale(0.42)).subtract(0.0, 0.34, 0.0);
            TridentAspectVfx.emitDormant(dormantLevel, this.aspect, at.x, at.y, at.z);
        }
    }

    /**
     * COMMAND — the weapon wakes as the wielder charges it. Purely presentational and entirely
     * server-side: a tinted core mote in the Aspect's colour gathers at the hand on the Phase 2.7
     * charge throttle, and the wake sound fires once, at the instant the charge crosses the throw
     * threshold — the moment the strike becomes a real command. The throw itself is still vanilla's
     * {@link #releaseUsing}; nothing here changes what a release does.
     */
    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int remainingUseDuration) {
        super.onUseTick(level, living, stack, remainingUseDuration);
        if (level.isClientSide || !(living instanceof Player wielder)
                || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        int charge = this.getUseDuration(stack) - remainingUseDuration;
        if (charge == THROW_THRESHOLD_TIME) {
            level.playSound(null, wielder.getX(), wielder.getY(), wielder.getZ(),
                    com.ember.duality.registry.ModSounds.TRIDENT_COMMAND.get(),
                    SoundSource.PLAYERS, 0.7F, 1.0F);
        }
        if (charge >= 1 && charge % TridentAspectVfx.COMMAND_INTERVAL_TICKS == 0) {
            net.minecraft.world.phys.Vec3 look = wielder.getLookAngle();
            net.minecraft.world.phys.Vec3 right = new net.minecraft.world.phys.Vec3(-look.z, 0.0, look.x).normalize();
            double sideSign = wielder.getUsedItemHand() == InteractionHand.OFF_HAND ? -1.0 : 1.0;
            net.minecraft.world.phys.Vec3 at = wielder.getEyePosition()
                    .add(look.scale(0.95)).add(right.scale(0.45 * sideSign)).subtract(0.0, 0.34, 0.0);
            TridentAspectVfx.emitCommand(serverLevel, this.aspect, at.x, at.y, at.z);
        }
    }

    /**
     * Melee. Vanilla handles the damage and the durability; the Aspect's passive rides the hit —
     * wet, soak, the arc proc — once per validated hit, decided entirely server-side.
     */
    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!target.level().isClientSide
                && attacker instanceof ServerPlayer player
                && target.isAlive()
                && this.aspect.behavior() != null) {
            boolean awakened = isAwakened(stack);
            this.aspect.behavior().onHit(player, target, awakened);
            if (target.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(TridentAspectVfx.signatureFor(this.aspect).particle(),
                        target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                        4, 0.3, 0.3, 0.3, 0.05);
                if (awakened) {
                    TridentImpactVfxPacket.send(serverLevel,
                            target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                            this.aspect.accentColor(), TridentStrikeEntity.styleFor(this.aspect), true);
                }
            }
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public net.minecraft.network.chat.Component getName(ItemStack stack) {
        return Component.translatable(this.getDescriptionId(stack))
                .withStyle(style -> style.withColor(
                        net.minecraft.network.chat.TextColor.fromRgb(this.aspect.accentColor())));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                TooltipFlag flag) {
        // Phase 2.8 — ONE presentation for the whole platform, nine identities. The accent-tinted NAME
        // is rendered by vanilla from getName, so it is never repeated here. Below it: the platform +
        // aspect tagline (identity, all nine), the passive (only where a real one exists), the shared
        // charge-throw-return active, an honest dev-state line for the aspects that do not fight yet,
        // and the lore. Identity reads for all nine; a gameplay claim reads only where the gameplay is
        // actually implemented, so the tooltip never lies.
        String base = "item.duality." + this.aspect.id().getPath() + "_trident";

        // "Primordial Trident · <Element> Aspect" — the platform and its element, for every aspect.
        tooltip.add(Component.translatable(base + ".tagline")
                .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        // PASSIVE — only the implemented aspects make a passive promise; the unimplemented ones stay
        // silent here and say so plainly in the dev-state line below. No aspect claims a passive it
        // does not have.
        if (this.aspect.implemented()) {
            addWrappedTooltip(tooltip, Component.translatable(base + ".passive").getString(), 48, ChatFormatting.AQUA);
            addWrappedTooltip(tooltip, Component.translatable(base + ".wielder").getString(), 48, ChatFormatting.GREEN);
        }

        if (isAwakened(stack)) {
            tooltip.add(Component.translatable("item.duality.primordial_trident.awakened")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }

        // ACTIVE — the charge-throw-return is the item's own mechanic and works on every aspect.
        tooltip.add(Component.translatable("item.duality.primordial_trident.active")
                .withStyle(ChatFormatting.BLUE));

        // DEV-STATE (only when unfinished) — makes a locked aspect's state explicit, so an aspect with
        // no passive is never mistaken for a finished weapon that simply happens to have none.
        if (!this.aspect.implemented()) {
            tooltip.add(Component.translatable("item.duality.primordial_trident.unattuned")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }

        // LORE — the aspect's own line where it exists, the shared locked line where it does not.
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable(this.aspect.implemented()
                        ? base + ".lore" : "item.duality.primordial_trident.lore.locked")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    private static void addWrappedTooltip(List<Component> tooltip, String text, int maxChars, ChatFormatting color) {
        if (text == null || text.isBlank()) return;
        StringBuilder line = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (line.length() > 0 && line.length() + 1 + word.length() > maxChars) {
                tooltip.add(Component.literal(line.toString()).withStyle(color));
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) {
            tooltip.add(Component.literal(line.toString()).withStyle(color));
        }
    }

    // ------------------------------------------------------------------
    // GeckoLib: the held weapon is the real mesh, idling
    // ------------------------------------------------------------------

    @Override
    public void initializeClient(Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            private final BlockEntityWithoutLevelRenderer renderer =
                    new com.ember.duality.trident.client.PrimordialTridentItemRenderer();

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return this.renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 2, this::idleAnimation));
    }

    protected PlayState idleAnimation(AnimationState<PrimordialTridentItem> state) {
        if (TridentClientAnimBridge.isCharging()) {
            state.setAndContinue(ANIM_COMMAND);
        } else if (TridentClientAnimBridge.isSwinging()) {
            state.setAndContinue(ANIM_ATTACK);
        } else {
            state.setAndContinue(ANIM_IDLE);
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
