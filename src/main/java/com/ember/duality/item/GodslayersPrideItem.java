package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.boss.BossAPI;
import com.ember.duality.boss.BossProfile;
import com.ember.duality.elite.EliteAPI;
import com.ember.duality.elite.EliteProfile;
import com.ember.duality.equipment.EquipmentRarity;
import com.ember.duality.threat.ThreatAPI;
import com.ember.duality.threat.ThreatTier;
import com.ember.duality.weapon3d.FactionWeaponVfxPacket;
import com.ember.duality.weapon3d.client.FactionWeaponGeoRenderer;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.function.Consumer;

/**
 * Godslayer Pride -- the mod MYTHIC capstone, and the only weapon that gets permanently stronger through play
 * rather than through a recipe.
 *
 * <h2>Trophies, not kills</h2>
 * The specification asks for damage per Legendary or Godlike kill, and for the same respawning entity not to be
 * farmable. Those two requirements settle the design between them: what is recorded is not a <em>count</em> of
 * kills but a <em>set</em> of identities. Killing the Ender Dragon eleven times is one trophy, because the
 * eleven dragons are one identity. Reaching the {@value #MAX_TROPHIES} cap therefore means having beaten fifteen
 * genuinely different things, which is a collection goal that cannot be ground out at a spawner and cannot be
 * ground out at a resummonable boss either.
 *
 * <p>Identity is resolved against the systems that already own the answer, in order of how specific they are:
 * a registered boss is its {@code BossProfile} id, a registered elite is its {@code EliteProfile} id, and
 * anything else is its entity type. Nothing new is invented to make this work -- {@code BossRegistry} and
 * {@code EliteRegistry} already assign stable ids, which is exactly what an anti-farm key needs.
 *
 * <h2>Why the trophies live on the stack</h2>
 * Two reasons, and the second is decisive. The weapon is the thing that earned them, so it should carry them
 * through a chest, a trade and a death. And the five-stage visual evolution is driven by
 * {@code ItemProperties.register}, which is handed an {@code ItemStack} and nothing else -- a count stored
 * against the player could not be read by the model at all.
 *
 * @see GodslayersPrideEvents for trophy recording and the damage bonus
 */
public class GodslayersPrideItem extends SwordItem implements GeoItem {

    /**
     * Trophy ceiling, damage rates and stage thresholds are aliases of {@link GodslayerRules}, the
     * Minecraft-free home of this weapon's arithmetic — same arrangement as the eight Legendaries
     * keep with {@link LegendaryRules}. The javadoc on each number lives there.
     */
    public static final int MAX_TROPHIES = GodslayerRules.MAX_TROPHIES;
    public static final float BONUS_PER_TROPHY = GodslayerRules.BONUS_PER_TROPHY;
    public static final float MAX_BONUS_PER_HIT = GodslayerRules.MAX_BONUS_PER_HIT;

    /** v3.0.0 base -> max trophy stat line (12.0/1.7 -> 15.5/1.85). */
    public static final float BASE_ATTACK_DAMAGE = 12.0f;
    public static final float MAX_ATTACK_DAMAGE = 15.5f;
    public static final float BASE_ATTACK_SPEED = 1.7f;
    public static final float MAX_ATTACK_SPEED = 1.85f;

    /** v3.0.0 Deicide Cleave active skill parameters. */
    public static final int CLEAVE_COOLDOWN_TICKS = 120;
    public static final double CLEAVE_RANGE = 9.0D;
    public static final float CLEAVE_PIERCE_FRACTION = 0.35f;
    public static final float CLEAVE_BONUS_PER_TROPHY = 0.03f;

    /** The lowest Threat tier whose death is worth a trophy. */
    public static final ThreatTier MIN_TIER = ThreatTier.LEGENDARY;

    public static final int[] STAGE_THRESHOLDS = GodslayerRules.STAGE_THRESHOLDS;

