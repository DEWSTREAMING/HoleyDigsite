package com.holeydigsite.machine;

import com.holeydigsite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

public class PressBlockEntity extends WaterProcessingBlockEntity {
    public PressBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PRESS.get(), pos, state);
    }

    @Override
    public ResourceLocation machineId() {
        return PressBlock.ID;
    }

    @Override
    public String mode() {
        BlockState state = getBlockState();
        if (state.hasProperty(PressBlock.MODE)) {
            return state.getValue(PressBlock.MODE).getSerializedName();
        }
        return "nails";
    }
}
