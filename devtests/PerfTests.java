package com.holeydigsite.devtest;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.belt.BeltMode;
import com.holeydigsite.belt.ClumpBeltBlock;
import com.holeydigsite.belt.ClumpBeltBlockEntity;
import com.holeydigsite.registry.ModBlockEntities;
import com.holeydigsite.registry.ModBlocks;
import com.holeydigsite.sluice.SluiceBoxBlock;
import com.holeydigsite.sluice.SluiceBoxBlockEntity;
import com.holeydigsite.util.GraphicsConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Blocked belts sleep: no block entity ticker while BLOCKED, a scheduled recheck instead, and every way a blocked belt
 * can be freed still gets it moving. Plus the graphics modes' numbers.
 * Layout (template "empty"): unpowered sluice at (2,1,2) facing east, belts west of it facing east.
 */
@GameTestHolder(HoleyDigsite.MODID)
@PrefixGameTestTemplate(false)
public class PerfTests {
    private static final BlockPos SLUICE = new BlockPos(2, 1, 2);
    private static final BlockPos FRONT = new BlockPos(1, 1, 2);
    private static final BlockPos BACK = new BlockPos(0, 1, 2);

    private static void check(GameTestHelper h, boolean cond, String msg) {
        if (!cond) h.fail(msg);
    }

