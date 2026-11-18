package com.holeydigsite.util;

import com.holeydigsite.registry.ModItems;
import com.holeydigsite.registry.ModParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/**
 * Extra particles of working machines in the Cinematic graphics setting. Called from {@code animateTick}, which only
 * runs on the client and only for blocks near the player, so every call adds a handful of particles at most.
 */
public final class MachineFx {
    private MachineFx() {}

    private static final ParticleOptions DIRT = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState());
    private static final ParticleOptions SAWDUST = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_PLANKS.defaultBlockState());
    private static final ParticleOptions CHAFF = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.HAY_BLOCK.defaultBlockState());

    private static double spread(RandomSource r, double width) {
        return (r.nextDouble() - 0.5) * width;
    }

    /** Spray where the water meets the riffles, mist over the tray, drips off the outlet. */
    public static void sluice(Level level, BlockPos pos, Direction facing, RandomSource r) {
        double fx = facing.getStepX(), fz = facing.getStepZ();
        double cx = pos.getX() + 0.5, cz = pos.getZ() + 0.5;
        boolean alongX = facing.getAxis() == Direction.Axis.X;
        for (int i = 0; i < 2; i++) {
            level.addParticle(ParticleTypes.SPLASH,
                    cx + fx * 0.1 + (alongX ? spread(r, 0.2) : spread(r, 0.6)), pos.getY() + 0.55,
                    cz + fz * 0.1 + (alongX ? spread(r, 0.6) : spread(r, 0.2)),
                    fx * 0.03, 0.12, fz * 0.03);
        }
        if (r.nextInt(2) == 0) {
            level.addParticle(ParticleTypes.WHITE_SMOKE,
                    cx + fx * 0.25 + spread(r, 0.5), pos.getY() + 0.65, cz + fz * 0.25 + spread(r, 0.5), 0, 0.012, 0);
        }
        if (r.nextInt(2) == 0) {
            level.addParticle(ParticleTypes.FALLING_WATER,
                    cx + fx * 0.52 + (alongX ? 0 : spread(r, 0.5)), pos.getY() + 0.25,
                    cz + fz * 0.52 + (alongX ? spread(r, 0.5) : 0), 0, 0, 0);
        }
    }

    /** A dust puff where a clump comes out and crumbs falling off the auger. */
    public static void drill(Level level, BlockPos pos, Direction facing, RandomSource r) {
        double fx = facing.getStepX(), fz = facing.getStepZ();
        double x = pos.getX() + 0.5 + fx * 0.6, z = pos.getZ() + 0.5 + fz * 0.6;
        level.addParticle(ParticleTypes.POOF, x + spread(r, 0.3), pos.getY() + 0.3, z + spread(r, 0.3), fx * 0.02, 0.02, fz * 0.02);
        for (int i = 0; i < 2; i++) {
            level.addParticle(DIRT, x + spread(r, 0.5) - fx * 0.3, pos.getY() + 0.5 + r.nextDouble() * 0.3, z + spread(r, 0.5) - fz * 0.3, 0, -0.02, 0);
        }
    }

    /** A thin trickle of sparks and embers rising off a lit forge. */
    public static void forge(Level level, BlockPos pos, boolean hot, RandomSource r) {
        double x = pos.getX() + 0.5, y = pos.getY() + 1.0, z = pos.getZ() + 0.5;
        level.addParticle(ModParticles.EMBER.get(), x + spread(r, 0.5), y, z + spread(r, 0.5), 0, 0.03 + r.nextDouble() * 0.02, 0);
        if (hot || r.nextInt(2) == 0) {
            level.addParticle(ModParticles.EMBER.get(), x + spread(r, 0.5), y - 0.2, z + spread(r, 0.5), 0, 0.04, 0);
        }
        if (r.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, x + spread(r, 0.4), y, z + spread(r, 0.4),
                    spread(r, 0.1), 0.08, spread(r, 0.1));
        }
    }

    /** Embers over molten metal in a crucible or mold. */
    public static void molten(Level level, BlockPos pos, double y, RandomSource r) {
        level.addParticle(ModParticles.EMBER.get(), pos.getX() + 0.5 + spread(r, 0.5), pos.getY() + y, pos.getZ() + 0.5 + spread(r, 0.5),
                0, 0.025, 0);
    }

    /** A few embers popping where a pour lands in a mold. */
    public static void landing(Level level, BlockPos pos, double y, RandomSource r) {
        for (int i = 0; i < 3; i++) {
            level.addParticle(ModParticles.EMBER.get(), pos.getX() + 0.5 + spread(r, 0.2), pos.getY() + y, pos.getZ() + 0.5 + spread(r, 0.2),
                    spread(r, 0.06), 0.05 + r.nextDouble() * 0.05, spread(r, 0.06));
        }
    }

    public static void sawmill(Level level, BlockPos pos, Direction facing, RandomSource r) {
        level.addParticle(SAWDUST, pos.getX() + 0.5 + facing.getStepX() * 0.15 + spread(r, 0.5), pos.getY() + 0.95,
                pos.getZ() + 0.5 + facing.getStepZ() * 0.15 + spread(r, 0.5), spread(r, 0.1), 0.08, spread(r, 0.1));
        level.addParticle(SAWDUST, pos.getX() + 0.5 + spread(r, 0.5), pos.getY() + 0.9, pos.getZ() + 0.5 + spread(r, 0.5), 0, -0.01, 0);
    }

    public static void threshingDrum(Level level, BlockPos pos, RandomSource r) {
        level.addParticle(CHAFF, pos.getX() + 0.5 + spread(r, 0.8), pos.getY() + 1.4, pos.getZ() + 0.5 + spread(r, 0.8),
                spread(r, 0.06), 0.06, spread(r, 0.06));
        level.addParticle(CHAFF, pos.getX() + 0.5 + spread(r, 0.8), pos.getY() + 1.2, pos.getZ() + 0.5 + spread(r, 0.8), 0, -0.01, 0);
    }

    public static void ropeMachine(Level level, BlockPos pos, RandomSource r) {
        level.addParticle(new ItemParticleOption(ParticleTypes.ITEM, new net.minecraft.world.item.ItemStack(ModItems.HEMP.get())),
                pos.getX() + 0.5 + spread(r, 0.6), pos.getY() + 1.4, pos.getZ() + 0.5 + spread(r, 0.3), spread(r, 0.05), 0.04, spread(r, 0.05));
    }
}
