package com.holeydigsite.devtest;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.belt.ClumpBeltBlock;
import com.holeydigsite.belt.ClumpBeltBlockEntity;
import com.holeydigsite.belt.FilterBeltBlock;
import com.holeydigsite.economy.Selling;
import com.holeydigsite.machine.*;
import com.holeydigsite.power.WaterIntakeBlock;
import com.holeydigsite.power.WaterNetworks;
import com.holeydigsite.registry.ModBlocks;
import com.holeydigsite.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Rolling Mill and Press: plates, nails and bolts.
 */
@SuppressWarnings("removal")
@GameTestHolder(HoleyDigsite.MODID)
@PrefixGameTestTemplate(false)
public class Phase37Tests {

    private static void check(GameTestHelper h, boolean cond, String msg) {
        if (!cond) h.fail(msg);
    }

    private static void clear(GameTestHelper h) {
        for (int x = 0; x < 26; x++) {
            for (int y = 1; y <= 4; y++) {
                for (int z = 0; z < 5; z++) {
                    h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
            for (int z = 0; z < 5; z++) {
                h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
    }

    private static void syncWater(GameTestHelper h, BlockPos... rel) {
        Set<BlockPos> abs = new HashSet<>();
        for (BlockPos r : rel) abs.add(h.absolutePos(r));
        WaterNetworks.recompute(h.getLevel(), abs);
    }

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        return p;
    }

    private static InteractionResult click(GameTestHelper h, ServerPlayer p, BlockPos rel, ItemStack held) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos abs = h.absolutePos(rel);
        return p.gameMode.useItemOn(p, h.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs).add(0, 0.5, 0), Direction.UP, abs, false));
    }

    private static RollingMillBlockEntity millAt(GameTestHelper h, int x, int z) {
        BlockPos intake = new BlockPos(x, 0, z);
        BlockPos pos = new BlockPos(x, 1, z);
        h.setBlock(intake, ModBlocks.WATER_INTAKE.get().defaultBlockState().setValue(WaterIntakeBlock.WATERLOGGED, true));
        h.setBlock(pos, ModBlocks.ROLLING_MILL.get().defaultBlockState().setValue(WaterProcessingBlock.FACING, Direction.NORTH));
        syncWater(h, intake, pos);
        return (RollingMillBlockEntity) h.getBlockEntity(pos);
    }

    private static PressBlockEntity pressAt(GameTestHelper h, int x, int z, PressBlock.Mode mode) {
        BlockPos intake = new BlockPos(x, 0, z);
        BlockPos pos = new BlockPos(x, 1, z);
        h.setBlock(intake, ModBlocks.WATER_INTAKE.get().defaultBlockState().setValue(WaterIntakeBlock.WATERLOGGED, true));
        h.setBlock(pos, ModBlocks.PRESS.get().defaultBlockState()
                .setValue(WaterProcessingBlock.FACING, Direction.NORTH).setValue(PressBlock.MODE, mode));
        syncWater(h, intake, pos);
        return (PressBlockEntity) h.getBlockEntity(pos);
    }

    private static void placeBelt(GameTestHelper h, BlockPos pos, Direction facing) {
        h.setBlock(pos, ModBlocks.CLUMP_BELT.get().defaultBlockState().setValue(ClumpBeltBlock.FACING, facing));
        TestWater.underBelt(h, pos);
    }

    private static int countInventory(ServerPlayer p, Item item) {
        int count = 0;
        for (ItemStack s : p.getInventory().items) {
            if (s.is(item)) count += s.getCount();
        }
        return count;
    }

    private static int countBelt(GameTestHelper h, BlockPos pos, Item item) {
        int count = 0;
        if (h.getBlockEntity(pos) instanceof ClumpBeltBlockEntity belt) {
            for (ItemStack s : belt.items()) {
                if (s.is(item)) count += s.getCount();
            }
        }
        return count;
    }

    private static Item[][] plates() {
        return new Item[][]{
                {ModItems.FOLKIRON_INGOT.get(), ModItems.FOLKIRON_PLATE.get()},
                {ModItems.GOLDCHRO_INGOT.get(), ModItems.GOLDCHRO_PLATE.get()},
                {ModItems.SILVANE_INGOT.get(), ModItems.SILVANE_PLATE.get()},
                {ModItems.ORCHREMIA_INGOT.get(), ModItems.ORCHREMIA_PLATE.get()}};
    }

