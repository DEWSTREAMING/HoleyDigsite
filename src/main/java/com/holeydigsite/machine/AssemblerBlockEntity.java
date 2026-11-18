package com.holeydigsite.machine;

import com.holeydigsite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

public class AssemblerBlockEntity extends WaterProcessingBlockEntity {
    public AssemblerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ASSEMBLER.get(), pos, state);
    }

    @Override
    public ResourceLocation machineId() {
        return AssemblerBlock.ID;
    }

    @Override
    public String mode() {
        BlockState state = getBlockState();
        if (state.hasProperty(AssemblerBlock.MODE)) {
            return state.getValue(AssemblerBlock.MODE).getSerializedName();
        }
        return "riveted_plate";
    }

    public String modeMessageKey() {
        BlockState state = getBlockState();
        AssemblerBlock.Mode mode = state.hasProperty(AssemblerBlock.MODE) ? state.getValue(AssemblerBlock.MODE) : AssemblerBlock.Mode.RIVETED_PLATE;
        return mode.messageKey();
    }
}
