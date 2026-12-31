package com.ember.duality.forge;

import com.ember.duality.forge.tempering.EquinoxTempering;
import com.ember.duality.forge.tempering.TemperingRoll;
import com.ember.duality.imbue.ElementalImbueHelper;
import com.ember.duality.imbue.ElementalRunestoneItem;
import com.ember.duality.registry.ModBlockEntities;
import com.ember.duality.registry.ModItems;
import com.ember.duality.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Stores the center showcase item, up to 4 orbiting reagents, and active 3.5-second (70-tick)
 * ritual crafting state for {@link EquinoxForgeBlock}.
 */
public class EquinoxForgeBlockEntity extends BlockEntity implements GeoBlockEntity {

    public static final int REAGENT_SLOTS = 4;
    public static final int RITUAL_DURATION_TICKS = 70;

    private static final RawAnimation IDLE_ANIM = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation RITUAL_ANIM = RawAnimation.begin().thenLoop("ritual");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private ItemStack centerItem = ItemStack.EMPTY;
    private final NonNullList<ItemStack> reagents = NonNullList.withSize(REAGENT_SLOTS, ItemStack.EMPTY);
    private int ritualTicks = 0;
    private ResourceLocation activeRecipeId = null;
    private String pendingImbueElement = "";
    private boolean pendingPurify = false;

    // Per-player Keep-Old / Accept-New Tempering preview map (multi-player safe; never mutates item until accepted)
    public record PendingTemper(TemperingRoll roll, String stackFingerprint) {}

    private final Map<UUID, PendingTemper> pendingTempers = new LinkedHashMap<>();