    @GameTest(template = "empty_long")
    public static void recipesExistForEveryPart(GameTestHelper h) {
        for (Item[] pair : plates()) {
            var r = MachineRecipeManager.find(RollingMillBlock.ID, "", new ItemStack(pair[0]));
            check(h, r.isPresent(), "plate recipe for " + pair[0]);
            check(h, r.get().result().is(pair[1]) && r.get().result().getCount() == 1, "one plate per ingot for " + pair[0]);
        }
        var nails = MachineRecipeManager.find(PressBlock.ID, "nails", new ItemStack(ModItems.FOLKIRON_INGOT.get()));
        var bolts = MachineRecipeManager.find(PressBlock.ID, "bolts", new ItemStack(ModItems.FOLKIRON_INGOT.get()));
        check(h, nails.isPresent() && nails.get().result().is(ModItems.FOLKIRON_NAIL.get()) && nails.get().result().getCount() == 8, "8 nails per ingot");
        check(h, bolts.isPresent() && bolts.get().result().is(ModItems.FOLKIRON_BOLT.get()) && bolts.get().result().getCount() == 4, "4 bolts per ingot");
        check(h, MachineRecipeManager.find(PressBlock.ID, "", new ItemStack(ModItems.GOLDCHRO_INGOT.get())).isEmpty(), "press takes only Folkiron");
        check(h, MachineRecipeManager.find(RollingMillBlock.ID, "", new ItemStack(Blocks.STONE)).isEmpty(), "mill does not take stone");
        h.succeed();
    }

    @GameTest(template = "empty_long", timeoutTicks = 200)
    public static void eachPlateAndPressRecipeWorksByBelt(GameTestHelper h) {
        clear(h);
        Item[][] all = plates();
        for (int i = 0; i < all.length; i++) {
            int x = 2 + i * 4;
            placeBelt(h, new BlockPos(x, 1, 3), Direction.NORTH);
            RollingMillBlockEntity mill = millAt(h, x, 2);
            check(h, mill != null && mill.isWaterPowered(), "mill powered at x=" + x);
            placeBelt(h, new BlockPos(x, 1, 1), Direction.NORTH);
            ((ClumpBeltBlockEntity) h.getBlockEntity(new BlockPos(x, 1, 3))).insertByPlayer(new ItemStack(all[i][0]), 1);
        }

        // Press in NAILS mode at x=18, Press in BOLTS mode at x=22
        int[] pressXs = {18, 22};
        PressBlock.Mode[] modes = {PressBlock.Mode.NAILS, PressBlock.Mode.BOLTS};
        for (int i = 0; i < 2; i++) {
            int x = pressXs[i];
            placeBelt(h, new BlockPos(x, 1, 3), Direction.NORTH);
            PressBlockEntity press = pressAt(h, x, 2, modes[i]);
            check(h, press != null && press.isWaterPowered(), "press powered at x=" + x);
            placeBelt(h, new BlockPos(x, 1, 1), Direction.NORTH);
            placeBelt(h, new BlockPos(x, 1, 0), Direction.NORTH);
            ((ClumpBeltBlockEntity) h.getBlockEntity(new BlockPos(x, 1, 3))).insertByPlayer(new ItemStack(ModItems.FOLKIRON_INGOT.get()), 1);
        }

        h.runAfterDelay(150, () -> {
            for (int i = 0; i < all.length; i++) {
                int x = 2 + i * 4;
                int got = countBelt(h, new BlockPos(x, 1, 1), all[i][1]);
                check(h, got == 1, "plate " + all[i][1] + " arrived on front belt: " + got);
            }
            int nails = countBelt(h, new BlockPos(18, 1, 1), ModItems.FOLKIRON_NAIL.get())
                    + countBelt(h, new BlockPos(18, 1, 0), ModItems.FOLKIRON_NAIL.get())
                    + ((PressBlockEntity) h.getBlockEntity(new BlockPos(18, 1, 2))).totalBufferedItems();
            check(h, nails == 8, "8 nails produced by belt: " + nails);
            int bolts = countBelt(h, new BlockPos(22, 1, 1), ModItems.FOLKIRON_BOLT.get())
                    + countBelt(h, new BlockPos(22, 1, 0), ModItems.FOLKIRON_BOLT.get())
                    + ((PressBlockEntity) h.getBlockEntity(new BlockPos(22, 1, 2))).totalBufferedItems();
            check(h, bolts == 4, "4 bolts produced by belt: " + bolts);
            h.succeed();
        });
    }

