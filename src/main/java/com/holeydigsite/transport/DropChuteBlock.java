package com.holeydigsite.transport;

import com.holeydigsite.belt.ClumpBeltBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * An unpowered, vertical tube with an open top. It accepts items from a belt, incline, or machine
 * pointing into its side or from above, and passes them straight down through any number of stacked chutes to the
 * first non-chute block below.
 *
 * <p>No ticking and no storage, pass-through only. If the target below cannot take the item right now, or is missing or invalid
 * (chests, hoppers, air, locked plots), the chute refuses the item, making the feeding belt wait so nothing is ever lost.</p>
 */
public class DropChuteBlock extends Block implements ItemTarget, net.minecraft.world.level.block.EntityBlock {

    /** Hollow square tube with 2-block-pixel thick walls. */
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(2, 0, 2, 14, 16, 4),   // North wall
            Block.box(2, 0, 12, 14, 16, 14), // South wall
            Block.box(2, 0, 4, 4, 16, 12),   // West wall
            Block.box(12, 0, 4, 14, 16, 12)  // East wall
    ).optimize();

    public DropChuteBlock(Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DropChuteBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        String skin = stack.get(com.holeydigsite.registry.ModDataComponents.SKIN.get());
        if (skin != null && !skin.isEmpty()) {
            if (level.getBlockEntity(pos) instanceof DropChuteBlockEntity chute) {
                chute.setSkin(skin, com.holeydigsite.skin.SkinWear.of(stack));
            }
        }
    }

    @Override
    protected java.util.List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        java.util.List<ItemStack> drops = new java.util.ArrayList<>(super.getDrops(state, params));
        net.minecraft.world.level.block.entity.BlockEntity be = params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY);
        if (be instanceof DropChuteBlockEntity chute) {
            String skin = chute.getSkin();
            if (skin != null && !skin.isEmpty() && !skin.equals("default")) {
                for (ItemStack drop : drops) {
                    if (drop.getItem() instanceof net.minecraft.world.item.BlockItem bi && bi.getBlock() instanceof DropChuteBlock) {
                        drop.set(com.holeydigsite.registry.ModDataComponents.SKIN.get(), skin);
                        com.holeydigsite.skin.SkinWear.set(drop, chute.getWear());
                    }
                }
            }
        }
        return drops;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext context,
                                java.util.List<net.minecraft.network.chat.Component> tooltip,
                                net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.holeydigsite.drop_chute")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** Finds the first non-chute block position directly beneath this chute or stack of chutes. */
    @Nullable
    public static BlockPos findBottomTarget(Level level, BlockPos pos) {
        BlockPos cur = pos.below();
        for (int i = 0; i < 256; i++) {
            if (cur.getY() < level.getMinBuildHeight()) {
                return null;
            }
            BlockState s = level.getBlockState(cur);
            if (s.getBlock() instanceof DropChuteBlock) {
                cur = cur.below();
                continue;
            }
            return cur;
        }
        return null;
    }

    @Override
    public boolean canAcceptItem(Level level, BlockPos pos, BlockState state, Direction from, ItemStack one) {
        if (from == Direction.DOWN || one.isEmpty()) {
            return false;
        }
        BlockPos bottom = findBottomTarget(level, pos);
        if (bottom == null) {
            return false;
        }
        return ItemOutputs.canOutput(level, bottom, Direction.UP, one);
    }

    @Override
    public void acceptItem(Level level, BlockPos pos, BlockState state, Direction from, ItemStack one) {
        BlockPos bottom = findBottomTarget(level, pos);
        if (bottom != null && ItemOutputs.tryOutput(level, bottom, Direction.UP, one)) {
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5F, 1.3F);
            if (level instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.CRIT, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 3, 0.1, 0.1, 0.1, 0.05);
            }
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!ClumpBeltBlock.playerInsertable(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            int want = player.isShiftKeyDown() ? stack.getCount() : 1;
            int dropped = 0;
            ItemStack one = stack.copyWithCount(1);
            while (dropped < want && canAcceptItem(level, pos, state, Direction.UP, one)) {
                acceptItem(level, pos, state, Direction.UP, one);
                dropped++;
            }
            if (dropped == 0) {
                return ItemInteractionResult.CONSUME;
            }
            stack.consume(dropped, player);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
