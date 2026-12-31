package com.ember.duality.forge;

import com.ember.duality.registry.ModBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Zero-GUI world-space 3D Forge Pedestal &amp; Weapon Showcase Block.
 * Right-click places center weapon (display pedestal), up to 4 orbiting reagents, and empty-hand
 * right-click starts the 3.5s Equinox Forge ritual when ingredients match a recipe or runestone imbue.
 */
public class EquinoxForgeBlock extends BaseEntityBlock {

    private static final VoxelShape SHAPE = Shapes.or(
            box(1.0, 0.0, 1.0, 15.0, 3.0, 15.0),
            box(3.0, 3.0, 3.0, 13.0, 12.0, 13.0),
            box(0.5, 12.0, 0.5, 15.5, 15.5, 15.5),
            box(2.0, 15.5, 2.0, 14.0, 18.0, 14.0)
    );

    public EquinoxForgeBlock(Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EquinoxForgeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return createTickerHelper(type, ModBlockEntities.EQUINOX_FORGE.get(), EquinoxForgeBlockEntity::serverTick);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos,
                                 Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof EquinoxForgeBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (be.isRitualActive()) {
            player.displayClientMessage(Component.translatable("message.duality.forge.busy")
                    .withStyle(ChatFormatting.GOLD), true);
            return InteractionResult.CONSUME;
        }

        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            if (player.isShiftKeyDown()) {
                ItemStack out = be.removeLastReagent();
                if (out.isEmpty()) out = be.removeCenterItem();
                if (!out.isEmpty()) {
                    giveOrDrop(player, out);
                    level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.7F, 1.0F);
                }
                return InteractionResult.CONSUME;
            }
            if (level instanceof ServerLevel serverLevel && be.tryStartRitual(serverLevel)) {
                return InteractionResult.CONSUME;
            }
            boolean hasReagents = be.getReagents().stream().anyMatch(s -> !s.isEmpty());
            if (!be.getCenterItem().isEmpty() && hasReagents) {
                player.displayClientMessage(Component.literal("No matching Equinox Forge recipe. Shift+RMB to retrieve.")
                        .withStyle(ChatFormatting.YELLOW), true);
                return InteractionResult.CONSUME;
            }
            ItemStack center = be.removeCenterItem();
            if (!center.isEmpty()) {
                giveOrDrop(player, center);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.7F, 1.0F);
            } else {
                player.displayClientMessage(Component.translatable("message.duality.forge.hint")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            return InteractionResult.CONSUME;
        }

        ItemStack one = held.copy();
        one.setCount(1);
        if (be.getCenterItem().isEmpty()) {
            be.setCenterItem(one);
            if (!player.getAbilities().instabuild) held.shrink(1);
            level.playSound(null, pos, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 0.65F, 1.25F);
            return InteractionResult.CONSUME;
        }
        if (be.addReagent(one)) {
            if (!player.getAbilities().instabuild) held.shrink(1);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.7F, 1.2F);
            return InteractionResult.CONSUME;
        }
        if (level instanceof ServerLevel serverLevel && be.tryStartRitual(serverLevel)) {
            return InteractionResult.CONSUME;
        }
        player.displayClientMessage(Component.translatable("message.duality.forge.full")
                .withStyle(ChatFormatting.YELLOW), true);
        return InteractionResult.CONSUME;
    }

    private static void giveOrDrop(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof EquinoxForgeBlockEntity be) {
            be.dropContents(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