    @GameTest(template = "empty_long", timeoutTicks = 300)
    public static void eachRecipeWorksByHand(GameTestHelper h) {
        clear(h);
        ServerPlayer p = player(h);
        Item[][] all = plates();
        for (int i = 0; i < all.length; i++) {
            int x = 2 + i * 4;
            RollingMillBlockEntity mill = millAt(h, x, 2);
            check(h, mill != null && mill.isWaterPowered(), "mill powered");
            ItemStack held = new ItemStack(all[i][0], 1);
            InteractionResult res = click(h, p, new BlockPos(x, 1, 2), held);
            check(h, res.consumesAction() && held.isEmpty(), "mill took ingot by hand: " + all[i][0]);
        }

        PressBlockEntity press = pressAt(h, 20, 2, PressBlock.Mode.NAILS);
        check(h, press != null && press.isWaterPowered(), "press powered");
        ItemStack nailIngot = new ItemStack(ModItems.FOLKIRON_INGOT.get(), 1);
        InteractionResult pressRes = click(h, p, new BlockPos(20, 1, 2), nailIngot);
        check(h, pressRes.consumesAction() && nailIngot.isEmpty(), "press took ingot by hand in nails mode");

        h.runAtTickTime(115, () -> {
            p.setShiftKeyDown(false);
            for (int i = 0; i < all.length; i++) {
                int x = 2 + i * 4;
                click(h, p, new BlockPos(x, 1, 2), ItemStack.EMPTY);
                check(h, countInventory(p, all[i][1]) == 1, "player took plate " + all[i][1]);
            }
            click(h, p, new BlockPos(20, 1, 2), ItemStack.EMPTY);
            check(h, countInventory(p, ModItems.FOLKIRON_NAIL.get()) == 8, "player took 8 nails");

            p.setShiftKeyDown(true);
            InteractionResult switchRes = click(h, p, new BlockPos(20, 1, 2), ItemStack.EMPTY);
            check(h, switchRes.consumesAction() && "bolts".equals(press.mode()), "switched press to bolts mode");
            p.setShiftKeyDown(false);
            ItemStack boltIngot = new ItemStack(ModItems.FOLKIRON_INGOT.get(), 1);
            InteractionResult boltRes = click(h, p, new BlockPos(20, 1, 2), boltIngot);
            check(h, boltRes.consumesAction() && boltIngot.isEmpty(), "press took ingot by hand in bolts mode");

            h.runAtTickTime(230, () -> {
                p.setShiftKeyDown(false);
                click(h, p, new BlockPos(20, 1, 2), ItemStack.EMPTY);
                check(h, countInventory(p, ModItems.FOLKIRON_BOLT.get()) == 4, "player took 4 bolts");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty_long")
    public static void pressModeSwitchAndHandTakeRules(GameTestHelper h) {
        clear(h);
        BlockPos pos = new BlockPos(10, 1, 2);
        PressBlockEntity press = pressAt(h, 10, 2, PressBlock.Mode.NAILS);
        press.outputBuffer().add(new ItemStack(ModItems.FOLKIRON_NAIL.get(), 4));

        ServerPlayer p = player(h);
        p.setShiftKeyDown(false);
        InteractionResult takeRes = click(h, p, pos, ItemStack.EMPTY);
        check(h, takeRes.consumesAction(), "empty hand takes buffer");
        check(h, countInventory(p, ModItems.FOLKIRON_NAIL.get()) == 4, "player got 4 nails");
        check(h, press.outputBuffer().isEmpty(), "buffer emptied");
        check(h, h.getBlockState(pos).getValue(PressBlock.MODE) == PressBlock.Mode.NAILS, "regular empty hand does not switch mode");

        InteractionResult noopRes = click(h, p, pos, ItemStack.EMPTY);
        check(h, noopRes == InteractionResult.PASS, "empty hand on empty buffer passes");
        check(h, h.getBlockState(pos).getValue(PressBlock.MODE) == PressBlock.Mode.NAILS, "mode still nails");

        p.setShiftKeyDown(true);
        InteractionResult toggle1 = click(h, p, pos, ItemStack.EMPTY);
        check(h, toggle1.consumesAction() && h.getBlockState(pos).getValue(PressBlock.MODE) == PressBlock.Mode.BOLTS, "sneak toggles to bolts");
        check(h, "bolts".equals(press.mode()), "BE reports bolts mode");

        press.outputBuffer().add(new ItemStack(ModItems.FOLKIRON_BOLT.get(), 2));
        InteractionResult toggle2 = click(h, p, pos, ItemStack.EMPTY);
        check(h, toggle2.consumesAction() && h.getBlockState(pos).getValue(PressBlock.MODE) == PressBlock.Mode.NAILS, "sneak toggles with full buffer");
        check(h, press.outputBuffer().size() == 1, "buffer kept bolts after mode toggle");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void machinesNeedWater(GameTestHelper h) {
        clear(h);
        BlockPos rm = new BlockPos(4, 1, 2), pr = new BlockPos(8, 1, 2);
        h.setBlock(rm, ModBlocks.ROLLING_MILL.get().defaultBlockState());
        h.setBlock(pr, ModBlocks.PRESS.get().defaultBlockState());
        ServerPlayer p = player(h);
        for (BlockPos pos : List.of(rm, pr)) {
            WaterProcessingBlockEntity be = (WaterProcessingBlockEntity) h.getBlockEntity(pos);
            check(h, !be.isWaterPowered(), "no water at " + pos);
            check(h, !be.canAcceptInput(new ItemStack(ModItems.FOLKIRON_INGOT.get())), "unpowered machine takes nothing at " + pos);
            ItemStack held = new ItemStack(ModItems.FOLKIRON_INGOT.get(), 2);
            InteractionResult res = click(h, p, pos, held);
            check(h, res.consumesAction() && held.getCount() == 2, "unpowered hand click consumes action without taking ingot at " + pos);
            check(h, be.inputBuffer().isEmpty(), "input buffer stayed empty at " + pos);
            check(h, !h.getBlockState(pos).getValue(WaterProcessingBlock.WORKING), "unpowered machine does not work at " + pos);
        }
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void fullBufferBlocksInput(GameTestHelper h) {
        clear(h);
        RollingMillBlockEntity mill = millAt(h, 4, 2);
        PressBlockEntity press = pressAt(h, 10, 2, PressBlock.Mode.NAILS);
        mill.outputBuffer().add(new ItemStack(ModItems.FOLKIRON_PLATE.get(), 8));
        press.outputBuffer().add(new ItemStack(ModItems.FOLKIRON_NAIL.get(), 8));

        ServerPlayer p = player(h);
        for (BlockPos pos : List.of(new BlockPos(4, 1, 2), new BlockPos(10, 1, 2))) {
            WaterProcessingBlockEntity be = (WaterProcessingBlockEntity) h.getBlockEntity(pos);
            check(h, be.isBufferFull(), "8 items fill buffer at " + pos);
            check(h, !be.canAcceptInput(new ItemStack(ModItems.FOLKIRON_INGOT.get())), "full buffer blocks input at " + pos);
            WaterProcessingBlock block = (WaterProcessingBlock) h.getBlockState(pos).getBlock();
            check(h, !block.canAcceptItem(h.getLevel(), h.absolutePos(pos), h.getBlockState(pos), Direction.SOUTH, new ItemStack(ModItems.FOLKIRON_INGOT.get())),
                    "full buffer blocks belt at " + pos);
            ItemStack held = new ItemStack(ModItems.FOLKIRON_INGOT.get(), 2);
            InteractionResult res = click(h, p, pos, held);
            check(h, res.consumesAction() && held.getCount() == 2, "full buffer blocks hand feed without taking ingot at " + pos);
        }
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void breakingMachinesDropsEverything(GameTestHelper h) {
        clear(h);
        BlockPos rm = new BlockPos(4, 1, 2), pr = new BlockPos(10, 1, 2);
        h.setBlock(rm, ModBlocks.ROLLING_MILL.get().defaultBlockState());
        h.setBlock(pr, ModBlocks.PRESS.get().defaultBlockState());
        RollingMillBlockEntity mill = (RollingMillBlockEntity) h.getBlockEntity(rm);
        PressBlockEntity press = (PressBlockEntity) h.getBlockEntity(pr);
        mill.inputBuffer().add(new ItemStack(ModItems.FOLKIRON_INGOT.get(), 2));
        mill.outputBuffer().add(new ItemStack(ModItems.FOLKIRON_PLATE.get(), 3));
        press.inputBuffer().add(new ItemStack(ModItems.FOLKIRON_INGOT.get(), 1));
        press.outputBuffer().add(new ItemStack(ModItems.FOLKIRON_NAIL.get(), 5));
        press.outputBuffer().add(new ItemStack(ModItems.FOLKIRON_BOLT.get(), 2));
        h.getLevel().destroyBlock(h.absolutePos(rm), true);
        h.getLevel().destroyBlock(h.absolutePos(pr), true);
        int ingots = 0, plates = 0, nails = 0, bolts = 0, machines = 0;
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(new BlockPos(0, 0, 0))).inflate(30))) {
            ItemStack s = e.getItem();
            if (s.is(ModItems.FOLKIRON_INGOT.get())) ingots += s.getCount();
            if (s.is(ModItems.FOLKIRON_PLATE.get())) plates += s.getCount();
            if (s.is(ModItems.FOLKIRON_NAIL.get())) nails += s.getCount();
            if (s.is(ModItems.FOLKIRON_BOLT.get())) bolts += s.getCount();
            if (s.is(ModItems.ROLLING_MILL.get()) || s.is(ModItems.PRESS.get())) machines++;
        }
        check(h, ingots == 3 && plates == 3 && nails == 5 && bolts == 2,
                "contents dropped: " + ingots + "/" + plates + "/" + nails + "/" + bolts);
        check(h, machines == 2, "both machines drop themselves: " + machines);
        h.succeed();
    }

    @GameTest(template = "empty_long", timeoutTicks = 120)
    public static void beltsFiltersSplittersAndChutesCarryParts(GameTestHelper h) {
        clear(h);
        // Filter Belt line along x=2..5, z=2 (facing EAST), side exit SOUTH to (4,1,3)
        placeBelt(h, new BlockPos(2, 1, 2), Direction.EAST);
        h.setBlock(new BlockPos(3, 1, 2), ModBlocks.FILTER_BELT.get().defaultBlockState()
                .setValue(ClumpBeltBlock.FACING, Direction.EAST).setValue(FilterBeltBlock.OUT_RIGHT, true));
        TestWater.underBelt(h, new BlockPos(3, 1, 2));
        placeBelt(h, new BlockPos(4, 1, 2), Direction.EAST);
        placeBelt(h, new BlockPos(3, 1, 3), Direction.SOUTH);

        ClumpBeltBlockEntity filterBe = (ClumpBeltBlockEntity) h.getBlockEntity(new BlockPos(3, 1, 2));
        filterBe.setFilter(new ItemStack(ModItems.FOLKIRON_PLATE.get()));
        ClumpBeltBlockEntity filterIn = (ClumpBeltBlockEntity) h.getBlockEntity(new BlockPos(2, 1, 2));
        filterIn.insertByPlayer(new ItemStack(ModItems.FOLKIRON_PLATE.get()), 1);
        filterIn.insertByPlayer(new ItemStack(ModItems.FOLKIRON_NAIL.get()), 1);

        // Belt Splitter line at x=10, z=2 (facing EAST), outputs at (11,1,2), (10,1,1), (10,1,3)
        placeBelt(h, new BlockPos(9, 1, 2), Direction.EAST);
        h.setBlock(new BlockPos(10, 1, 2), ModBlocks.BELT_SPLITTER.get().defaultBlockState()
                .setValue(ClumpBeltBlock.FACING, Direction.EAST));
        TestWater.underBelt(h, new BlockPos(10, 1, 2));
        placeBelt(h, new BlockPos(11, 1, 2), Direction.EAST);
        placeBelt(h, new BlockPos(10, 1, 1), Direction.NORTH);
        placeBelt(h, new BlockPos(10, 1, 3), Direction.SOUTH);
        ClumpBeltBlockEntity splitIn = (ClumpBeltBlockEntity) h.getBlockEntity(new BlockPos(9, 1, 2));
        splitIn.insertByPlayer(new ItemStack(ModItems.FOLKIRON_BOLT.get(), 3), 3);

        // Drop Chutes above belts for plate, nail, bolt at x=15, 18, 21
        ServerPlayer p = player(h);
        int col = 15;
        for (Item part : List.of(ModItems.FOLKIRON_PLATE.get(), ModItems.FOLKIRON_NAIL.get(), ModItems.FOLKIRON_BOLT.get())) {
            BlockPos belt = new BlockPos(col, 1, 2), chute = new BlockPos(col, 2, 2);
            placeBelt(h, belt, Direction.NORTH);
            h.setBlock(chute, ModBlocks.DROP_CHUTE.get().defaultBlockState());
            check(h, ClumpBeltBlock.playerInsertable(new ItemStack(part)), part + " goes onto a belt by hand");
            ItemStack held = new ItemStack(part, 2);
            click(h, p, chute, held);
            check(h, held.getCount() == 1, part + " goes into the drop chute");
            col += 3;
        }

        h.runAfterDelay(80, () -> {
            check(h, countBelt(h, new BlockPos(3, 1, 3), ModItems.FOLKIRON_PLATE.get()) == 1, "filter routed plate to side belt");
            check(h, countBelt(h, new BlockPos(4, 1, 2), ModItems.FOLKIRON_NAIL.get()) == 1, "filter passed nail straight");
            int splitBolts = countBelt(h, new BlockPos(11, 1, 2), ModItems.FOLKIRON_BOLT.get())
                    + countBelt(h, new BlockPos(10, 1, 1), ModItems.FOLKIRON_BOLT.get())
                    + countBelt(h, new BlockPos(10, 1, 3), ModItems.FOLKIRON_BOLT.get());
            check(h, splitBolts == 3, "splitter distributed all 3 bolts: " + splitBolts);
            check(h, countBelt(h, new BlockPos(15, 1, 2), ModItems.FOLKIRON_PLATE.get()) == 1, "chute dropped plate onto belt");
            check(h, countBelt(h, new BlockPos(18, 1, 2), ModItems.FOLKIRON_NAIL.get()) == 1, "chute dropped nail onto belt");
            check(h, countBelt(h, new BlockPos(21, 1, 2), ModItems.FOLKIRON_BOLT.get()) == 1, "chute dropped bolt onto belt");
            h.succeed();
        });
    }

    @GameTest(template = "empty_long")
    public static void partsSellForMoreThanTheirIngots(GameTestHelper h) {
        var reg = h.getLevel().registryAccess();
        long[][] expect = {{70, 62}, {224, 200}, {504, 450}, {119, 106}};
        Item[][] all = plates();
        for (int i = 0; i < all.length; i++) {
            long plate = Selling.unitValue(new ItemStack(all[i][1]), reg);
            long ingot = Selling.unitValue(new ItemStack(all[i][0]), reg);
            check(h, plate == expect[i][0], all[i][1] + " sells for " + plate);
            check(h, ingot == expect[i][1], all[i][0] + " sells for " + ingot);
            check(h, plate > ingot && plate <= ingot * 1.2, all[i][1] + " is a little above its ingot");
        }
        long nail = Selling.unitValue(new ItemStack(ModItems.FOLKIRON_NAIL.get()), reg);
        long bolt = Selling.unitValue(new ItemStack(ModItems.FOLKIRON_BOLT.get()), reg);
        check(h, nail == 9 && bolt == 17, "nail " + nail + ", bolt " + bolt);
        check(h, 8 * nail > 62 && 8 * nail <= 62 * 1.2, "nails from an ingot are a little above it");
        check(h, 4 * bolt > 62 && 4 * bolt <= 62 * 1.2, "bolts from an ingot are a little above it");
        h.succeed();
    }
}