    private static final String TAG_TROPHIES = "DualityGodslayerTrophies";

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    /**
     * v3.0.0 MYTHIC Capstone: starts at 12.0 damage / 1.7 speed and scales linearly to
     * 15.5 damage / 1.85 speed at 15 distinct trophies. Trophy bonuses apply MAIN-HAND only.
     */
    public GodslayersPrideItem() {
        super(Tiers.NETHERITE, 7, -2.3F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    /** Linear damage scaling from {@value #BASE_ATTACK_DAMAGE} to {@value #MAX_ATTACK_DAMAGE}. */
    public static float attackDamageFor(int trophies) {
        float t = Math.max(0, Math.min(MAX_TROPHIES, trophies)) / (float) MAX_TROPHIES;
        return BASE_ATTACK_DAMAGE + (MAX_ATTACK_DAMAGE - BASE_ATTACK_DAMAGE) * t;
    }

    /** Linear attack-speed scaling from {@value #BASE_ATTACK_SPEED} to {@value #MAX_ATTACK_SPEED}. */
    public static float attackSpeedFor(int trophies) {
        float t = Math.max(0, Math.min(MAX_TROPHIES, trophies)) / (float) MAX_TROPHIES;
        return BASE_ATTACK_SPEED + (MAX_ATTACK_SPEED - BASE_ATTACK_SPEED) * t;
    }

    /** Deicide Cleave total damage before armor mitigation split (35% true pierce). */
    public static float cleaveDamageFor(int trophies) {
        int clamped = Math.max(0, Math.min(MAX_TROPHIES, trophies));
        return attackDamageFor(clamped) * (1.0f + CLEAVE_BONUS_PER_TROPHY * clamped);
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        if (slot != EquipmentSlot.MAINHAND) {
            return super.getAttributeModifiers(slot, stack);
        }
        int count = trophies(stack);
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                BASE_ATTACK_DAMAGE_UUID, "Weapon modifier",
                attackDamageFor(count) - 1.0, AttributeModifier.Operation.ADDITION));
        builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(
                BASE_ATTACK_SPEED_UUID, "Weapon modifier",
                attackSpeedFor(count) - 4.0, AttributeModifier.Operation.ADDITION));
        return builder.build();
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (attacker instanceof ServerPlayer player && !player.level().isClientSide()) {
            player.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(),
                    com.ember.duality.registry.ModSounds.GODSLAYER_HIT.get(),
                    SoundSource.PLAYERS, 0.85f, 0.95f + player.getRandom().nextFloat() * 0.12f);
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResultHolder.pass(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide && level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            performDeicideCleave(serverLevel, serverPlayer, stack);
        }
        player.getCooldowns().addCooldown(this, CLEAVE_COOLDOWN_TICKS);
        player.swing(hand, true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private void performDeicideCleave(ServerLevel level, ServerPlayer player, ItemStack stack) {
        int count = trophies(stack);
        float totalDmg = cleaveDamageFor(count);
        float pierceDmg = totalDmg * CLEAVE_PIERCE_FRACTION;
        float physDmg = totalDmg - pierceDmg;

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        AABB box = player.getBoundingBox().inflate(CLEAVE_RANGE);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> WeaponTargeting.isHostile(player, e));

        for (LivingEntity target : targets) {
            Vec3 delta = target.getBoundingBox().getCenter().subtract(eye);
            double dist = delta.length();
            if (dist < 1.0e-4 || dist > CLEAVE_RANGE) continue;
            if (delta.scale(1.0 / dist).dot(look) < 0.45D) continue;

            DualityDamageTypes.through(target, player.damageSources().playerAttack(player), physDmg);
            if (target.isAlive() && pierceDmg > 0.0f) {
                DualityDamageTypes.strike(target, player, pierceDmg);
            }
            if (target instanceof com.ember.duality.wardendragon.WardenDragonEntity dragon && target.isAlive()) {
                dragon.applySonicPoiseDamage(35.0F, player);
            }
            level.playSound(null, target.getX(), target.getY(), target.getZ(),
                    com.ember.duality.registry.ModSounds.GODSLAYER_HIT.get(),
                    SoundSource.PLAYERS, 0.7f, 1.0f);
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                com.ember.duality.registry.ModSounds.GODSLAYER_CLEAVE.get(),
                SoundSource.PLAYERS, 1.0f, 0.92f + count * 0.01f);
        FactionWeaponVfxPacket.send(level, FactionWeaponVfxPacket.point(
                FactionWeaponVfxPacket.KIND_GODSLAYER_CLEAVE,
                player.getX(), player.getY() + 1.05D, player.getZ(),
                player.getYRot(), 1.0f + count * 0.015f, Math.max(1, count)));
    }

    // ------------------------------------------------------------------
    // Trophy store
    // ------------------------------------------------------------------

    /** How many distinct trophies {@code stack} carries, clamped to the cap. */
    public static int trophies(@Nullable ItemStack stack) {
        return Math.min(MAX_TROPHIES, trophyList(stack).size());
    }

    /** Whether {@code stack} already holds {@code identity}. */
    public static boolean hasTrophy(@Nullable ItemStack stack, String identity) {
        ListTag list = trophyList(stack);
        for (int i = 0; i < list.size(); i++) {
            if (list.getString(i).equals(identity)) return true;
        }
        return false;
    }

    /**
     * Record {@code identity} on {@code stack}, returning whether it was new.
     *
     * <p>The whole anti-farm guarantee is this one membership test. A duplicate is a no-op rather than an
     * error -- a player who kills the same boss twice has done nothing wrong, they simply do not get paid twice.
     */
    public static boolean addTrophy(ItemStack stack, String identity) {
        if (stack.isEmpty() || identity == null || identity.isEmpty()) return false;
        if (hasTrophy(stack, identity)) return false;
        if (trophyList(stack).size() >= MAX_TROPHIES) return false;

        CompoundTag tag = stack.getOrCreateTag();
        ListTag list = tag.getList(TAG_TROPHIES, Tag.TAG_STRING);
        list.add(StringTag.valueOf(identity));
        tag.put(TAG_TROPHIES, list);
        return true;
    }

