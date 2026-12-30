package com.ember.duality.imbue;

import com.ember.duality.Duality;
import com.ember.duality.element.ElementAPI;
import com.ember.duality.element.ElementApplication;
import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.registry.DualityConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side universal weapon imbuing hook enabling Duality's 9 Elements &amp; 36 Reactions
 * on any vanilla or modded melee weapon, bow, crossbow, or thrown trident.
 * Safe against chunk-reload double-stamping, Thorns/synthetic recursion, and unbounded ICD growth.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class ElementalImbueEvents {

    private static final String ARROW_EL_KEY = "duality_imbue_arrow_el";
    private static final String ARROW_INT_KEY = "duality_imbue_arrow_int";
    private static final String ARROW_DUR_KEY = "duality_imbue_arrow_dur";
    private static final String ARROW_CHECKED_KEY = "duality_imbue_checked";
    private static final ResourceLocation ABILITY_ID = new ResourceLocation(Duality.MOD_ID, "elemental_imbue");
    private static final int MAX_ICD_ENTRIES = 2048;

    private static final ThreadLocal<Boolean> IN_IMBUE = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final Map<String, Long> ICD_MAP = new ConcurrentHashMap<>();

    private ElementalImbueEvents() {}

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ICD_MAP.clear();
    }

    @SubscribeEvent
    public static void onArrowSpawn(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk() || !DualityConfig.imbueEnabled()) return;
        if (!(event.getEntity() instanceof AbstractArrow arrow)) return;
        CompoundTag data = arrow.getPersistentData();
        if (data.getBoolean(ARROW_CHECKED_KEY)) return;
        data.putBoolean(ARROW_CHECKED_KEY, true);

        Entity owner = arrow.getOwner();
        if (!(owner instanceof Player player)) return;

        long now = event.getLevel().getGameTime();
        ItemStack sourceWeapon;
        if (arrow instanceof ThrownTrident thrown) {
            CompoundTag tTag = new CompoundTag();
            thrown.addAdditionalSaveData(tTag);
            sourceWeapon = tTag.contains("Trident", net.minecraft.nbt.Tag.TAG_COMPOUND)
                    ? ItemStack.of(tTag.getCompound("Trident"))
                    : ItemStack.EMPTY;
        } else {
            sourceWeapon = player.getMainHandItem();
            if (!ElementalImbueHelper.isRangedWeapon(sourceWeapon)) {
                sourceWeapon = player.getOffhandItem();
            }
            if (!ElementalImbueHelper.isRangedWeapon(sourceWeapon)) return;
        }

        ElementalImbueHelper.ActiveImbue imbue = ElementalImbueHelper.resolve(sourceWeapon, now);
        if (imbue == null) return;

        data.putString(ARROW_EL_KEY, imbue.elementId().toString());
        data.putInt(ARROW_INT_KEY, imbue.intensity());
        data.putInt(ARROW_DUR_KEY, imbue.auraTicks());
        if (!imbue.permanent()) {
            ElementalImbueHelper.consumeTempHit(sourceWeapon, now);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.isCanceled() || event.getEntity().level().isClientSide()) return;
        if (!DualityConfig.imbueEnabled() || Boolean.TRUE.equals(IN_IMBUE.get())) return;
        if (event.getAmount() <= 0.0F) return;

        LivingEntity target = event.getEntity();
        Entity attackerEntity = event.getSource().getEntity();
        if (!(attackerEntity instanceof Player player)) return;
        if (!EclipseBladeItem.isDetonatableTarget(player, target)) return;

        Entity direct = event.getSource().getDirectEntity();
        long now = target.level().getGameTime();
        ResourceLocation elementId;
        int intensity;
        int auraTicks;
        int icd;

        if (direct instanceof AbstractArrow arrow) {
            CompoundTag data = arrow.getPersistentData();
            if (!data.contains(ARROW_EL_KEY)) return;
            elementId = ElementalImbueHelper.elementOrNull(data.getString(ARROW_EL_KEY));
            intensity = Math.max(1, data.getInt(ARROW_INT_KEY));
            auraTicks = Math.max(40, data.getInt(ARROW_DUR_KEY));
            icd = intensity >= ElementalImbueHelper.PERM_INTENSITY
                    ? ElementalImbueHelper.PERM_ICD_TICKS : ElementalImbueHelper.TEMP_ICD_TICKS;
        } else if (direct == player && event.getSource().is(DamageTypes.PLAYER_ATTACK)) {
            ItemStack weapon = player.getMainHandItem();
            if (!ElementalImbueHelper.isImbuableWeapon(weapon)) return;
            ElementalImbueHelper.ActiveImbue imbue = ElementalImbueHelper.resolve(weapon, now);
            if (imbue == null) return;
            elementId = imbue.elementId();
            intensity = imbue.intensity();
            auraTicks = imbue.auraTicks();
            icd = imbue.icdTicks();
            if (!imbue.permanent()) {
                ElementalImbueHelper.consumeTempHit(weapon, now);
            }
        } else {
            return;
        }

        if (elementId == null) return;
        if (!tryConsumeIcd(player.getUUID(), target.getUUID(), now, icd)) return;

        IN_IMBUE.set(Boolean.TRUE);
        try {
            ElementAPI.apply(ElementApplication.fromAbility(
                    target, elementId, intensity, auraTicks, player, ABILITY_ID));
        } finally {
            IN_IMBUE.remove();
        }
    }

    private static boolean tryConsumeIcd(UUID attacker, UUID target, long now, int icdTicks) {
        if (ICD_MAP.size() > MAX_ICD_ENTRIES) {
            ICD_MAP.entrySet().removeIf(e -> now >= e.getValue());
        }
        String key = attacker + ":" + target;
        Long readyAt = ICD_MAP.get(key);
        if (readyAt != null && now < readyAt) {
            return false;
        }
        ICD_MAP.put(key, now + icdTicks);
        return true;
    }
}
