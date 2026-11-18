package com.holeydigsite.devtest;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.machine.AssemblerBlock;
import com.holeydigsite.machine.MachineRecipeManager;
import com.holeydigsite.economy.Selling;
import com.holeydigsite.registry.ModBlocks;
import com.holeydigsite.registry.ModItems;
import com.holeydigsite.rush.GoldRush;
import com.holeydigsite.rush.GoldRushConfig;
import com.holeydigsite.util.GraphicsConfig;
import com.holeydigsite.util.LowFpsHint;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Polish phase: sign fit rule, low frame rate tip rule, graphics cycle, decor blocks, rush chat line. */
@GameTestHolder(HoleyDigsite.MODID)
@PrefixGameTestTemplate(false)
public class PolishTests {
    private static void check(GameTestHelper h, boolean cond, String msg) {
        if (!cond) h.fail(msg);
    }

    private static TestYard.StationDef station(List<String> post, List<String> checks) {
        return new TestYard.StationDef(99, "fake", "Fake", post, List.of("x"), checks, List.of(), "fake",
                ResourceLocation.parse("minecraft:stone"), new int[]{0, 0, 0});
    }

    @GameTest(template = "empty_long")
    public static void signFitRuleCatchesLongLines(GameTestHelper h) {
        check(h, TestYard.signProblems(station(List.of("Station 99", "Fake"), List.of("Short check"))).isEmpty(),
                "a short check should fit");
        String tooLong = "This check line is much too long to ever fit on four short sign lines of the yard";
        check(h, !TestYard.signProblems(station(List.of("Station 99"), List.of(tooLong))).isEmpty(),
                "a long check should be reported");
        check(h, !TestYard.signProblems(station(List.of("A post line that is long"), List.of("ok"))).isEmpty(),
                "a long post sign line should be reported");
        check(h, !TestYard.signProblems(station(List.of("1", "2", "3", "4", "5"), List.of("ok"))).isEmpty(),
                "five post sign lines should be reported");
        h.succeed();
    }

    private static final long MS = 1_000_000L;

    /** Runs frames of one length for the given seconds and says whether the tip came due. */
    private static boolean run(LowFpsHint hint, long start, int seconds, long frameMs, int machines) {
        long t = start;
        boolean shown = false;
        for (long end = start + seconds * 1_000_000_000L; t < end; t += frameMs * MS) {
            shown |= hint.frame(t, frameMs * MS, () -> machines);
        }
        return shown;
    }

