package com.holeydigsite.devtest;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.belt.ClumpBeltBlock;
import com.holeydigsite.belt.ClumpBeltBlockEntity;
import com.holeydigsite.machine.*;
import com.holeydigsite.power.WaterIntakeBlock;
import com.holeydigsite.power.WaterNetworks;
import com.holeydigsite.registry.ModBlocks;
import com.holeydigsite.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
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
 * Assembler: the decor blocks built from parts, set recipes and the machine around them.
 */
@SuppressWarnings("removal")
@GameTestHolder(HoleyDigsite.MODID)
@PrefixGameTestTemplate(false)
public class AssemblerTests {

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

    private static AssemblerBlockEntity assemblerAt(GameTestHelper h, int x, int z, AssemblerBlock.Mode mode, boolean water) {
        BlockPos intake = new BlockPos(x, 0, z);
        BlockPos pos = new BlockPos(x, 1, z);
        if (water) {
            h.setBlock(intake, ModBlocks.WATER_INTAKE.get().defaultBlockState().setValue(WaterIntakeBlock.WATERLOGGED, true));
        }
        h.setBlock(pos, ModBlocks.ASSEMBLER.get().defaultBlockState()
                .setValue(WaterProcessingBlock.FACING, Direction.NORTH).setValue(AssemblerBlock.MODE, mode));
        if (water) {
            Set<BlockPos> abs = new HashSet<>();
            abs.add(h.absolutePos(intake));
            abs.add(h.absolutePos(pos));
            WaterNetworks.recompute(h.getLevel(), abs);
        }
        return (AssemblerBlockEntity) h.getBlockEntity(pos);
    }