    public EquinoxForgeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EQUINOX_FORGE.get(), pos, state);
    }

    public ItemStack getCenterItem() {
        return centerItem;
    }

    public NonNullList<ItemStack> getReagents() {
        return reagents;
    }

    public int getRitualTicks() {
        return ritualTicks;
    }

    public boolean isRitualActive() {
        return ritualTicks > 0;
    }

    public boolean hasPendingTemperFor(@Nullable UUID playerId) {
        return playerId != null && pendingTempers.containsKey(playerId);
    }

    @Nullable
    public PendingTemper getPendingTemper(@Nullable UUID playerId) {
        return playerId == null ? null : pendingTempers.get(playerId);
    }

    public void setPendingTemper(UUID playerId, TemperingRoll roll, String stackFingerprint) {
        if (playerId == null || roll == null) {
            return;
        }
        pendingTempers.put(playerId, new PendingTemper(roll, stackFingerprint != null ? stackFingerprint : ""));
        sync();
    }

    public void clearPendingTemper(@Nullable UUID playerId) {
        if (playerId != null && pendingTempers.remove(playerId) != null) {
            sync();
        }
    }

    public void setCenterItem(ItemStack stack) {
        this.centerItem = stack;
        sync();
    }

    public boolean addReagent(ItemStack one) {
        for (int i = 0; i < REAGENT_SLOTS; i++) {
            if (reagents.get(i).isEmpty()) {
                reagents.set(i, one);
                sync();
                return true;
            }
        }
        return false;
    }

    public ItemStack removeLastReagent() {
        for (int i = REAGENT_SLOTS - 1; i >= 0; i--) {
            if (!reagents.get(i).isEmpty()) {
                ItemStack out = reagents.get(i).copy();
                reagents.set(i, ItemStack.EMPTY);
                sync();
                return out;
            }
        }
        return ItemStack.EMPTY;
    }

    public ItemStack removeCenterItem() {
        if (centerItem.isEmpty()) return ItemStack.EMPTY;
        ItemStack out = centerItem.copy();
        centerItem = ItemStack.EMPTY;
        sync();
        return out;
    }

    public boolean tryStartRitual(ServerLevel level) {
        if (isRitualActive() || centerItem.isEmpty()) return false;

        List<ItemStack> nonEmptyReagents = new ArrayList<>();
        for (ItemStack s : reagents) {
            if (!s.isEmpty()) nonEmptyReagents.add(s);
        }
        if (nonEmptyReagents.isEmpty()) return false;

        // 1) Check explicit duality:equinox_forge recipes first.
        EquinoxForgeRecipe matched = findMatchingRecipe(level, centerItem, nonEmptyReagents);
        if (matched != null) {
            this.activeRecipeId = matched.getId();
            this.pendingImbueElement = "";
            this.pendingPurify = false;
            this.ritualTicks = 1;
            sync();
            level.playSound(null, worldPosition, ModSounds.EQUINOX_FORGE_START.get(),
                    SoundSource.BLOCKS, 1.0F, 1.0F);
            EquinoxForgeVfxPacket.send(level, worldPosition, EquinoxForgeVfxPacket.KIND_START, 0xF5C542);
            return true;
        }

        // 2) Check permanent Runestone imbuing / Purifying Whetstone (1 center weapon + 1 stone).
        if (com.ember.duality.registry.DualityConfig.imbueEnabled()
                && nonEmptyReagents.size() == 1 && ElementalImbueHelper.isImbuableWeapon(centerItem)) {
            ItemStack stone = nonEmptyReagents.get(0);
            if (stone.getItem() instanceof ElementalRunestoneItem runestone) {
                this.activeRecipeId = null;
                this.pendingImbueElement = runestone.getElementId().toString();
                this.pendingPurify = false;
                this.ritualTicks = 1;
                sync();
                level.playSound(null, worldPosition, ModSounds.EQUINOX_FORGE_START.get(),
                        SoundSource.BLOCKS, 0.9F, 1.15F);
                EquinoxForgeVfxPacket.send(level, worldPosition, EquinoxForgeVfxPacket.KIND_IMBUE,
                        ElementalImbueHelper.colorFor(runestone.getElementId()));
                return true;
            }
            if (stone.is(ModItems.PURIFYING_WHETSTONE.get()) && ElementalImbueHelper.hasAnyImbue(centerItem)) {
                this.activeRecipeId = null;
                this.pendingImbueElement = "";
                this.pendingPurify = true;
                this.ritualTicks = 1;
                sync();
                level.playSound(null, worldPosition, ModSounds.EQUINOX_FORGE_START.get(),
                        SoundSource.BLOCKS, 0.9F, 1.25F);
                EquinoxForgeVfxPacket.send(level, worldPosition, EquinoxForgeVfxPacket.KIND_IMBUE, 0xE8F4FF);
                return true;
            }
        }
        return false;
    }

    @Nullable
    public static EquinoxForgeRecipe findMatchingRecipe(Level level, ItemStack center, List<ItemStack> reagents) {
        for (EquinoxForgeRecipe forgeRecipe : level.getRecipeManager().getAllRecipesFor(EquinoxForgeRecipe.TYPE)) {
            if (forgeRecipe.matchesStacks(center, reagents)) {
                return forgeRecipe;
            }
        }
        return null;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, EquinoxForgeBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel) || !be.isRitualActive()) {
            return;
        }
        be.ritualTicks++;
        if (be.ritualTicks < RITUAL_DURATION_TICKS) {
            if (be.ritualTicks % 10 == 0) {
                be.setChanged();
            }
            return;
        }

        // Complete ritual (re-verify match in case /reload changed recipes mid-ritual!)
        if (be.activeRecipeId != null) {
            var opt = serverLevel.getRecipeManager().byKey(be.activeRecipeId);
            List<ItemStack> currentReagents = new ArrayList<>();
            for (ItemStack s : be.reagents) if (!s.isEmpty()) currentReagents.add(s);
            if (opt.isPresent() && opt.get() instanceof EquinoxForgeRecipe recipe
                    && recipe.matchesStacks(be.centerItem, currentReagents)) {
                be.centerItem = recipe.assembleFrom(be.centerItem);
                clearReagents(be);
                EquinoxForgeVfxPacket.send(serverLevel, pos, EquinoxForgeVfxPacket.KIND_COMPLETE, 0xE8B954);
                serverLevel.playSound(null, pos, ModSounds.EQUINOX_FORGE_COMPLETE.get(),
                        SoundSource.BLOCKS, 1.15F, 1.0F);
            }
        } else if (!be.pendingImbueElement.isEmpty()) {
            ResourceLocation elId = ElementalImbueHelper.elementOrNull(be.pendingImbueElement);
            if (elId != null && com.ember.duality.registry.DualityConfig.imbueEnabled()) {
                ElementalImbueHelper.applyPermanent(be.centerItem, elId);
                clearReagents(be);
                EquinoxForgeVfxPacket.send(serverLevel, pos, EquinoxForgeVfxPacket.KIND_COMPLETE,
                        ElementalImbueHelper.colorFor(elId));
                serverLevel.playSound(null, pos, ModSounds.IMBUE_APPLY.get(),
                        SoundSource.BLOCKS, 1.0F, 1.05F);
            }
        } else if (be.pendingPurify) {
            ElementalImbueHelper.clearAll(be.centerItem);
            clearReagents(be);
            EquinoxForgeVfxPacket.send(serverLevel, pos, EquinoxForgeVfxPacket.KIND_COMPLETE, 0xFFFFFF);
            serverLevel.playSound(null, pos, ModSounds.IMBUE_PURIFY.get(),
                    SoundSource.BLOCKS, 1.0F, 1.1F);
        }

        be.ritualTicks = 0;
        be.activeRecipeId = null;
        be.pendingImbueElement = "";
        be.pendingPurify = false;
        be.sync();
    }

    private static void clearReagents(EquinoxForgeBlockEntity be) {
        for (int i = 0; i < REAGENT_SLOTS; i++) {
            be.reagents.set(i, ItemStack.EMPTY);
        }
    }

    public void dropContents(Level level, BlockPos pos) {
        if (!centerItem.isEmpty()) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, centerItem);
            centerItem = ItemStack.EMPTY;
        }
        for (int i = 0; i < REAGENT_SLOTS; i++) {
            if (!reagents.get(i).isEmpty()) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, reagents.get(i));
                reagents.set(i, ItemStack.EMPTY);
            }
        }
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (!centerItem.isEmpty()) {
            tag.put("Center", centerItem.save(new CompoundTag()));
        }
        ListTag list = new ListTag();
        for (int i = 0; i < REAGENT_SLOTS; i++) {
            if (!reagents.get(i).isEmpty()) {
                CompoundTag entry = reagents.get(i).save(new CompoundTag());
                entry.putByte("Slot", (byte) i);
                list.add(entry);
            }
        }
        tag.put("Reagents", list);
        tag.putInt("RitualTicks", ritualTicks);
        if (activeRecipeId != null) {
            tag.putString("ActiveRecipe", activeRecipeId.toString());
        }
        if (!pendingImbueElement.isEmpty()) {
            tag.putString("PendingImbue", pendingImbueElement);
        }
        tag.putBoolean("PendingPurify", pendingPurify);
        if (!pendingTempers.isEmpty()) {
            ListTag temperList = new ListTag();
            for (Map.Entry<UUID, PendingTemper> entry : pendingTempers.entrySet()) {
                CompoundTag temperTag = new CompoundTag();
                temperTag.putUUID("Player", entry.getKey());
                temperTag.put("Roll", EquinoxTempering.writeToTag(entry.getValue().roll()));
                temperTag.putString("Fingerprint", entry.getValue().stackFingerprint());
                temperList.add(temperTag);
            }
            tag.put("PendingTemperings", temperList);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        centerItem = tag.contains("Center", Tag.TAG_COMPOUND)
                ? ItemStack.of(tag.getCompound("Center")) : ItemStack.EMPTY;
        clearReagents(this);
        if (tag.contains("Reagents", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Reagents", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                int slot = entry.getByte("Slot") & 255;
                if (slot < REAGENT_SLOTS) {
                    reagents.set(slot, ItemStack.of(entry));
                }
            }
        }
        ritualTicks = tag.getInt("RitualTicks");
        activeRecipeId = tag.contains("ActiveRecipe", Tag.TAG_STRING)
                ? ResourceLocation.tryParse(tag.getString("ActiveRecipe")) : null;
        pendingImbueElement = tag.getString("PendingImbue");
        pendingPurify = tag.getBoolean("PendingPurify");
        pendingTempers.clear();
        if (tag.contains("PendingTemperings", Tag.TAG_LIST)) {
            ListTag temperList = tag.getList("PendingTemperings", Tag.TAG_COMPOUND);
            for (int i = 0; i < temperList.size(); i++) {
                CompoundTag temperTag = temperList.getCompound(i);
                UUID pid = temperTag.hasUUID("Player") ? temperTag.getUUID("Player") : null;
                TemperingRoll roll = temperTag.contains("Roll", Tag.TAG_COMPOUND)
                        ? EquinoxTempering.readFromTag(temperTag.getCompound("Roll")) : null;
                if (pid != null && roll != null) {
                    pendingTempers.put(pid, new PendingTemper(roll, temperTag.getString("Fingerprint")));
                }
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        saveAdditional(tag);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4,
                state -> state.setAndContinue(isRitualActive() ? RITUAL_ANIM : IDLE_ANIM)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
