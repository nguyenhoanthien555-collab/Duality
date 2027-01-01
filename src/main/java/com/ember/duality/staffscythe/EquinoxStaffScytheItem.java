package com.ember.duality.staffscythe;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.element.ElementIds;
import com.ember.duality.element.skill.controller.PlayerSkillController;
import com.ember.duality.item.DualityDamageTypes;
import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.registry.ModItems;
import com.ember.duality.registry.ModSounds;
import com.ember.duality.skilltree.S2CAnimeAnimPacket;
import com.ember.duality.staffscythe.client.EquinoxStaffScytheClientBridge;
import com.ember.duality.weapon.skill.SkillWheelProvider;
import com.ember.duality.weapon.skill.WeaponSkillEntry;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.tags.DamageTypeTags;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Mythic Dual-Form Weapon — <b>Equinox Staff–Scythe (v4.5.0: Vạn Kiếm Quy Tông &amp; Unlimited Mana Charge)</b>.
 *
 * <ul>
 *   <li><b>Solar Staff:</b> RMB tap/hold drains mana continuously (50/s, <i>no cap</i>) to fire a scaling destructive
 *       Light beam (interrupt auto-fires spent mana!). Skill Wheel ({@code R}→{@code V}):
 *       <i>Thiên Môn Khai: Vạn Kiếm Quy Tông</i> (10 mana/sword), <i>Phi Kiếm Loạn Vũ</i>, <i>Dĩ Pháp Ngự Kiếm</i>.</li>
 *   <li><b>Lunar Scythe:</b> Subtle faint LMB crescent cleave (+ pulls nearby planted swords for 4 mana/sword).
 *       RMB hold drains mana continuously (50/s, <i>no cap</i>) to unleash a 360° circular slash scaled in damage,
 *       radius, thickness &amp; sharpness by mana spent (interrupt auto-releases!). Skill Wheel ({@code R}→{@code V}):
 *       <i>Vạn Kiếm Hộ Thể</i>, <i>Hắc Nguyệt Thuấn Hộ</i>, <i>Đoạt Hồn Hoàn Nguyên</i>.</li>
 *   <li><b>Shift + RMB:</b> Instant stance shift (Staff→Scythe auto-recalls arena swords into the protective ring;
 *       Scythe→Staff compresses them into <i>Cự Kiếm Âm Dương</i>).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public class EquinoxStaffScytheItem extends Item implements GeoItem, SkillWheelProvider {

    public static final String KEY_FORM = "DualityForm";
    public static final String FORM_STAFF = "staff";
    public static final String FORM_SCYTHE = "scythe";
    public static final String KEY_AWAKENED = "awakened";

    // Dedicated-server-safe animation choreography IDs (matched in AnimeAnimationCatalog)
    public static final String ANIM_SCYTHE_CIRCLE_SLASH = "scythe_circle_slash";
    public static final String ANIM_SCYTHE_REAP_LMB = "scythe_reap_lmb";
    public static final String ANIM_STAFF_BEAM_CHARGE = "staff_beam_charge";
    public static final String ANIM_STAFF_BEAM_FIRE = "staff_beam_fire";
    public static final String ANIM_STAFF_SCYTHE_SHIFT = "staff_scythe_shift";

    private static final String PD_LMB_ANIM_TICK = "duality_ss_lmb_anim_tick";

    private static final String PD_RAIN_READY = "duality_ss_rain_ready";
    private static final String PD_VOLLEY_READY = "duality_ss_volley_ready";
    private static final String PD_DIPHAP_READY = "duality_ss_diphap_ready";
    private static final String PD_RING_READY = "duality_ss_ring_ready";
    private static final String PD_COUNTER_READY = "duality_ss_counter_ready";
    private static final String PD_TOTAL_UNTIL = "duality_ss_total_until";
    private static final String PD_TO_STAFF_AT = "duality_ss_conv_staff";
    private static final String PD_TO_SCYTHE_AT = "duality_ss_conv_scythe";

    private static final UUID AD_UUID = UUID.fromString("91c7d410-63b2-4e77-8a15-2b4d90c3e401");
    private static final UUID AS_UUID = UUID.fromString("91c7d410-63b2-4e77-8a15-2b4d90c3e402");
    private static final ResourceLocation ABILITY_ID = new ResourceLocation("duality", "equinox_staff_scythe");

    private static final RawAnimation IDLE_STAFF = RawAnimation.begin().thenLoop("idle_staff");
    private static final RawAnimation IDLE_SCYTHE = RawAnimation.begin().thenLoop("idle_scythe");
    private static final RawAnimation TRANSFORM_TO_SCYTHE = RawAnimation.begin().thenPlay("transform_to_scythe");
    private static final RawAnimation TRANSFORM_TO_STAFF = RawAnimation.begin().thenPlay("transform_to_staff");
    private static final RawAnimation CAST_PULSE = RawAnimation.begin().thenPlay("cast_pulse");

    private static final List<WeaponSkillEntry> STAFF_WHEEL = List.of(
            new WeaponSkillEntry("van_kiem_quy_tong", "Myriad Swords", "Sky Gate rain", "10 mana/sword", false, 0xF4CB73),
            new WeaponSkillEntry("phi_kiem_loan_vu", "Sword Tempest", "Focused volley", "10 mana/sword", false, 0xFFE28A),
            new WeaponSkillEntry("di_phap_ngu_kiem", "Spellblade Arts", "Light + Flying Sword", "25 mana", false, 0x72E8F8)
    );

    private static final List<WeaponSkillEntry> SCYTHE_WHEEL = List.of(
            new WeaponSkillEntry("van_kiem_ho_the", "Aegis of Blades", "Orbital DR ring", "Recalls swords", false, 0xB074FF),
            new WeaponSkillEntry("hac_nguyet_thuan_ho", "Eclipse Ward", "Knockback + Shield", "25 mana", false, 0x8F5AFF),
            new WeaponSkillEntry("doat_hon_hoan_nguyen", "Soul Recall", "Recall for mana", "+4 mana/sword", false, 0x72E8F8)
    );

    /** Hook wired in Phase 3 to EquipmentEffectEngine's anti-interrupt stat. */
    private static volatile Predicate<ServerPlayer> channelStabilityProvider = p -> false;

    public static void setChannelStabilityProvider(Predicate<ServerPlayer> provider) {
        channelStabilityProvider = provider != null ? provider : p -> false;
    }

    public record AimResult(Vec3 point, @Nullable LivingEntity entity) {}
    private record Brand(int stacks, long expireTick) {}
    private record PlantedSword(UUID ownerId, ResourceLocation dim, Vec3 pos, long expireTick,
                                boolean awakened, boolean refundable) {}
    private record PendingSword(UUID ownerId, ResourceLocation dim, Vec3 startPos, Vec3 fallbackEnd,
                                @Nullable UUID targetId, long impactTick, float dmg,
                                boolean awakened, boolean crit, boolean refundable) {}
    private static final class RingState {
        final UUID ownerId;
        final ResourceLocation dim;
        int swords;
        int deflects;
        long expireTick;
        long nextCutTick;
        boolean awakened;
        RingState(UUID ownerId, ResourceLocation dim, int swords, int deflects, long expireTick, boolean awakened) {
            this.ownerId = ownerId;
            this.dim = dim;
            this.swords = swords;
            this.deflects = deflects;
            this.expireTick = expireTick;
            this.nextCutTick = 0L;
            this.awakened = awakened;
        }
    }
    private static final class ChargeState {
        final boolean scythe;
        final boolean awakened;
        double manaSpent;
        int ticks;
        ChargeState(boolean scythe, boolean awakened) {
            this.scythe = scythe;
            this.awakened = awakened;
        }
    }

    private static final Map<UUID, Brand> SOLAR_BRANDS = new ConcurrentHashMap<>();
    private static final List<PlantedSword> PLANTED_SWORDS = new ArrayList<>();
    private static final List<PendingSword> PENDING_SWORDS = new ArrayList<>();
    private static final Map<UUID, RingState> ACTIVE_RINGS = new ConcurrentHashMap<>();
    private static final Map<UUID, ChargeState> ACTIVE_CHARGES = new ConcurrentHashMap<>();

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public EquinoxStaffScytheItem() {
        super(new Properties().durability(3200).rarity(Rarity.EPIC).fireResistant());
        SingletonGeoAnimatable.registerSyncedAnimatable(this);
    }

    // ---- Server Tick & Event Hooks ----
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        long now = server.overworld().getGameTime();

        if (now % 100 == 0) {
            SOLAR_BRANDS.entrySet().removeIf(e -> now > e.getValue().expireTick());
            PLANTED_SWORDS.removeIf(p -> now > p.expireTick());
        }

        // Process staggered individual flying sword impacts (each sword deals damage ONCE!)
        if (!PENDING_SWORDS.isEmpty()) {
            List<PendingSword> ready = new ArrayList<>();
            PENDING_SWORDS.removeIf(ps -> {
                if (now >= ps.impactTick()) {
                    ready.add(ps);
                    return true;
                }
                return false;
            });
            for (PendingSword ps : ready) {
                ServerPlayer owner = server.getPlayerList().getPlayer(ps.ownerId());
                if (owner == null || !owner.isAlive()) continue;
                if (!owner.level().dimension().location().equals(ps.dim())) continue;
                executeSingleSwordImpact(owner, owner.serverLevel(), ps, now);
            }
        }

        // Prune stale ChargeState entries from external stopUsingItem / hotbar swap
        if (!ACTIVE_CHARGES.isEmpty()) {
            ACTIVE_CHARGES.entrySet().removeIf(e -> {
                ServerPlayer owner = server.getPlayerList().getPlayer(e.getKey());
                boolean stale = owner == null || !owner.isAlive()
                        || !owner.isUsingItem()
                        || !(owner.getUseItem().getItem() instanceof EquinoxStaffScytheItem);
                if (stale && owner != null && !e.getValue().scythe) {
                    S2CAnimeAnimPacket.sendToTrackingAndSelf(owner, ANIM_STAFF_BEAM_CHARGE, 24, 16,
                            S2CAnimeAnimPacket.MODE_CANCEL, 1.0f);
                }
                return stale;
            });
        }

        // Tick active Vạn Kiếm Hộ Thể orbital rings
        if (!ACTIVE_RINGS.isEmpty()) {
            Iterator<Map.Entry<UUID, RingState>> it = ACTIVE_RINGS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, RingState> entry = it.next();
                RingState rs = entry.getValue();
                ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
                if (owner == null || !owner.isAlive() || rs.swords <= 0 || now > rs.expireTick
                        || !owner.level().dimension().location().equals(rs.dim)) {
                    if (owner != null) {
                        StaffScytheVfxPacket.send(owner.serverLevel(), StaffScytheVfxPacket.KIND_SWORD_RING_CLEAR,
                                owner.getX(), owner.getY(), owner.getZ(), owner.getId(), 0, 0, rs.awakened, 0);
                    }
                    it.remove();
                    continue;
                }
                if (now >= rs.nextCutTick) {
                    rs.nextCutTick = now + EquinoxStaffScytheMechanics.RING_CONTACT_ICD_TICKS;
                    tickRingContactCuts(owner, owner.serverLevel(), rs, now);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        long now = player.level().getGameTime();
        ResourceLocation dim = player.level().dimension().location();

        // 1) Vạn Kiếm Hộ Thể Damage Reduction (never mitigates /kill or void!)
        RingState ring = ACTIVE_RINGS.get(player.getUUID());
        if (ring != null && ring.swords > 0 && now <= ring.expireTick && dim.equals(ring.dim)
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            float dr = EquinoxStaffScytheMechanics.computeRingDamageReduction(ring.swords);
            event.setAmount(event.getAmount() * (1.0F - dr));
        }

        // 2) Unlimited-mana charge interrupt auto-release (only if actively channeling this weapon!)
        ChargeState charge = ACTIVE_CHARGES.get(player.getUUID());
        if (charge != null && charge.manaSpent > 0.0
                && player.isUsingItem() && player.getUseItem().getItem() instanceof EquinoxStaffScytheItem
                && event.getAmount() >= EquinoxStaffScytheMechanics.INTERRUPT_DMG_THRESHOLD
                && !channelStabilityProvider.test(player)) {
            releaseChargeNow(player, player.serverLevel(), charge, true);
            player.stopUsingItem();
        }
    }

    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getRayTraceResult() instanceof EntityHitResult ehr)) return;
        if (!(ehr.getEntity() instanceof ServerPlayer player)) return;
        if (!player.isAlive() || player.isCreative() || player.isSpectator()) return;
        RingState ring = ACTIVE_RINGS.get(player.getUUID());
        if (ring == null || ring.swords <= 0 || ring.deflects <= 0) return;
        if (player.level().getGameTime() > ring.expireTick
                || !player.level().dimension().location().equals(ring.dim)) return;
        Projectile proj = event.getProjectile();
        if (proj.getOwner() == player) return;
        event.setCanceled(true);
        proj.discard();
        ring.deflects--;
        ring.swords = Math.max(0, ring.swords - 1);
        ServerLevel sLevel = player.serverLevel();
        sLevel.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                ModSounds.SOLARIEL_LANCE.get(), SoundSource.PLAYERS, 0.42F, 1.38F);
        StaffScytheVfxPacket.send(sLevel, StaffScytheVfxPacket.KIND_SWORD_SPARK,
                proj.getX(), proj.getY(), proj.getZ(),
                player.getX(), player.getY() + 1.1, player.getZ(), ring.awakened, 1.0F);
        if (ring.swords <= 0) {
            ACTIVE_RINGS.remove(player.getUUID());
            StaffScytheVfxPacket.send(sLevel, StaffScytheVfxPacket.KIND_SWORD_RING_CLEAR,
                    player.getX(), player.getY(), player.getZ(), player.getId(), 0, 0, ring.awakened, 0);
        }
        sendStatusActionBar(player, sLevel);
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            clearPlayerTransient(sp.getUUID(), true);
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        clearPlayerTransient(event.getEntity().getUUID(), false);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clearPlayerTransient(event.getEntity().getUUID(), true);
    }

    private static void clearPlayerTransient(UUID id, boolean includePlanted) {
        PENDING_SWORDS.removeIf(p -> p.ownerId().equals(id));
        if (includePlanted) {
            PLANTED_SWORDS.removeIf(p -> p.ownerId().equals(id));
        }
        ACTIVE_RINGS.remove(id);
        ACTIVE_CHARGES.remove(id);
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        SOLAR_BRANDS.clear();
        PLANTED_SWORDS.clear();
        PENDING_SWORDS.clear();
        ACTIVE_RINGS.clear();
        ACTIVE_CHARGES.clear();
    }

    // ---- SkillWheelProvider ----
    @Override
    public List<WeaponSkillEntry> getWheelSkills(ItemStack stack) {
        return isScythe(stack) ? SCYTHE_WHEEL : STAFF_WHEEL;
    }

    @Override
    public String getWheelFormKey(ItemStack stack) {
        return isScythe(stack) ? FORM_SCYTHE : FORM_STAFF;
    }

    @Override
    public void onWeaponSkillPress(ServerPlayer player, ItemStack stack, int skillIndex) {
        ServerLevel level = player.serverLevel();
        boolean awak = isAwakened(stack);
        if (!isScythe(stack)) {
            switch (skillIndex) {
                case 0 -> castVanKiemQuyTong(player, level, awak, EquinoxStaffScytheMechanics.MAX_LOGICAL_RAIN_SWORDS);
                case 1 -> castPhiKiemLoanVu(player, level, awak);
                case 2 -> castDiPhapNguKiem(player, level, awak);
                default -> {}
            }
        } else {
            switch (skillIndex) {
                case 0 -> activateVanKiemHoThe(player, level, awak, false);
                case 1 -> castHacNguyetThuanHo(player, level, awak);
                case 2 -> recallAllArenaSwords(player, level, awak, false);
                default -> {}
            }
        }
    }

    // ---- External Spell Hooks (PlayerSkillController & ElementSkillCastManager) ----
    public static float manaCostMultiplierFor(boolean holdingStaff, boolean awakened) {
        return EquinoxStaffScytheMath.manaCostMultiplierFor(holdingStaff, awakened);
    }

    public static float manaCostMultiplier(@Nullable Player player) {
        if (player == null) return 1.0F;
        ItemStack main = player.getMainHandItem();
        if (!(main.getItem() instanceof EquinoxStaffScytheItem)) return 1.0F;
        return EquinoxStaffScytheMath.manaCostMultiplierFor(!isScythe(main), isAwakened(main), false, isTotalEquinox(player));
    }

    public static float castTimeMultiplier(@Nullable Player player) {
        if (player == null) return 1.0F;
        ItemStack main = player.getMainHandItem();
        if (!(main.getItem() instanceof EquinoxStaffScytheItem)) return 1.0F;
        return EquinoxStaffScytheMath.castTimeMultiplierFor(!isScythe(main), isAwakened(main), isTotalEquinox(player));
    }

    public static float peekHarmonicSurgePowerMultiplier(@Nullable Player player) {
        return 1.0F;
    }

    public static void clearHarmonicSurge(@Nullable Player player) {
        if (player instanceof ServerPlayer sp) {
            ItemStack main = sp.getMainHandItem();
            if (main.getItem() instanceof EquinoxStaffScytheItem && !isScythe(main)) {
                // Duality Light spell synergy: fire 3 bonus tracking swords at aimed target!
                fireBonusTrackingSwords(sp, sp.serverLevel(), isAwakened(main), isAwakened(main) ? 4 : 3);
            }
        }
    }

    public static int clampSwingSiphon(int extraTargets) {
        return EquinoxStaffScytheMath.clampSwingSiphon(extraTargets);
    }

    // ---- State Accessors ----
    public static boolean isScythe(ItemStack stack) {
        if (stack.isEmpty() || !stack.hasTag() || stack.getTag() == null) return false;
        return FORM_SCYTHE.equals(stack.getTag().getString(KEY_FORM));
    }

    public static boolean isAwakened(ItemStack stack) {
        return stack.hasTag() && stack.getTag() != null && stack.getTag().getBoolean(KEY_AWAKENED);
    }

    public static void setForm(ItemStack stack, String form) {
        stack.getOrCreateTag().putString(KEY_FORM, FORM_SCYTHE.equals(form) ? FORM_SCYTHE : FORM_STAFF);
    }

    private static boolean isTotalEquinox(@Nullable Player player) {
        if (player == null || player.level().isClientSide()) return false;
        long until = player.getPersistentData().getLong(PD_TOTAL_UNTIL);
        return until > 0L && player.level().getGameTime() <= until;
    }

    // ---- Item Core (RMB Unlimited-Mana Charge for BOTH Forms!) ----
    @Override
    public boolean isDamageable(ItemStack stack) {
        return !isAwakened(stack) && super.isDamageable(stack);
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        if (slot != EquipmentSlot.MAINHAND) return super.getAttributeModifiers(slot, stack);
        boolean scythe = isScythe(stack);
        boolean awak = isAwakened(stack);
        double dmg = scythe ? (awak ? 14.0 : 11.5) : (awak ? 6.5 : 5.0);
        double spd = scythe ? -2.45 : -2.50;
        ImmutableMultimap.Builder<Attribute, AttributeModifier> b = ImmutableMultimap.builder();
        b.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(AD_UUID, "Equinox Weapon Damage", dmg, AttributeModifier.Operation.ADDITION));
        b.put(Attributes.ATTACK_SPEED, new AttributeModifier(AS_UUID, "Equinox Weapon Speed", spd, AttributeModifier.Operation.ADDITION));
        return b.build();
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return isScythe(stack) ? UseAnim.NONE : UseAnim.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(stack);
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);

        if (player.isShiftKeyDown()) {
            boolean toStaff = isScythe(stack);
            setForm(stack, toStaff ? FORM_STAFF : FORM_SCYTHE);
            player.getCooldowns().addCooldown(this, EquinoxStaffScytheMechanics.TRANSFORM_CD_TICKS);
            if (!level.isClientSide() && level instanceof ServerLevel sLevel && player instanceof ServerPlayer sp) {
                ACTIVE_CHARGES.remove(sp.getUUID());
                handleTransform(sp, sLevel, stack, toStaff);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }

        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            var state = PlayerSkillController.getState(sp);
            if (state.getCurrentMana() < 10.0) {
                sp.getCooldowns().addCooldown(this, 12);
                sp.displayClientMessage(Component.literal("§cNot enough mana to channel! (10+ required)"), true);
                return InteractionResultHolder.fail(stack);
            }
            ACTIVE_CHARGES.put(sp.getUUID(), new ChargeState(isScythe(stack), isAwakened(stack)));
            if (!isScythe(stack)) {
                S2CAnimeAnimPacket.sendToTrackingAndSelf(sp, ANIM_STAFF_BEAM_CHARGE, 24, 16,
                        S2CAnimeAnimPacket.MODE_CHARGE_HOLD, 1.0f);
            }
        }
        // Prevent client-side empty-mana hold spam while keeping normal charge hold when mana is sufficient
        if (level.isClientSide()) {
            if (EquinoxStaffScytheClientBridge.getClientCurrentMana() < 10.0) {
                return InteractionResultHolder.fail(stack);
            }
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int remainingUseDuration) {
        if (level.isClientSide() || !(living instanceof ServerPlayer sp)) return;
        ChargeState charge = ACTIVE_CHARGES.get(sp.getUUID());
        if (charge == null) return;
        charge.ticks++;

        var state = PlayerSkillController.getState(sp);
        double drain = EquinoxStaffScytheMechanics.computeChargeDrainPerTick(state.getMaxMana());
        double available = state.getCurrentMana();
        if (available > 0.0) {
            double taken = Math.min(available, drain);
            state.setCurrentMana(available - taken);
            charge.manaSpent += taken;
            if (charge.ticks % 2 == 0) {
                PlayerSkillController.syncToClient(sp);
                sendChargeActionBar(sp, charge);
            }
        }
        // Staff RMB charge-hold animation (throttled cleanly: already started on tick 0 in use())
        if (!charge.scythe && charge.ticks % 16 == 0) {
            float powerScale = Math.max(1.0f, Math.min(2.4f, 1.0f + (float) (charge.manaSpent / 150.0)));
            S2CAnimeAnimPacket.sendToTrackingAndSelf(sp, ANIM_STAFF_BEAM_CHARGE, 24, 16,
                    S2CAnimeAnimPacket.MODE_CHARGE_HOLD, powerScale);
        }
        // Ran out of mana -> auto-release immediately with everything consumed!
        if (state.getCurrentMana() <= 0.05 && charge.ticks >= 4) {
            releaseChargeNow(sp, sp.serverLevel(), charge, false);
            sp.stopUsingItem();
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity living, int timeLeft) {
        if (level.isClientSide() || !(living instanceof ServerPlayer sp)) return;
        ChargeState charge = ACTIVE_CHARGES.remove(sp.getUUID());
        if (charge == null) return;
        releaseChargeNow(sp, sp.serverLevel(), charge, false);
    }

    private static void releaseChargeNow(ServerPlayer sp, ServerLevel level, ChargeState charge, boolean interrupted) {
        ACTIVE_CHARGES.remove(sp.getUUID());
        if (charge.manaSpent < 0.5) {
            sp.getCooldowns().addCooldown(ModItems.EQUINOX_STAFF_SCYTHE.get(), 16);
            if (!charge.scythe) {
                S2CAnimeAnimPacket.sendToTrackingAndSelf(sp, ANIM_STAFF_BEAM_CHARGE, 24, 16,
                        S2CAnimeAnimPacket.MODE_CANCEL, 1.0f);
            }
            return; // Zero-mana instant cancel cannot fire a free beam/slash
        }
        // Balanced mana-scaled cooldown on both Staff Beam (1.4s-3.5s) and Scythe 360 (1.6s-4.0s)
        int cdTicks = charge.scythe
                ? Math.min(80, 32 + (int) Math.round(charge.manaSpent * 0.22))
                : Math.min(70, 28 + (int) Math.round(charge.manaSpent * 0.20));
        sp.getCooldowns().addCooldown(ModItems.EQUINOX_STAFF_SCYTHE.get(), cdTicks);
        PlayerSkillController.syncToClient(sp);
        if (charge.scythe) {
            fireScytheCircleSlash(sp, level, charge.manaSpent, charge.awakened, interrupted);
        } else {
            fireStaffEnergyBeam(sp, level, charge.manaSpent, charge.awakened, interrupted);
        }
    }

    // ---- Shared Entity-First Aim Resolver (Works on Grounded AND Flying Targets!) ----
    public static AimResult resolveAimTarget(ServerPlayer player, ServerLevel level, double maxRange) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 rawEnd = eye.add(look.scale(maxRange));
        var blockHit = level.clip(new ClipContext(eye, rawEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 blockEnd = blockHit.getType() == HitResult.Type.MISS ? rawEnd : blockHit.getLocation();

        LivingEntity best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, blockEnd).inflate(1.35),
                e -> EclipseBladeItem.isDetonatableTarget(player, e))) {
            var opt = cand.getBoundingBox().inflate(0.75).clip(eye, blockEnd);
            if (opt.isPresent()) {
                double dSq = eye.distanceToSqr(opt.get());
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    best = cand;
                }
            }
        }
        if (best != null) {
            return new AimResult(best.position().add(0, best.getBbHeight() * 0.5, 0), best);
        }
        return new AimResult(blockEnd, null);
    }

    // ---- Solar Staff RMB: Unlimited-Mana Destructive Beam ----
    private static void fireStaffEnergyBeam(ServerPlayer player, ServerLevel level,
                                            double manaSpent, boolean awak, boolean interrupted) {
        AimResult aim = resolveAimTarget(player, level, EquinoxStaffScytheMechanics.STAFF_AIM_RANGE);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        // Damage ray starts close to eye so point-blank targets always register reliably
        Vec3 dmgStart = eye.add(look.scale(0.45));
        // Visual beam starts cleanly out at the extended Staff crystal tip (prevents near-plane clipping / see-through!)
        Vec3 horizRight = look.cross(new Vec3(0.0, 1.0, 0.0));
        Vec3 right = horizRight.lengthSqr() > 1.0e-4 ? horizRight.normalize() : new Vec3(1.0, 0.0, 0.0);
        Vec3 up = right.cross(look).normalize();
        Vec3 start = eye.add(look.scale(1.90)).add(right.scale(0.32)).add(up.scale(-0.20));
        Vec3 end = aim.point();

        float dmg = EquinoxStaffScytheMechanics.computeStaffBeamDamage(manaSpent, awak);
        float halfWidth = EquinoxStaffScytheMechanics.computeStaffBeamWidth(manaSpent);
        long now = level.getGameTime();
        boolean total = isTotalEquinox(player);

        AABB search = new AABB(dmgStart, end).inflate(halfWidth + 1.0);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, search,
                cand -> EclipseBladeItem.isDetonatableTarget(player, cand))) {
            Vec3 mid = e.position().add(0, e.getBbHeight() * 0.5, 0);
            double d = EquinoxStaffScytheMechanics.distancePointToSegment(
                    mid.x, mid.y, mid.z, dmgStart.x, dmgStart.y, dmgStart.z, end.x, end.y, end.z);
            if (d <= halfWidth + e.getBbWidth() * 0.55) {
                int brand = getBrandStacks(e, now);
                float finalDmg = dmg * (1.0F + 0.05F * brand);
                DualityDamageTypes.through(e, e.damageSources().indirectMagic(null, player), finalDmg);
                applyPolarityElements(player, e, true, total);
                addBrandStack(e, now, manaSpent >= 80 ? 2 : 1);
                if (total) {
                    player.heal(EquinoxStaffScytheMath.capHeal(finalDmg, 0.10F, 5));
                }
            }
        }

        level.playSound(null, start.x, start.y, start.z,
                manaSpent >= 80 ? ModSounds.STAFF_SCYTHE_SURGE.get() : ModSounds.STAFF_SCYTHE_BOLT.get(),
                SoundSource.PLAYERS, 0.56F, manaSpent >= 120 ? 0.92F : 1.06F);
        float powerScale = Math.max(1.0f, Math.min(2.4f, 1.0f + (float) (manaSpent / 150.0)));
        S2CAnimeAnimPacket.sendToTrackingAndSelf(player, ANIM_STAFF_BEAM_FIRE, 14, 3,
                S2CAnimeAnimPacket.MODE_NORMAL, powerScale);
        StaffScytheVfxPacket.send(level, StaffScytheVfxPacket.KIND_ASTRAL_BOLT,
                start.x, start.y, start.z, end.x, end.y, end.z, awak, (float) manaSpent);
        if (interrupted) {
            // Silent auto-release — VFX & SFX convey the fire cleanly without cluttering the screen
        }
    }

    // ---- Lunar Scythe RMB: Unlimited-Mana 360° Circular Slash ----
    private static void fireScytheCircleSlash(ServerPlayer player, ServerLevel level,
                                              double manaSpent, boolean awak, boolean interrupted) {
        Vec3 origin = player.position().add(0, 1.0, 0);
        float radius = EquinoxStaffScytheMechanics.computeScytheCircleRadius(manaSpent);
        float dmg = EquinoxStaffScytheMechanics.computeScytheCircleDamage(manaSpent, awak);
        long now = level.getGameTime();
        boolean total = isTotalEquinox(player);

        AABB box = new AABB(
                origin.x - radius - 0.5, origin.y - 2.0, origin.z - radius - 0.5,
                origin.x + radius + 0.5, origin.y + 3.0, origin.z + radius + 0.5);
        int hits = 0;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
                cand -> EclipseBladeItem.isDetonatableTarget(player, cand))) {
            double dist = Math.hypot(e.getX() - origin.x, e.getZ() - origin.z);
            if (dist > radius) continue;
            int brand = getBrandStacks(e, now);
            float finalDmg = dmg * (1.0F + 0.08F * brand);
            if (brand > 0) SOLAR_BRANDS.remove(e.getUUID());
            DualityDamageTypes.through(e, e.damageSources().indirectMagic(null, player), finalDmg);
            applyPolarityElements(player, e, false, total);
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, manaSpent >= 100 ? 1 : 0));
            if (manaSpent >= 100) {
                e.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
            }
            if (total) {
                player.heal(EquinoxStaffScytheMath.capHeal(finalDmg, 0.12F, 6));
            }
            hits++;
        }
        if (hits > 0 && manaSpent >= 60) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 0));
        }

        level.playSound(null, origin.x, origin.y, origin.z,
                ModSounds.STAFF_SCYTHE_REAP.get(), SoundSource.PLAYERS, 0.58F, manaSpent >= 140 ? 0.80F : 0.96F);
        float powerScale = Math.max(1.0f, Math.min(2.4f, 1.0f + (float) (manaSpent / 150.0)));
        S2CAnimeAnimPacket.sendToTrackingAndSelf(player, ANIM_SCYTHE_CIRCLE_SLASH, 18, 9,
                S2CAnimeAnimPacket.MODE_NORMAL, powerScale);
        StaffScytheVfxPacket.send(level, StaffScytheVfxPacket.KIND_SCYTHE_CIRCLE,
                origin.x, origin.y, origin.z,
                origin.x + radius, origin.y, origin.z, awak, (float) manaSpent);
        if (interrupted) {
            // Silent auto-release — VFX & SFX convey the slash cleanly without cluttering the screen
        }
    }

    // ---- Staff Skill Wheel: Vạn Kiếm Quy Tông & Phi Kiếm Loạn Vũ ----
    private static void castVanKiemQuyTong(ServerPlayer player, ServerLevel level, boolean awak, int maxSwords) {
        long now = level.getGameTime();
        CompoundTag pd = player.getPersistentData();
        if (now < pd.getLong(PD_RAIN_READY)) return;

        var state = PlayerSkillController.getState(player);
        int count = EquinoxStaffScytheMechanics.computeAffordableSwords(state.getCurrentMana(), awak, maxSwords);
        if (count <= 0) {
            player.displayClientMessage(Component.literal("§cNot enough mana (" + Math.round(EquinoxStaffScytheMechanics.manaPerSword(awak)) + " mana/sword)"), true);
            return;
        }
        double totalCost = count * EquinoxStaffScytheMechanics.manaPerSword(awak);
        state.setCurrentMana(state.getCurrentMana() - totalCost);
        PlayerSkillController.syncToClient(player);
        pd.putLong(PD_RAIN_READY, now + EquinoxStaffScytheMechanics.RAIN_CD_TICKS);

        AimResult aim = resolveAimTarget(player, level, EquinoxStaffScytheMechanics.STAFF_AIM_RANGE);
        Vec3 targetPos = aim.point();
        double gateY = targetPos.y + 9.5;
        UUID targetId = aim.entity() != null ? aim.entity().getUUID() : null;

        StaffScytheVfxPacket.send(level, StaffScytheVfxPacket.KIND_SKY_GATE,
                targetPos.x, gateY, targetPos.z, targetPos.x, targetPos.y, targetPos.z, awak, count);
        level.playSound(null, targetPos.x, gateY, targetPos.z,
                ModSounds.STAFF_SCYTHE_SURGE.get(), SoundSource.PLAYERS, 0.56F, 1.08F);

        for (int i = 0; i < count; i++) {
            double ang = (i * 2.39996) + level.random.nextDouble() * 0.4;
            double spread = Math.sqrt(i + 1) * 0.65;
            spread = Math.min(4.8, spread);
            Vec3 sx = new Vec3(targetPos.x + Math.cos(ang) * spread, gateY + (level.random.nextDouble() - 0.5),
                    targetPos.z + Math.sin(ang) * spread);
            Vec3 fallback = new Vec3(targetPos.x + Math.cos(ang) * spread * 0.45,
                    aim.entity() != null ? targetPos.y : targetPos.y + 0.1,
                    targetPos.z + Math.sin(ang) * spread * 0.45);
            long impactAt = now + 4L + (long) ((i * 24.0) / Math.max(1, count));
            boolean crit = level.random.nextFloat() < 0.22F;
            float dmg = EquinoxStaffScytheMechanics.computePerSwordDamage(awak, 0, crit);
            PENDING_SWORDS.add(new PendingSword(player.getUUID(), level.dimension().location(),
                    sx, fallback, targetId, impactAt, dmg, awak, crit, true));
        }

        // Silent cast — Heaven's Gate VFX & sword chorus communicate count cleanly without text clutter
    }

    private static void castPhiKiemLoanVu(ServerPlayer player, ServerLevel level, boolean awak) {
        long now = level.getGameTime();
        CompoundTag pd = player.getPersistentData();
        if (now < pd.getLong(PD_VOLLEY_READY)) return;

        var state = PlayerSkillController.getState(player);
        int count = EquinoxStaffScytheMechanics.computeAffordableSwords(state.getCurrentMana(), awak, 10);
        if (count <= 0) {
            player.displayClientMessage(Component.literal("§cNot enough mana"), true);
            return;
        }
        double totalCost = count * EquinoxStaffScytheMechanics.manaPerSword(awak);
        state.setCurrentMana(state.getCurrentMana() - totalCost);
        PlayerSkillController.syncToClient(player);
        pd.putLong(PD_VOLLEY_READY, now + EquinoxStaffScytheMechanics.VOLLEY_CD_TICKS);

        AimResult aim = resolveAimTarget(player, level, EquinoxStaffScytheMechanics.STAFF_AIM_RANGE);
        UUID targetId = aim.entity() != null ? aim.entity().getUUID() : null;
        Vec3 eye = player.getEyePosition();
        for (int i = 0; i < count; i++) {
            double ang = (i - count * 0.5) * 0.35;
            Vec3 side = new Vec3(-Math.sin(Math.toRadians(player.getYRot())), 0, Math.cos(Math.toRadians(player.getYRot())));
            Vec3 sx = eye.add(side.scale(ang * 1.4)).add(0, 0.8 + (i % 2) * 0.4, 0);
            PENDING_SWORDS.add(new PendingSword(player.getUUID(), level.dimension().location(),
                    sx, aim.point(), targetId, now + 3L + i, EquinoxStaffScytheMechanics.computePerSwordDamage(awak, 0, false),
                    awak, false, true));
        }
        level.playSound(null, eye.x, eye.y, eye.z, ModSounds.STAFF_SCYTHE_BOLT.get(), SoundSource.PLAYERS, 0.50F, 1.24F);
    }

    private static void castDiPhapNguKiem(ServerPlayer player, ServerLevel level, boolean awak) {
        long now = level.getGameTime();
        CompoundTag pd = player.getPersistentData();
        if (now < pd.getLong(PD_DIPHAP_READY)) return;
        var state = PlayerSkillController.getState(player);
        if (state.getCurrentMana() < 25.0) return;
        state.setCurrentMana(state.getCurrentMana() - 25.0);
        PlayerSkillController.syncToClient(player);
        pd.putLong(PD_DIPHAP_READY, now + 60L);
        fireBonusTrackingSwords(player, level, awak, awak ? 6 : 5);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 0));
    }

    private static void fireBonusTrackingSwords(ServerPlayer player, ServerLevel level, boolean awak, int count) {
        long now = level.getGameTime();
        AimResult aim = resolveAimTarget(player, level, EquinoxStaffScytheMechanics.STAFF_AIM_RANGE);
        UUID targetId = aim.entity() != null ? aim.entity().getUUID() : null;
        Vec3 eye = player.getEyePosition();
        for (int i = 0; i < count; i++) {
            double a = (i * Math.PI * 2.0) / Math.max(1, count);
            Vec3 sx = eye.add(Math.cos(a) * 1.6, 1.2, Math.sin(a) * 1.6);
            PENDING_SWORDS.add(new PendingSword(player.getUUID(), level.dimension().location(),
                    sx, aim.point(), targetId, now + 3L + i * 2L,
                    EquinoxStaffScytheMechanics.computePerSwordDamage(awak, 1, false) * 0.85F, awak, false, false));
        }
    }

    private static void executeSingleSwordImpact(ServerPlayer owner, ServerLevel level, PendingSword ps, long now) {
        Vec3 end = ps.fallbackEnd();
        LivingEntity hitEntity = null;
        if (ps.targetId() != null) {
            Entity e = level.getEntity(ps.targetId());
            if (e instanceof LivingEntity le && le.isAlive() && EclipseBladeItem.isDetonatableTarget(owner, le)) {
                hitEntity = le;
                end = le.position().add(0, le.getBbHeight() * 0.5, 0);
            }
        }
        if (hitEntity == null) {
            List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, new AABB(end, end).inflate(1.8),
                    cand -> EclipseBladeItem.isDetonatableTarget(owner, cand));
            if (!near.isEmpty()) hitEntity = near.get(0);
        }

        StaffScytheVfxPacket.send(level, StaffScytheVfxPacket.KIND_SWORD_FLIGHT,
                ps.startPos().x, ps.startPos().y, ps.startPos().z,
                end.x, end.y, end.z, ps.awakened(), ps.crit() ? 2.0F : 0.0F);

        if (hitEntity != null) {
            int brand = getBrandStacks(hitEntity, now);
            float dmg = ps.dmg() * (1.0F + 0.05F * brand);
            DualityDamageTypes.through(hitEntity, hitEntity.damageSources().indirectMagic(null, owner), dmg);
            boolean total = isTotalEquinox(owner);
            applyPolarityElements(owner, hitEntity, true, total);
            if (level.random.nextFloat() < 0.20F) addBrandStack(hitEntity, now, 1);
            if (total) owner.heal(EquinoxStaffScytheMath.capHeal(dmg, 0.12F, 3));
        }
        // Only paid swords plant as refundable mana blades!
        plantSword(owner.getUUID(), level, new Vec3(end.x, Math.floor(end.y) + 0.1, end.z), now, ps.awakened(), ps.refundable());
    }

    private static void plantSword(UUID ownerId, ServerLevel level, Vec3 pos, long now, boolean awakened, boolean refundable) {
        net.minecraft.core.BlockPos base = net.minecraft.core.BlockPos.containing(pos.x, pos.y, pos.z);
        double groundY = Double.NaN;
        for (int dy = 0; dy <= 2; dy++) {
            net.minecraft.core.BlockPos bp = base.below(dy);
            var shape = level.getBlockState(bp).getCollisionShape(level, bp);
            if (!shape.isEmpty()) {
                groundY = bp.getY() + Math.min(1.0, shape.max(net.minecraft.core.Direction.Axis.Y)) + 0.02;
                break;
            }
        }
        if (Double.isNaN(groundY)) {
            // No solid ground within 2 blocks (e.g., flying Ender Dragon over End void) — emit spark instead of floating blade
            StaffScytheVfxPacket.send(level, StaffScytheVfxPacket.KIND_SWORD_SPARK,
                    pos.x, pos.y, pos.z, pos.x, pos.y, pos.z, awakened, 1.0F);
            return;
        }
        Vec3 grounded = new Vec3(pos.x, groundY, pos.z);
        long ownCount = PLANTED_SWORDS.stream().filter(p -> p.ownerId().equals(ownerId)).count();
        if (ownCount >= EquinoxStaffScytheMechanics.MAX_PLANTED_SWORDS) {
            PLANTED_SWORDS.stream().filter(p -> p.ownerId().equals(ownerId)).findFirst().ifPresent(PLANTED_SWORDS::remove);
        }
        PLANTED_SWORDS.add(new PlantedSword(ownerId, level.dimension().location(), grounded,
                now + EquinoxStaffScytheMechanics.PLANTED_LIFE_TICKS, awakened, refundable));
        StaffScytheVfxPacket.send(level, StaffScytheVfxPacket.KIND_SWORD_PLANTED,
                grounded.x, grounded.y, grounded.z, grounded.x, grounded.y + 1.5, grounded.z, awakened,
                EquinoxStaffScytheMechanics.PLANTED_LIFE_TICKS / 20.0F);
    }

    // ---- Scythe Skill Wheel: Vạn Kiếm Hộ Thể, Hắc Nguyệt Thuấn Hộ, Đoạt Hồn Hoàn Nguyên ----
    private static void activateVanKiemHoThe(ServerPlayer player, ServerLevel level, boolean awak, boolean fromTransform) {
        long now = level.getGameTime();
        CompoundTag pd = player.getPersistentData();
        if (now < pd.getLong(PD_RING_READY)) return;
        pd.putLong(PD_RING_READY, now + EquinoxStaffScytheMechanics.RING_CD_TICKS);

        int recalled = recallSwordsInternal(player, level, Integer.MAX_VALUE, awak);
        if (fromTransform && recalled <= 0) {
            return; // Staff->Scythe only raises ring if swords were actually recalled (no free DR exploit!)
        }
        int ringSwords = EquinoxStaffScytheMechanics.computeRecallRingCount(recalled);
        int deflects = EquinoxStaffScytheMechanics.computeRingDeflectCharges(ringSwords);
        ACTIVE_RINGS.put(player.getUUID(), new RingState(
                player.getUUID(), level.dimension().location(), ringSwords, deflects,
                now + EquinoxStaffScytheMechanics.RING_DURATION_TICKS, awak));

        level.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                ModSounds.STAFF_SCYTHE_TRANSFORM.get(), SoundSource.PLAYERS, 0.56F, 1.06F);
        StaffScytheVfxPacket.send(level, StaffScytheVfxPacket.KIND_SWORD_RING,
                player.getX(), player.getY() + 1.0, player.getZ(),
                player.getId(), 0.0,
                EquinoxStaffScytheMechanics.RING_DURATION_TICKS, awak, ringSwords);
        // Silent cast — dual blade ring formation communicates count cleanly without text clutter
    }

    private static void castHacNguyetThuanHo(ServerPlayer player, ServerLevel level, boolean awak) {
        long now = level.getGameTime();
        CompoundTag pd = player.getPersistentData();
        if (now < pd.getLong(PD_COUNTER_READY)) return;
        var state = PlayerSkillController.getState(player);
        if (state.getCurrentMana() < 25.0) return;
        state.setCurrentMana(state.getCurrentMana() - 25.0);
        PlayerSkillController.syncToClient(player);
        pd.putLong(PD_COUNTER_READY, now + EquinoxStaffScytheMechanics.COUNTER_CD_TICKS);

        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 120, awak ? 2 : 1));
        Vec3 origin = player.position();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(5.2),
                cand -> EclipseBladeItem.isDetonatableTarget(player, cand))) {
            Vec3 push = e.position().subtract(origin).multiply(1, 0, 1);
            if (push.lengthSqr() > 1e-4) {
                push = push.normalize().scale(0.85);
                e.setDeltaMovement(e.getDeltaMovement().add(push.x, 0.28, push.z));
                e.hurtMarked = true;
            }
            int brand = getBrandStacks(e, now);
            float dmg = (awak ? 18.0F : 13.0F) + brand * 6.0F;
            if (brand > 0) SOLAR_BRANDS.remove(e.getUUID());
            DualityDamageTypes.through(e, e.damageSources().indirectMagic(null, player), dmg);
            ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.DARKNESS, 1, 80, player, ABILITY_ID));
        }
        level.playSound(null, origin.x, origin.y + 1.0, origin.z,
                ModSounds.STAFF_SCYTHE_REAP.get(), SoundSource.PLAYERS, 0.56F, 1.15F);
        StaffScytheVfxPacket.send(level, StaffScytheVfxPacket.KIND_SCYTHE_CIRCLE,
                origin.x, origin.y + 1.0, origin.z, origin.x + 5.2, origin.y + 1.0, origin.z, awak, 75.0F);
    }

    private static void recallAllArenaSwords(ServerPlayer player, ServerLevel level, boolean awak, boolean silent) {
        int recalled = recallSwordsInternal(player, level, Integer.MAX_VALUE, awak);
        // Silent recall — flying swords converging on the player show the refund directly
    }

    private static int recallSwordsInternal(ServerPlayer player, ServerLevel level, int maxCount, boolean awak) {
        List<PlantedSword> pull = new ArrayList<>();
        UUID ownerId = player.getUUID();
        ResourceLocation dim = level.dimension().location();
        Vec3 chest = player.position().add(0, 1.1, 0);
        for (PlantedSword ps : PLANTED_SWORDS) {
            if (pull.size() >= maxCount) break;
            if (ps.ownerId().equals(ownerId) && ps.dim().equals(dim)
                    && ps.pos().distanceToSqr(chest) <= 64.0 * 64.0) {
                pull.add(ps);
            }
        }
        if (pull.isEmpty()) return 0;
        PLANTED_SWORDS.removeAll(pull);

        int refundableCount = 0;
        for (PlantedSword ps : pull) {
            if (ps.refundable()) refundableCount++;
            StaffScytheVfxPacket.send(level, StaffScytheVfxPacket.KIND_SWORD_FLIGHT,
                    ps.pos().x, ps.pos().y + 0.6, ps.pos().z,
                    chest.x, chest.y, chest.z, awak, 1.0F);
            // Return-path slice damage once per enemy along segment
            AABB box = new AABB(ps.pos(), chest).inflate(1.2);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
                    cand -> EclipseBladeItem.isDetonatableTarget(player, cand))) {
                Vec3 mid = e.position().add(0, e.getBbHeight() * 0.5, 0);
                double d = EquinoxStaffScytheMechanics.distancePointToSegment(
                        mid.x, mid.y, mid.z, ps.pos().x, ps.pos().y + 0.5, ps.pos().z, chest.x, chest.y, chest.z);
                if (d <= EquinoxStaffScytheMechanics.RETURN_HIT_WIDTH) {
                    DualityDamageTypes.through(e, e.damageSources().indirectMagic(null, player),
                            EquinoxStaffScytheMechanics.computeReturnSwordDamage(awak, 0));
                    ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.DARKNESS, 1, 60, player, ABILITY_ID));
                }
            }
        }
        double refund = EquinoxStaffScytheMechanics.computeRecallRefund(refundableCount);
        if (refund > 0.0) {
            var state = PlayerSkillController.getState(player);
            state.setCurrentMana(state.getCurrentMana() + refund);
            PlayerSkillController.syncToClient(player);
        }
        return pull.size();
    }

    private static void tickRingContactCuts(ServerPlayer owner, ServerLevel level, RingState rs, long now) {
        double r = EquinoxStaffScytheMechanics.RING_HIT_RADIUS;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(r),
                cand -> EclipseBladeItem.isDetonatableTarget(owner, cand))) {
            if (Math.hypot(e.getX() - owner.getX(), e.getZ() - owner.getZ()) > r) continue;
            float dmg = (rs.awakened ? 6.5F : 4.5F) + Math.min(8.0F, rs.swords * 0.25F);
            DualityDamageTypes.through(e, e.damageSources().indirectMagic(null, owner), dmg);
            ElementAPI.apply(ElementApplication.fromAbility(e, ElementIds.DARKNESS, 1, 50, owner, ABILITY_ID));
            grantMana(owner, 2.0);
        }
    }

    // ---- Scythe LMB (Subtle Faint Slash + Pull Nearby Swords for Mana Refund) ----
    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity) {
        if (!isScythe(stack)) {
            return false;
        }
        if (entity.level().isClientSide()) {
            EquinoxStaffScytheClientBridge.triggerLocalScytheSwing(entity);
            return false;
        }
        if (entity instanceof ServerPlayer sp) {
            long now = sp.level().getGameTime();
            CompoundTag pd = sp.getPersistentData();
            long prevTick = pd.getLong(PD_LMB_ANIM_TICK);
            if (now - prevTick >= 5L) {
                int step = (now - prevTick) > 26L ? 0 : (pd.getInt("DualityScytheCombo") + 1) % 3;
                pd.putLong(PD_LMB_ANIM_TICK, now);
                pd.putInt("DualityScytheCombo", step);
                String anim = switch (step) {
                    case 1 -> "scythe_reap_lmb_2";
                    case 2 -> "scythe_reap_lmb_3";
                    default -> ANIM_SCYTHE_REAP_LMB;
                };
                int dur = step == 2 ? 12 : 10;
                int climax = step == 2 ? 6 : 5;
                S2CAnimeAnimPacket.sendToTrackingAndSelf(sp, anim, dur, climax,
                        S2CAnimeAnimPacket.MODE_NORMAL, 1.0f);
            }
        }
        return false;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!attacker.level().isClientSide() && attacker instanceof ServerPlayer player
                && EclipseBladeItem.isDetonatableTarget(player, target)) {
            ServerLevel sLevel = player.serverLevel();
            boolean awak = isAwakened(stack);
            if (isScythe(stack)) {
                recallSwordsInternal(player, sLevel, 6, awak);
                Vec3 look = flatLook(player);
                Vec3 o = player.position().add(0, 1.05, 0);
                StaffScytheVfxPacket.send(sLevel, StaffScytheVfxPacket.KIND_ECLIPSE_REAP,
                        o.x, o.y, o.z, o.x + look.x * 2.8, o.y, o.z + look.z * 2.8, awak, 0.35F);
            } else {
                addBrandStack(target, sLevel.getGameTime(), 1);
                grantMana(player, 4.0);
                applyPolarityElements(player, target, true, isTotalEquinox(player));
            }
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    // ---- Shift + RMB Stance Transform (Âm Dương Hợp Kiếm) ----
    private void handleTransform(ServerPlayer sp, ServerLevel sLevel, ItemStack stack, boolean toStaff) {
        boolean awak = isAwakened(stack);
        long now = sLevel.getGameTime();
        CompoundTag pd = sp.getPersistentData();
        triggerAnim(sp, GeoItem.getOrAssignId(stack, sLevel), "main",
                toStaff ? "transform_to_staff" : "transform_to_scythe");
        S2CAnimeAnimPacket.sendToTrackingAndSelf(sp, ANIM_STAFF_SCYTHE_SHIFT, 12, 6,
                S2CAnimeAnimPacket.MODE_NORMAL, 1.0f);
        StaffScytheVfxPacket.send(sLevel,
                toStaff ? StaffScytheVfxPacket.KIND_TRANSFORM_STAFF : StaffScytheVfxPacket.KIND_TRANSFORM_SCYTHE,
                sp.getX(), sp.getY() + 1.0, sp.getZ(), sp.getX(), sp.getY() + 1.0, sp.getZ(), awak);

        if (!toStaff) {
            // Staff -> Scythe: Auto-recall all swords straight into Vạn Kiếm Hộ Thể ring!
            pd.putLong(PD_TO_SCYTHE_AT, now);
            activateVanKiemHoThe(sp, sLevel, awak, true);
        } else {
            // Scythe -> Staff: Compress active ring into Cự Kiếm Âm Dương piercing forward!
            pd.putLong(PD_TO_STAFF_AT, now);
            RingState ring = ACTIVE_RINGS.remove(sp.getUUID());
            StaffScytheVfxPacket.send(sLevel, StaffScytheVfxPacket.KIND_SWORD_RING_CLEAR,
                    sp.getX(), sp.getY(), sp.getZ(), sp.getId(), 0, 0, awak, 0);
            if (ring != null && ring.swords > 0) {
                int powerSwords = ring.swords;
                AimResult aim = resolveAimTarget(sp, sLevel, 24.0);
                Vec3 s = sp.getEyePosition().add(0, -0.2, 0);
                Vec3 e = aim.point();
                float dmg = (awak ? 16.0F : 12.0F) + powerSwords * 2.2F;
                AABB box = new AABB(s, e).inflate(1.8);
                for (LivingEntity le : sLevel.getEntitiesOfClass(LivingEntity.class, box,
                        cand -> EclipseBladeItem.isDetonatableTarget(sp, cand))) {
                    Vec3 mid = le.position().add(0, le.getBbHeight() * 0.5, 0);
                    if (EquinoxStaffScytheMechanics.distancePointToSegment(
                            mid.x, mid.y, mid.z, s.x, s.y, s.z, e.x, e.y, e.z) <= 2.1) {
                        DualityDamageTypes.through(le, le.damageSources().indirectMagic(null, sp), dmg);
                        applyPolarityElements(sp, le, true, true);
                    }
                }
                sLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        ModSounds.STAFF_SCYTHE_SURGE.get(), SoundSource.PLAYERS, 0.56F, 0.88F);
                StaffScytheVfxPacket.send(sLevel, StaffScytheVfxPacket.KIND_GIANT_SWORD,
                        s.x, s.y, s.z, e.x, e.y, e.z, awak, powerSwords);
            }
        }

        if (awak && pd.getLong(PD_TO_STAFF_AT) > 0L && pd.getLong(PD_TO_SCYTHE_AT) > 0L
                && Math.abs(pd.getLong(PD_TO_STAFF_AT) - pd.getLong(PD_TO_SCYTHE_AT)) <= 240L) {
            pd.putLong(PD_TO_STAFF_AT, 0L);
            pd.putLong(PD_TO_SCYTHE_AT, 0L);
            pd.putLong(PD_TOTAL_UNTIL, now + 160L);
            StaffScytheVfxPacket.send(sLevel, StaffScytheVfxPacket.KIND_TOTAL_EQUINOX,
                    sp.getX(), sp.getY() + 0.25, sp.getZ(), sp.getX(), sp.getY() + 0.25, sp.getZ(), true);
            sp.displayClientMessage(Component.translatable("message.duality.staff_scythe.total_equinox")
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
        }
    }

    // ---- Helpers ----
    private static int getBrandStacks(LivingEntity target, long now) {
        Brand b = SOLAR_BRANDS.get(target.getUUID());
        if (b == null || now > b.expireTick()) {
            SOLAR_BRANDS.remove(target.getUUID());
            return 0;
        }
        return b.stacks();
    }

    private static void addBrandStack(LivingEntity target, long now, int delta) {
        int next = Math.max(0, Math.min(5, getBrandStacks(target, now) + delta));
        if (next > 0) SOLAR_BRANDS.put(target.getUUID(), new Brand(next, now + 160L));
    }

    private static void applyPolarityElements(ServerPlayer player, LivingEntity target, boolean solar, boolean total) {
        if (total) {
            ElementAPI.apply(ElementApplication.fromAbility(target, ElementIds.LIGHT, 1, 70, player, ABILITY_ID));
            ElementAPI.apply(ElementApplication.fromAbility(target, ElementIds.DARKNESS, 1, 70, player, ABILITY_ID));
        } else {
            ElementAPI.apply(ElementApplication.fromAbility(
                    target, solar ? ElementIds.LIGHT : ElementIds.DARKNESS, 1, 70, player, ABILITY_ID));
        }
    }

    private static void grantMana(ServerPlayer player, double amount) {
        var state = PlayerSkillController.getState(player);
        state.setCurrentMana(state.getCurrentMana() + amount);
        PlayerSkillController.syncToClient(player);
    }

    private static Vec3 flatLook(Player player) {
        Vec3 look = player.getLookAngle().multiply(1, 0, 1);
        return look.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : look.normalize();
    }

    private static void sendChargeActionBar(ServerPlayer sp, ChargeState c) {
        // Intentionally silent — charging VFX & mana bar show charge progression cleanly without HUD spam
    }

    private static void sendStatusActionBar(ServerPlayer sp, ServerLevel level) {
        // Intentionally silent — arena blades & orbital ring visually communicate state directly in 3D
    }

    @Override
    public boolean isValidRepairItem(ItemStack toRepair, ItemStack repair) {
        return repair.is(ModItems.CELESTIAL_INGOT.get()) || repair.is(ModItems.ABYSSAL_INGOT.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        boolean scythe = isScythe(stack);
        boolean awak = isAwakened(stack);
        tooltip.add(Component.translatable(scythe ? "tooltip.duality.staff_scythe.form_scythe" : "tooltip.duality.staff_scythe.form_staff")
                .withStyle(scythe ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GOLD, ChatFormatting.BOLD));
        if (awak) {
            tooltip.add(Component.translatable("tooltip.duality.staff_scythe.awakened").withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.literal(scythe
                ? "Hold RMB: Unlimited-mana 360° Slash (50 mana/s). LMB: Faint cleave + recall."
                : "Hold RMB: Unlimited-mana Solar Beam (50 mana/s). Auto-fires on interrupt.")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Hold [R]: Skill Wheel · [V]: Cast · Shift+RMB: Transform")
                .withStyle(ChatFormatting.DARK_AQUA));
        if (level != null && level.isClientSide() && EquinoxStaffScytheClientBridge.hasShiftDown()) {
            tooltip.add(Component.literal("☀ Staff Beam: D = " + (awak ? "14 + 0.68" : "10 + 0.58") + "×Mana (no cap)").withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.literal("☀ Myriad Swords: 10(8.5) mana/sword · " + (awak ? "11.2" : "8.5") + " dmg/sword · +4 refund").withStyle(ChatFormatting.YELLOW));
            tooltip.add(Component.literal("☽ Scythe 360°: D = " + (awak ? "16 + 0.78" : "12 + 0.68") + "×Mana · R = min(7.5, 3.5+0.19√M)").withStyle(ChatFormatting.LIGHT_PURPLE));
            tooltip.add(Component.literal("☽ Aegis of Blades: DR = min(55%, 12%+1.2%×N) · shatters arrows").withStyle(ChatFormatting.DARK_PURPLE));
            tooltip.add(Component.literal("✦ Interrupt: auto-fires spent mana unless anti-interrupt equipped").withStyle(ChatFormatting.AQUA));
        } else {
            tooltip.add(Component.translatable("tooltip.duality.staff_scythe.hold_shift")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        EquinoxStaffScytheClientBridge.initializeClient(consumer);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 2, state -> {
            ItemStack stack = state.getData(DataTickets.ITEMSTACK);
            boolean scythe = stack != null && isScythe(stack);
            return state.setAndContinue(scythe ? IDLE_SCYTHE : IDLE_STAFF);
        })
                .triggerableAnim("transform_to_scythe", TRANSFORM_TO_SCYTHE)
                .triggerableAnim("transform_to_staff", TRANSFORM_TO_STAFF)
                .triggerableAnim("cast_pulse", CAST_PULSE));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
