package com.ember.duality.item;

import com.ember.duality.alignment.Affinity;
import com.ember.duality.boss.BossAPI;
import com.ember.duality.boss.BossProfile;
import com.ember.duality.elite.EliteAPI;
import com.ember.duality.elite.EliteProfile;
import com.ember.duality.equipment.EquipmentRarity;
import com.ember.duality.threat.ThreatAPI;
import com.ember.duality.threat.ThreatTier;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.List;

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
public class GodslayersPrideItem extends SwordItem {

    /** Trophy ceiling. Fifteen distinct Legendary or Godlike identities. */
    public static final int MAX_TROPHIES = 15;

    /** Damage added per trophy, as a fraction. */
    public static final float BONUS_PER_TROPHY = 0.025f;

    /**
     * The most one trophy bonus may add to a single damage instance, in absolute points.
     *
     * <p>This is the guard against the bonus compounding with the rest of the mod. Because the bonus is
     * universal it necessarily sees other weapons' procs -- an Eclipse Blade detonation, a Leviathan Fang true
     * strike -- and 37.5% of a large proc is a much bigger number than 37.5% of a sword swing. Left uncapped,
     * the strongest single hit in the mod would grow by a third simply for holding this in the off hand, which
     * is the multiplicative stacking that a percentage bonus on top of a percentage system always threatens.
     *
     * <p>6.0 is chosen so the cap binds exactly where it should: a full-strength swing of this weapon
     * (8.0 x 37.5% = 3.0) is comfortably under it and pays in full, while a 24-damage detonation is held to
     * +6.0 rather than +9.0. The weapon own numbers are never clipped by its own safeguard.
     */
    public static final float MAX_BONUS_PER_HIT = 6.0f;

    /** The lowest Threat tier whose death is worth a trophy. */
    public static final ThreatTier MIN_TIER = ThreatTier.LEGENDARY;

    /**
     * Trophy counts at which the weapon changes appearance.
     *
     * <p>Five stages over fifteen trophies, weighted so the last one is the cap exactly. A player at 14 trophies
     * is still visibly one short, which is the point of a visual progression -- if stage 5 arrived early the
     * remaining trophies would be invisible.
     */
    public static final int[] STAGE_THRESHOLDS = {0, 3, 7, 11, 15};

    private static final String TAG_TROPHIES = "DualityGodslayerTrophies";

    /**
     * 8.0 damage at 1.6 swings a second -- 12.8 melee bare, which is exactly a vanilla netherite sword.
     *
     * <p>Deliberately unremarkable as crafted. A MYTHIC weapon that were also the strongest thing in the mod on
     * the day it was forged would make its own progression pointless, and the extreme recipe is already the
     * price of admission. At the {@value #MAX_TROPHIES}-trophy cap it swings for 11.0 and reaches 17.6 -- below
     * the Aethernox Bow 20.0 and the Eclipse Blade 24.84, because those two convert their output through procs
     * and this one is a flat, unconditional, permanent multiplier that also applies to everything else the
     * wielder is carrying.
     */
    public GodslayersPrideItem() {
        super(Tiers.NETHERITE, 3, -2.4F, new Item.Properties()
                .stacksTo(1).rarity(Rarity.EPIC).fireResistant());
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
        return BONUS_PER_TROPHY * Math.max(0, Math.min(MAX_TROPHIES, trophies));
    }

    /**
     * The absolute bonus added to a {@code base}-damage instance, after the per-hit cap.
     *
     * <p>Kept as a pure function of two floats so the cap is testable without a world, a player or an event.
     */
    public static float bonusFor(float base, int trophies) {
        if (base <= 0f) return 0f;
        return Math.min(MAX_BONUS_PER_HIT, base * bonusFraction(trophies));
    }

    /** Visual stage, 1 through 5. */
    public static int stage(int trophies) {
        int stage = 1;
        for (int i = 0; i < STAGE_THRESHOLDS.length; i++) {
            if (trophies >= STAGE_THRESHOLDS[i]) stage = i + 1;
        }
        return stage;
    }

    /** Visual stage of a stack, for the model predicate. */
    public static int stage(@Nullable ItemStack stack) {
        return stage(trophies(stack));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        // Glows only once it is finished. The one unmistakable signal that there is nothing left to collect.
        return trophies(stack) >= MAX_TROPHIES;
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
