package com.holeydigsite.machine;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.plot.PlotLock;
import com.holeydigsite.site.SiteProtection;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Assembler: water-powered belt machine that builds the decor blocks from parts.
 * Sneak and right-click with an empty hand cycles the mode. Empty hand takes buffered output.
 */
public class AssemblerBlock extends WaterProcessingBlock {
    public static final MapCodec<AssemblerBlock> CODEC = simpleCodec(AssemblerBlock::new);
    public static final ResourceLocation ID = HoleyDigsite.id("assembler");

    private static final VoxelShape SHAPE = net.minecraft.world.phys.shapes.Shapes.block();

    public enum Mode implements StringRepresentable {
        RIVETED_PLATE("riveted_plate", "message.holeydigsite.assembler.mode_riveted_plate"),
        RIVETED_PLATE_SLAB("riveted_plate_slab", "message.holeydigsite.assembler.mode_riveted_plate_slab"),
        BOLTED_BEAM("bolted_beam", "message.holeydigsite.assembler.mode_bolted_beam"),
        STUDDED_CRATE("studded_crate", "message.holeydigsite.assembler.mode_studded_crate");

        private final String name;
        private final String messageKey;
        Mode(String name, String messageKey) {
            this.name = name;
            this.messageKey = messageKey;
        }

        public String messageKey() { return messageKey; }

        @Override
        public String getSerializedName() { return name; }

        public Mode next() { return values()[(ordinal() + 1) % values().length]; }

        @Nullable
        public static Mode byName(String name) {
            for (Mode m : values()) {
                if (m.name.equals(name)) return m;
            }
            return null;
        }
    }

    public static final EnumProperty<Mode> MODE = EnumProperty.create("mode", Mode.class);

    public AssemblerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(MODE, Mode.RIVETED_PLATE));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public ResourceLocation machineId() {
        return ID;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(MODE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return super.getStateForPlacement(context).setValue(MODE, Mode.RIVETED_PLATE);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!PlotLock.canUse(player, level, pos)) {
            return InteractionResult.FAIL;
        }
        if (SiteProtection.restricted(player) && SiteProtection.isProtected(level, pos)) {
            SiteProtection.tell(player);
            return InteractionResult.FAIL;
        }

        // Sneak and empty hand switches mode, always.
        if (player.isShiftKeyDown()) {
            Mode current = state.getValue(MODE);
            Mode next = current.next();
            applyMode(level, pos, state, MODE, next, player, next.messageKey());
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // Empty hand takes the buffer when there is something in it (same as the other two machines).
        if (level.getBlockEntity(pos) instanceof WaterProcessingBlockEntity be && !be.outputBuffer().isEmpty()) {
            return super.useWithoutItem(state, level, pos, player, hit);
        }

        return InteractionResult.PASS;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AssemblerBlockEntity(pos, state);
    }
}
