package com.holeydigsite.machine;

import com.holeydigsite.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

public class RollingMillBlockEntity extends WaterProcessingBlockEntity {
    public RollingMillBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ROLLING_MILL.get(), pos, state);
    }

    @Override
    public ResourceLocation machineId() {
        return RollingMillBlock.ID;
    }
}