    @GameTest(template = "empty_long")
    public static void lowFrameRateTipRule(GameTestHelper h) {
        check(h, !run(new LowFpsHint(), 0, 60, 16, 100), "60 fps never shows the tip");
        check(h, !run(new LowFpsHint(), 0, 19, 50, 100), "19 seconds of 20 fps is too short");
        check(h, run(new LowFpsHint(), 0, 22, 50, 100), "22 seconds of 20 fps with 100 machines shows the tip");
        check(h, !run(new LowFpsHint(), 0, 40, 50, 5), "few machines never show the tip");
        LowFpsHint hint = new LowFpsHint();
        check(h, !run(hint, 0, 15, 50, 100), "15 seconds is not enough");
        run(hint, 15_000_000_000L, 3, 10, 100);
        check(h, !run(hint, 18_000_000_000L, 10, 50, 100), "a fast spell restarts the 20 seconds");
        LowFpsHint gap = new LowFpsHint();
        check(h, !run(gap, 0, 15, 50, 100), "gap setup");
        check(h, !gap.frame(16_000_000_000L, 3_000_000_000L, () -> 100), "a long freeze resets the timer");
        check(h, !run(gap, 19_000_000_000L, 10, 50, 100), "after a freeze the 20 seconds start again");
        // the count is only asked for while the frame rate is low
        int[] asked = {0};
        LowFpsHint calm = new LowFpsHint();
        for (long t = 0; t < 30_000_000_000L; t += 16 * MS) calm.frame(t, 16 * MS, () -> asked[0]++);
        check(h, asked[0] == 0, "a healthy frame rate never counts machines");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void graphicsButtonCyclesThroughAllModes(GameTestHelper h) {
        check(h, GraphicsConfig.Mode.POTATO.next() == GraphicsConfig.Mode.NORMAL, "potato to normal");
        check(h, GraphicsConfig.Mode.NORMAL.next() == GraphicsConfig.Mode.CINEMATIC, "normal to cinematic");
        check(h, GraphicsConfig.Mode.CINEMATIC.next() == GraphicsConfig.Mode.POTATO, "cinematic to potato");
        h.succeed();
    }

    private static Block[] decor() {
        return new Block[]{ModBlocks.RIVETED_PLATE.get(), ModBlocks.RIVETED_PLATE_SLAB.get(), ModBlocks.BOLTED_BEAM.get(),
                ModBlocks.STUDDED_CRATE.get()};
    }

    private static RecipeHolder<CraftingRecipe> recipe(GameTestHelper h, String id) {
        for (RecipeHolder<CraftingRecipe> r : h.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (r.id().equals(ResourceLocation.fromNamespaceAndPath(HoleyDigsite.MODID, id))) return r;
        }
        return null;
    }

    @GameTest(template = "empty_long")
    public static void decorIsBuiltByTheAssembler(GameTestHelper h) {
        Object[][] expect = {{"riveted_plate", ModItems.RIVETED_PLATE.get(), 4}, {"riveted_plate_slab", ModItems.RIVETED_PLATE_SLAB.get(), 6},
                {"bolted_beam", ModItems.BOLTED_BEAM.get(), 2}, {"studded_crate", ModItems.STUDDED_CRATE.get(), 1}};
        for (Object[] e : expect) {
            check(h, recipe(h, (String) e[0]) == null, "crafting recipe still there for " + e[0]);
            var r = MachineRecipeManager.findSet(AssemblerBlock.ID, (String) e[0]);
            check(h, r.isPresent(), "no assembler recipe " + e[0]);
            ItemStack out = r.get().result();
            check(h, out.is((Item) e[1]) && out.getCount() == (int) e[2], "wrong result for " + e[0] + ": " + out);
        }
        var plate = MachineRecipeManager.findSet(AssemblerBlock.ID, "riveted_plate").get().ingredients();
        check(h, plate.size() == 1 && plate.get(0).count() == 4 && plate.get(0).matches(new ItemStack(ModItems.FOLKIRON_PLATE.get())),
                "riveted plate uses four folkiron plates");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void decorDropsAndStates(GameTestHelper h) {
        BlockPos pos = new BlockPos(2, 1, 2);
        for (Block b : decor()) {
            h.setBlock(pos, b.defaultBlockState());
            var drops = Block.getDrops(h.getBlockState(pos), h.getLevel(), h.absolutePos(pos), null);
            check(h, drops.size() == 1 && drops.get(0).is(b.asItem()) && drops.get(0).getCount() == 1, b + " drops itself: " + drops);
        }
        BlockState dbl = ModBlocks.RIVETED_PLATE_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE);
        h.setBlock(pos, dbl);
        var drops = Block.getDrops(h.getBlockState(pos), h.getLevel(), h.absolutePos(pos), null);
        check(h, drops.size() == 1 && drops.get(0).getCount() == 2, "double slab drops two: " + drops);
        BlockState beam = ModBlocks.BOLTED_BEAM.get().defaultBlockState();
        check(h, beam.hasProperty(RotatedPillarBlock.AXIS), "beam rotates like a log");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void decorHasNoSellValue(GameTestHelper h) {
        var reg = h.getLevel().registryAccess();
        List<String> sold = new ArrayList<>();
        for (Block b : decor()) {
            if (Selling.unitValue(new ItemStack(b.asItem()), reg) != 0) sold.add(b.toString());
        }
        check(h, sold.isEmpty(), "decor sells for something: " + sold);
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void rushChatLineAndSwitch(GameTestHelper h) {
        check(h, GoldRush.chatLine(true, false, true) != null, "server start line");
        check(h, GoldRush.chatLine(false, false, true) != null, "server end line");
        check(h, GoldRush.chatLine(true, true, true) == null, "single player has no chat line");
        check(h, GoldRush.chatLine(true, false, false) == null, "switch off means no start line");
        check(h, GoldRush.chatLine(false, false, false) == null, "switch off means no end line");
        check(h, !GoldRush.chatLine(true, false, true).equals(GoldRush.chatLine(false, false, true)), "start and end differ");
        check(h, GoldRushConfig.chatMessages(), "on by default");
        h.succeed();
    }
}