    private static ListTag trophyList(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return new ListTag();
        CompoundTag tag = stack.getTag();
        if (tag == null) return new ListTag();
        return tag.getList(TAG_TROPHIES, Tag.TAG_STRING);
    }

    // ------------------------------------------------------------------
    // Identity
    // ------------------------------------------------------------------

    /**
     * Whether killing {@code victim} is worth a trophy at all.
     *
     * <p>A registered boss always qualifies regardless of its Threat tier. Boss profiles are hand-authored
     * encounters and every one of them is a milestone worth recording; making them pass a tier check as well
     * would mean a designed boss could be silently worth nothing because of how its tier was configured.
     */
    public static boolean qualifies(LivingEntity victim) {
        return BossAPI.isBoss(victim) || ThreatAPI.isAtLeast(victim, MIN_TIER);
    }

    /**
     * The stable anti-farm key for {@code victim}.
     *
     * <p>Most specific wins. The prefixes keep the three namespaces from ever colliding, so a boss id and an
     * entity type id that happened to share a path cannot be mistaken for one another.
     */
    public static String identityOf(LivingEntity victim) {
        BossProfile boss = BossAPI.getProfile(victim);
        if (boss != null && boss.getBossId() != null) {
            return "boss/" + boss.getBossId();
        }
        EliteProfile elite = EliteAPI.getProfile(victim);
        if (elite != null && elite.getEliteId() != null) {
            return "elite/" + elite.getEliteId();
        }
        // A procedurally-rolled Legendary has no designed identity of its own, so it is identified by what it
        // is. This is what stops a Legendary zombie farm: the first one is a trophy and every one after it is
        // the same zombie as far as the set is concerned.
        return "type/" + ForgeRegistries.ENTITY_TYPES.getKey(victim.getType());
    }

    // ------------------------------------------------------------------
    // Numbers
    // ------------------------------------------------------------------

    /** The damage fraction {@code trophies} is worth. */
    public static float bonusFraction(int trophies) {
        return GodslayerRules.bonusFraction(trophies);
    }

    /**
     * The absolute bonus added to a {@code base}-damage instance, after the per-hit cap.
     *
     * <p>Kept as a pure function of two floats so the cap is testable without a world, a player or an event.
     */
    public static float bonusFor(float base, int trophies) {
        return GodslayerRules.bonusFor(base, trophies);
    }

    /** Visual stage, 1 through 5. */
    public static int stage(int trophies) {
        return GodslayerRules.stage(trophies);
    }

    /** Visual stage of a stack, for the model predicate. */
    public static int stage(@Nullable ItemStack stack) {
        return stage(trophies(stack));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        // Glows once the collection is finished, while still preserving vanilla enchantment glint.
        return trophies(stack) >= MAX_TROPHIES || super.isFoil(stack);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private final BlockEntityWithoutLevelRenderer renderer =
                    new FactionWeaponGeoRenderer<>("godslayers_pride");

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return this.renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new software.bernie.geckolib.core.animation.AnimationController<>(this, "main", 2, state -> {
            state.setAndContinue(software.bernie.geckolib.core.animation.RawAnimation.begin().thenLoop("idle"));
            return software.bernie.geckolib.core.object.PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FactionWeaponTooltip.appendIdentity(tooltip, Affinity.DARK, EquipmentRarity.MYTHIC);
        int count = trophies(stack);

        tooltip.add(Component.translatable("item.duality.godslayers_pride.tooltip.title")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("item.duality.godslayers_pride.tooltip.lore")
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        tooltip.add(Component.empty());

        // Current standing first, because on this weapon it is the only line that changes.
        tooltip.add(Component.translatable("item.duality.godslayers_pride.tooltip.progress",
                        count, MAX_TROPHIES, pct(bonusFraction(count)))
                .withStyle(count >= MAX_TROPHIES ? ChatFormatting.GOLD : ChatFormatting.YELLOW));
        tooltip.add(Component.translatable("item.duality.godslayers_pride.tooltip.stage",
                        stage(count), STAGE_THRESHOLDS.length)
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.empty());

        tooltip.add(Component.translatable("item.duality.godslayers_pride.tooltip.gain.header",
                        pct(BONUS_PER_TROPHY), pct(bonusFraction(MAX_TROPHIES)))
                .withStyle(ChatFormatting.RED));

        // The anti-farm rule is stated plainly. A player who kills the dragon twice and sees no second trophy
        // would otherwise reasonably file it as a bug.
        tooltip.add(Component.translatable("item.duality.godslayers_pride.tooltip.gain.distinct")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.godslayers_pride.tooltip.gain.universal")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.duality.godslayers_pride.tooltip.gain.cap",
                        plain(MAX_BONUS_PER_HIT))
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static String plain(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }

    private static String pct(float fraction) {
        float p = fraction * 100f;
        return p == Math.rint(p) ? String.valueOf((int) p) : String.valueOf(p);
    }
}