    private static void placeBelt(GameTestHelper h, BlockPos pos, Direction facing) {
        h.setBlock(pos, ModBlocks.CLUMP_BELT.get().defaultBlockState().setValue(ClumpBeltBlock.FACING, facing));
        TestWater.underBelt(h, pos);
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

    private static int countInventory(ServerPlayer p, Item item) {
        int count = 0;
        for (ItemStack s : p.getInventory().items) {
            if (s.is(item)) count += s.getCount();
        }
        return count;
    }

    private static int buffered(AssemblerBlockEntity be, Item item) {
        int n = 0;
        for (ItemStack s : be.outputBuffer()) {
            if (s.is(item)) n += s.getCount();
        }
        return n;
    }

    private static final AssemblerBlock.Mode[] MODES = AssemblerBlock.Mode.values();

    private static Item resultOf(AssemblerBlock.Mode m) {
        return switch (m) {
            case RIVETED_PLATE -> ModItems.RIVETED_PLATE.get();
            case RIVETED_PLATE_SLAB -> ModItems.RIVETED_PLATE_SLAB.get();
            case BOLTED_BEAM -> ModItems.BOLTED_BEAM.get();
            case STUDDED_CRATE -> ModItems.STUDDED_CRATE.get();
        };
    }

    private static int countOf(AssemblerBlock.Mode m) {
        return switch (m) {
            case RIVETED_PLATE -> 4;
            case RIVETED_PLATE_SLAB -> 6;
            case BOLTED_BEAM -> 2;
            case STUDDED_CRATE -> 1;
        };
    }

    /** One full set of parts for the mode. */
    private static ItemStack[] parts(AssemblerBlock.Mode m) {
        return switch (m) {
            case RIVETED_PLATE -> new ItemStack[]{new ItemStack(ModItems.FOLKIRON_PLATE.get(), 4)};
            case RIVETED_PLATE_SLAB -> new ItemStack[]{new ItemStack(ModItems.RIVETED_PLATE.get(), 3)};
            case BOLTED_BEAM -> new ItemStack[]{new ItemStack(ModItems.FOLKIRON_BOLT.get(), 2), new ItemStack(ModItems.FOLKIRON_PLATE.get(), 1)};
            case STUDDED_CRATE -> new ItemStack[]{new ItemStack(Items.OAK_PLANKS, 4), new ItemStack(ModItems.FOLKIRON_NAIL.get(), 4),
                    new ItemStack(ModItems.FOLKIRON_PLATE.get(), 1)};
        };
    }

    @GameTest(template = "empty_long")
    public static void setRecipesHaveTheOldAmounts(GameTestHelper h) {
        for (AssemblerBlock.Mode m : MODES) {
            var r = MachineRecipeManager.findSet(AssemblerBlock.ID, m.getSerializedName());
            check(h, r.isPresent(), "set recipe for " + m);
            check(h, r.get().result().is(resultOf(m)) && r.get().result().getCount() == countOf(m), "result of " + m);
            ItemStack[] want = parts(m);
            check(h, r.get().ingredients().size() == want.length, "ingredient count of " + m);
            for (int i = 0; i < want.length; i++) {
                var ing = r.get().ingredients().get(i);
                check(h, ing.matches(want[i]) && ing.count() == want[i].getCount(), "ingredient " + i + " of " + m);
            }
        }
        check(h, MachineRecipeManager.findSet(PressBlock.ID, "nails").isEmpty(), "old recipes are not sets");
        check(h, MachineRecipeManager.find(PressBlock.ID, "nails", new ItemStack(ModItems.FOLKIRON_INGOT.get())).isPresent(), "press recipe still loads");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void craftingTableRecipesAreGone(GameTestHelper h) {
        for (String id : List.of("riveted_plate", "riveted_plate_slab", "bolted_beam", "studded_crate")) {
            for (var r : h.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
                check(h, !r.id().equals(ResourceLocation.fromNamespaceAndPath(HoleyDigsite.MODID, id)), "crafting recipe still there: " + id);
                check(h, !r.value().getResultItem(h.getLevel().registryAccess()).is(resultOf(AssemblerBlock.Mode.valueOf(id.toUpperCase()))),
                        "something still crafts " + id);
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty_long", timeoutTicks = 500)
    public static void eachModeWorksByBelt(GameTestHelper h) {
        clear(h);
        for (int i = 0; i < MODES.length; i++) {
            int x = 2 + i * 5;
            AssemblerBlockEntity be = assemblerAt(h, x, 2, MODES[i], true);
            check(h, be != null && be.isWaterPowered(), "powered at x=" + x);
            placeBelt(h, new BlockPos(x, 1, 4), Direction.NORTH);
            placeBelt(h, new BlockPos(x, 1, 3), Direction.NORTH);
            placeBelt(h, new BlockPos(x, 1, 1), Direction.NORTH);
            placeBelt(h, new BlockPos(x, 1, 0), Direction.NORTH);
            // a belt block holds four items, so a third part goes on once the first two have moved on
            ItemStack[] set = parts(MODES[i]);
            for (int j = 0; j < set.length; j++) {
                ClumpBeltBlockEntity in = (ClumpBeltBlockEntity) h.getBlockEntity(new BlockPos(x, 1, j % 2 == 0 ? 4 : 3));
                ItemStack part = set[j];
                if (j < 2) {
                    in.insertByPlayer(part, part.getCount());
                } else {
                    h.runAfterDelay(60, () -> in.insertByPlayer(part, part.getCount()));
                }
            }
        }
        h.runAfterDelay(400, () -> {
            for (int i = 0; i < MODES.length; i++) {
                int x = 2 + i * 5;
                Item out = resultOf(MODES[i]);
                int got = countBelt(h, new BlockPos(x, 1, 1), out) + countBelt(h, new BlockPos(x, 1, 0), out)
                        + buffered((AssemblerBlockEntity) h.getBlockEntity(new BlockPos(x, 1, 2)), out);
                check(h, got == countOf(MODES[i]), MODES[i] + " made " + got + " instead of " + countOf(MODES[i]));
            }
            h.succeed();
        });
    }

    @GameTest(template = "empty_long", timeoutTicks = 600)
    public static void eachModeWorksByHand(GameTestHelper h) {
        clear(h);
        ServerPlayer p = player(h);
        for (int i = 0; i < MODES.length; i++) {
            int x = 2 + i * 5;
            assemblerAt(h, x, 2, MODES[i], true);
            for (ItemStack part : parts(MODES[i])) {
                ItemStack held = part.copy();
                InteractionResult res = click(h, p, new BlockPos(x, 1, 2), held);
                check(h, res.consumesAction() && held.isEmpty(), MODES[i] + " took " + part + " by hand");
            }
        }
        h.runAtTickTime(300, () -> {
            p.setShiftKeyDown(false);
            for (int i = 0; i < MODES.length; i++) {
                int x = 2 + i * 5;
                click(h, p, new BlockPos(x, 1, 2), ItemStack.EMPTY);
                check(h, countInventory(p, resultOf(MODES[i])) == countOf(MODES[i]),
                        MODES[i] + " gave " + countInventory(p, resultOf(MODES[i])) + " to the hand");
            }
            h.succeed();
        });
    }

    @GameTest(template = "empty_long", timeoutTicks = 200)
    public static void handTakeGivesTheWholeResult(GameTestHelper h) {
        clear(h);
        ServerPlayer p = player(h);
        assemblerAt(h, 4, 2, AssemblerBlock.Mode.BOLTED_BEAM, true);
        AssemblerBlockEntity be = (AssemblerBlockEntity) h.getBlockEntity(new BlockPos(4, 1, 2));
        click(h, p, new BlockPos(4, 1, 2), new ItemStack(ModItems.FOLKIRON_BOLT.get(), 2));
        click(h, p, new BlockPos(4, 1, 2), new ItemStack(ModItems.FOLKIRON_PLATE.get(), 1));
        check(h, be.totalInputItems() == 0 || h.getBlockState(new BlockPos(4, 1, 2)).getValue(WaterProcessingBlock.WORKING), "parts taken");
        h.runAtTickTime(120, () -> {
            p.setShiftKeyDown(false);
            click(h, p, new BlockPos(4, 1, 2), ItemStack.EMPTY);
            check(h, countInventory(p, ModItems.BOLTED_BEAM.get()) == 2, "hand got 2 Bolted Beams: " + countInventory(p, ModItems.BOLTED_BEAM.get()));
            h.succeed();
        });
    }

    @GameTest(template = "empty_long")
    public static void sneakCyclesThroughTheFourModes(GameTestHelper h) {
        clear(h);
        BlockPos pos = new BlockPos(6, 1, 2);
        AssemblerBlockEntity be = assemblerAt(h, 6, 2, AssemblerBlock.Mode.RIVETED_PLATE, true);
        ServerPlayer p = player(h);
        p.setShiftKeyDown(true);
        for (int i = 1; i <= 4; i++) {
            InteractionResult res = click(h, p, pos, ItemStack.EMPTY);
            AssemblerBlock.Mode expect = MODES[i % 4];
            check(h, res.consumesAction() && h.getBlockState(pos).getValue(AssemblerBlock.MODE) == expect, "step " + i + " goes to " + expect);
            check(h, be.mode().equals(expect.getSerializedName()), "entity reports " + expect);
            check(h, be.modeMessageKey().equals(expect.messageKey()), "label follows " + expect);
        }
        p.setShiftKeyDown(false);
        check(h, click(h, p, pos, ItemStack.EMPTY) == InteractionResult.PASS, "plain empty hand on an empty machine does nothing");
        check(h, h.getBlockState(pos).getValue(AssemblerBlock.MODE) == AssemblerBlock.Mode.RIVETED_PLATE, "plain click does not switch");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void wrongItemsAreRefused(GameTestHelper h) {
        clear(h);
        ServerPlayer p = player(h);
        AssemblerBlockEntity be = assemblerAt(h, 4, 2, AssemblerBlock.Mode.RIVETED_PLATE, true);
        BlockPos pos = new BlockPos(4, 1, 2);
        check(h, be.canAcceptInput(new ItemStack(ModItems.FOLKIRON_PLATE.get())), "plate wanted in plate mode");
        check(h, !be.canAcceptInput(new ItemStack(ModItems.FOLKIRON_NAIL.get())), "nail refused in plate mode");
        check(h, !be.canAcceptInput(new ItemStack(Items.OAK_PLANKS)), "planks refused in plate mode");
        check(h, !be.canAcceptInput(new ItemStack(Items.STONE)), "stone refused");
        ItemStack nails = new ItemStack(ModItems.FOLKIRON_NAIL.get(), 3);
        click(h, p, pos, nails);
        check(h, nails.getCount() == 3 && be.inputBuffer().isEmpty(), "nails stay in the hand in plate mode");
        WaterProcessingBlock block = (WaterProcessingBlock) h.getBlockState(pos).getBlock();
        check(h, !block.canAcceptItem(h.getLevel(), h.absolutePos(pos), h.getBlockState(pos), Direction.SOUTH, new ItemStack(ModItems.FOLKIRON_BOLT.get())),
                "belt cannot push a bolt in");

        h.setBlock(pos, h.getBlockState(pos).setValue(AssemblerBlock.MODE, AssemblerBlock.Mode.STUDDED_CRATE));
        check(h, be.canAcceptInput(new ItemStack(ModItems.FOLKIRON_NAIL.get())), "nail wanted in crate mode");
        check(h, be.canAcceptInput(new ItemStack(Items.SPRUCE_PLANKS)), "any planks wanted in crate mode");
        check(h, !be.canAcceptInput(new ItemStack(ModItems.FOLKIRON_BOLT.get())), "bolt refused in crate mode");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void partialSetsAreKeptUntilComplete(GameTestHelper h) {
        clear(h);
        AssemblerBlockEntity be = assemblerAt(h, 4, 2, AssemblerBlock.Mode.BOLTED_BEAM, true);
        BlockPos pos = new BlockPos(4, 1, 2);
        be.acceptInput(new ItemStack(ModItems.FOLKIRON_BOLT.get(), 2));
        check(h, be.totalInputItems() == 2 && !h.getBlockState(pos).getValue(WaterProcessingBlock.WORKING), "bolts alone wait");
        be.acceptInput(new ItemStack(ModItems.FOLKIRON_BOLT.get(), 1));
        check(h, be.totalInputItems() == 3 && !h.getBlockState(pos).getValue(WaterProcessingBlock.WORKING), "a third bolt does not start it");
        be.acceptInput(new ItemStack(ModItems.FOLKIRON_PLATE.get(), 1));
        check(h, h.getBlockState(pos).getValue(WaterProcessingBlock.WORKING), "the plate completes the set");
        check(h, be.totalInputItems() == 3, "all parts still inside while it works: " + be.totalInputItems());
        int bolts = 0;
        for (ItemStack s : be.inputBuffer()) {
            if (s.is(ModItems.FOLKIRON_BOLT.get())) bolts += s.getCount();
        }
        check(h, bolts == 1, "one spare bolt kept for the next set: " + bolts);
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void stockIsTwoSetsOfEachPart(GameTestHelper h) {
        clear(h);
        AssemblerBlockEntity be = assemblerAt(h, 4, 2, AssemblerBlock.Mode.STUDDED_CRATE, true);
        check(h, be.inputRoom(new ItemStack(Items.OAK_PLANKS)) == 8, "room for 8 planks");
        check(h, be.inputRoom(new ItemStack(ModItems.FOLKIRON_PLATE.get())) == 2, "room for 2 plates");
        check(h, be.inputRoom(new ItemStack(Items.STONE)) == 0, "no room for stone");
        ItemStack planks = new ItemStack(Items.OAK_PLANKS, 20);
        be.acceptInput(planks);
        check(h, planks.getCount() == 12, "only 8 of 20 planks went in: " + planks.getCount());
        check(h, be.inputRoom(new ItemStack(Items.OAK_PLANKS)) == 0, "planks full");
        check(h, !be.canAcceptInput(new ItemStack(Items.BIRCH_PLANKS)), "other planks refused too");
        check(h, be.canAcceptInput(new ItemStack(ModItems.FOLKIRON_NAIL.get())), "nails still wanted");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void machineNeedsWater(GameTestHelper h) {
        clear(h);
        ServerPlayer p = player(h);
        AssemblerBlockEntity be = assemblerAt(h, 4, 2, AssemblerBlock.Mode.RIVETED_PLATE, false);
        check(h, !be.isWaterPowered(), "no water");
        check(h, !be.canAcceptInput(new ItemStack(ModItems.FOLKIRON_PLATE.get())), "takes nothing without water");
        ItemStack held = new ItemStack(ModItems.FOLKIRON_PLATE.get(), 4);
        InteractionResult res = click(h, p, new BlockPos(4, 1, 2), held);
        check(h, res.consumesAction() && held.getCount() == 4 && be.inputBuffer().isEmpty(), "hand feed refused without water");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void fullBufferBlocksInput(GameTestHelper h) {
        clear(h);
        ServerPlayer p = player(h);
        AssemblerBlockEntity be = assemblerAt(h, 4, 2, AssemblerBlock.Mode.RIVETED_PLATE, true);
        be.outputBuffer().add(new ItemStack(ModItems.RIVETED_PLATE.get(), 8));
        BlockPos pos = new BlockPos(4, 1, 2);
        check(h, be.isBufferFull(), "8 items fill the buffer");
        check(h, !be.canAcceptInput(new ItemStack(ModItems.FOLKIRON_PLATE.get())), "full buffer blocks input");
        WaterProcessingBlock block = (WaterProcessingBlock) h.getBlockState(pos).getBlock();
        check(h, !block.canAcceptItem(h.getLevel(), h.absolutePos(pos), h.getBlockState(pos), Direction.SOUTH, new ItemStack(ModItems.FOLKIRON_PLATE.get())),
                "full buffer blocks the belt");
        ItemStack held = new ItemStack(ModItems.FOLKIRON_PLATE.get(), 4);
        InteractionResult res = click(h, p, pos, held);
        check(h, res.consumesAction() && held.getCount() == 4, "full buffer blocks the hand");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void breakingDropsEverything(GameTestHelper h) {
        clear(h);
        BlockPos pos = new BlockPos(4, 1, 2);
        AssemblerBlockEntity be = assemblerAt(h, 4, 2, AssemblerBlock.Mode.BOLTED_BEAM, true);
        be.acceptInput(new ItemStack(ModItems.FOLKIRON_BOLT.get(), 3));
        be.acceptInput(new ItemStack(ModItems.FOLKIRON_PLATE.get(), 1));
        check(h, h.getBlockState(pos).getValue(WaterProcessingBlock.WORKING), "building a set");
        be.outputBuffer().add(new ItemStack(ModItems.BOLTED_BEAM.get(), 3));
        h.getLevel().destroyBlock(h.absolutePos(pos), true);
        int bolts = 0, plates = 0, beams = 0, machines = 0;
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(new BlockPos(0, 0, 0))).inflate(30))) {
            ItemStack s = e.getItem();
            if (s.is(ModItems.FOLKIRON_BOLT.get())) bolts += s.getCount();
            if (s.is(ModItems.FOLKIRON_PLATE.get())) plates += s.getCount();
            if (s.is(ModItems.BOLTED_BEAM.get())) beams += s.getCount();
            if (s.is(ModItems.ASSEMBLER.get())) machines++;
        }
        check(h, bolts == 3 && plates == 1 && beams == 3, "contents dropped: " + bolts + "/" + plates + "/" + beams);
        check(h, machines == 1, "the machine drops itself: " + machines);
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void machineKeepsItsWorkAcrossSave(GameTestHelper h) {
        clear(h);
        AssemblerBlockEntity be = assemblerAt(h, 4, 2, AssemblerBlock.Mode.STUDDED_CRATE, true);
        for (ItemStack part : parts(AssemblerBlock.Mode.STUDDED_CRATE)) be.acceptInput(part);
        be.acceptInput(new ItemStack(ModItems.FOLKIRON_NAIL.get(), 1));
        var tag = be.saveWithoutMetadata(h.getLevel().registryAccess());
        BlockPos abs = h.absolutePos(new BlockPos(4, 1, 2));
        AssemblerBlockEntity fresh = new AssemblerBlockEntity(abs, be.getBlockState());
        fresh.loadWithComponents(tag, h.getLevel().registryAccess());
        fresh.dropContents(h.getLevel(), abs);
        int items = 0;
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(new BlockPos(0, 0, 0))).inflate(30))) {
            ItemStack s = e.getItem();
            if (s.is(Items.OAK_PLANKS) || s.is(ModItems.FOLKIRON_NAIL.get()) || s.is(ModItems.FOLKIRON_PLATE.get())) items += s.getCount();
        }
        check(h, items == 10, "the set in progress and the spare nail survive a save: " + items);
        h.succeed();
    }
}