    private static void clear(GameTestHelper h) {
        for (int x = 0; x < 5; x++) for (int y = 1; y <= 3; y++) for (int z = 0; z < 5; z++) {
            h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
    }

    private static void belt(GameTestHelper h, BlockPos rel) {
        BlockPos abs = h.absolutePos(rel);
        BlockState s = ModBlocks.CLUMP_BELT.get().defaultBlockState().setValue(ClumpBeltBlock.FACING, Direction.EAST);
        h.getLevel().setBlock(abs, Block.updateFromNeighbourShapes(s, h.getLevel(), abs), 3);
        TestWater.underBelt(h, rel);
    }

    /** Unpowered sluice with a full queue, so whatever reaches it waits. */
    private static SluiceBoxBlockEntity fullSluice(GameTestHelper h) {
        h.setBlock(SLUICE, ModBlocks.SLUICE_BOX.get().defaultBlockState().setValue(SluiceBoxBlock.FACING, Direction.EAST));
        SluiceBoxBlockEntity s = (SluiceBoxBlockEntity) h.getBlockEntity(SLUICE);
        s.addClumps(SluiceBoxBlockEntity.MAX_QUEUE);
        return s;
    }

    private static ClumpBeltBlockEntity be(GameTestHelper h, BlockPos rel) {
        return (ClumpBeltBlockEntity) h.getBlockEntity(rel);
    }

    private static BeltMode mode(GameTestHelper h, BlockPos rel) {
        return h.getBlockState(rel).getValue(ClumpBeltBlock.MODE);
    }

    private static void emptyQueue(GameTestHelper h, SluiceBoxBlockEntity s) {
        while (s.queued() > 0) {
            s.washOneClump(h.getLevel(), h.absolutePos(SLUICE));
        }
    }

    /** A blocked belt has no ticker but a scheduled recheck, and moves on once the sluice has room again. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void blockedBeltSleepsThenMoves(GameTestHelper h) {
        clear(h);
        SluiceBoxBlockEntity sluice = fullSluice(h);
        belt(h, FRONT);
        be(h, FRONT).insertByPlayer(2);
        h.startSequence()
                .thenExecuteAfter(60, () -> {
                    BlockState s = h.getBlockState(FRONT);
                    check(h, mode(h, FRONT) == BeltMode.BLOCKED, "belt BLOCKED, was " + mode(h, FRONT));
                    check(h, s.getTicker(h.getLevel(), ModBlockEntities.CLUMP_BELT.get()) == null, "no ticker while blocked");
                    check(h, h.getLevel().getBlockTicks().hasScheduledTick(h.absolutePos(FRONT), s.getBlock()),
                            "a recheck is scheduled");
                    check(h, be(h, FRONT).clumpCount() == 2, "both clumps wait, " + be(h, FRONT).clumpCount());
                    sluice.washOneClump(h.getLevel(), h.absolutePos(SLUICE));
                })
                .thenExecuteAfter(30, () -> {
                    check(h, be(h, FRONT).clumpCount() == 1, "one clump went in after the sluice made room, "
                            + be(h, FRONT).clumpCount());
                    check(h, sluice.queued() == SluiceBoxBlockEntity.MAX_QUEUE, "queue full again, " + sluice.queued());
                })
                .thenSucceed();
    }

    /** Two blocked belts in a row: freeing the sluice clears the front belt, and the one behind moves up. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void backedUpChainClears(GameTestHelper h) {
        clear(h);
        SluiceBoxBlockEntity sluice = fullSluice(h);
        belt(h, BACK);
        belt(h, FRONT);
        be(h, BACK).insertByPlayer(4);
        h.startSequence()
                .thenExecuteAfter(80, () -> be(h, BACK).insertByPlayer(3))
                .thenExecuteAfter(80, () -> {
                    check(h, mode(h, FRONT) == BeltMode.BLOCKED && mode(h, BACK) == BeltMode.BLOCKED,
                            "both belts BLOCKED, " + mode(h, FRONT) + " " + mode(h, BACK));
                    check(h, be(h, FRONT).clumpCount() == 4 && be(h, BACK).clumpCount() == 3,
                            "4 on the front belt and 3 behind, " + be(h, FRONT).clumpCount() + " " + be(h, BACK).clumpCount());
                    emptyQueue(h, sluice);
                })
                .thenExecuteAfter(100, () -> {
                    check(h, sluice.queued() == SluiceBoxBlockEntity.MAX_QUEUE, "4 reached the sluice, " + sluice.queued());
                    check(h, be(h, FRONT).clumpCount() == 3 && be(h, BACK).isEmpty(),
                            "the 3 behind moved up, " + be(h, FRONT).clumpCount() + " " + be(h, BACK).clumpCount());
                    check(h, mode(h, BACK) == BeltMode.EMPTY, "back belt EMPTY, " + mode(h, BACK));
                    check(h, h.getEntities(EntityType.ITEM).isEmpty(), "nothing dropped");
                })
                .thenSucceed();
    }

    /** Swapping the full sluice for a belt wakes the blocked belt through the block change alone. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void replacingTheTargetWakesBelt(GameTestHelper h) {
        clear(h);
        fullSluice(h);
        belt(h, FRONT);
        be(h, FRONT).insertByPlayer(1);
        h.startSequence()
                .thenExecuteAfter(60, () -> {
                    check(h, mode(h, FRONT) == BeltMode.BLOCKED, "belt BLOCKED, was " + mode(h, FRONT));
                    h.getLevel().removeBlock(h.absolutePos(SLUICE), false);
                    belt(h, SLUICE);
                })
                .thenExecuteAfter(30, () -> {
                    check(h, be(h, FRONT).isEmpty(), "clump moved on to the new belt");
                    check(h, be(h, SLUICE).clumpCount() == 1, "new belt holds it, " + be(h, SLUICE).clumpCount());
                })
                .thenSucceed();
    }

    /** A blocked belt switched off by redstone stays put when the way clears, and moves once switched back on. */
    @GameTest(template = "empty", timeoutTicks = 250)
    public static void redstoneStopHoldsBlockedBelt(GameTestHelper h) {
        clear(h);
        SluiceBoxBlockEntity sluice = fullSluice(h);
        belt(h, FRONT);
        be(h, FRONT).insertByPlayer(1);
        BlockPos lever = new BlockPos(1, 1, 3);
        h.startSequence()
                .thenExecuteAfter(60, () -> {
                    check(h, mode(h, FRONT) == BeltMode.BLOCKED, "belt BLOCKED, was " + mode(h, FRONT));
                    h.setBlock(lever, Blocks.REDSTONE_BLOCK);
                    emptyQueue(h, sluice);
                })
                .thenExecuteAfter(40, () -> {
                    check(h, be(h, FRONT).clumpCount() == 1, "stopped belt kept its clump");
                    check(h, sluice.queued() == 0, "nothing reached the sluice");
                    h.setBlock(lever, Blocks.AIR);
                })
                .thenExecuteAfter(40, () -> {
                    check(h, be(h, FRONT).isEmpty(), "switched back on, the clump moved");
                    check(h, sluice.queued() == 1, "sluice got it, " + sluice.queued());
                })
                .thenSucceed();
    }

    /** The three graphics modes: draw ranges grow from Potato to Cinematic, labels stay the same. */
    @GameTest(template = "empty")
    public static void graphicsModeNumbers(GameTestHelper h) {
        GraphicsConfig.Mode p = GraphicsConfig.Mode.POTATO, n = GraphicsConfig.Mode.NORMAL, c = GraphicsConfig.Mode.CINEMATIC;
        check(h, p.itemRange < n.itemRange && n.itemRange < c.itemRange, "item range grows");
        check(h, p.detailRange <= n.detailRange && n.detailRange < c.detailRange, "detail range grows");
        check(h, p.particleChance < n.particleChance && n.particleChance == 1.0, "Potato thins particles, Normal keeps all");
        check(h, GraphicsConfig.mode() == n, "Normal is the default, was " + GraphicsConfig.mode());
        h.succeed();
    }
}
