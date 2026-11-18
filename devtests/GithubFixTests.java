package com.holeydigsite.devtest;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.belt.BeltShape;
import com.holeydigsite.belt.ClumpBeltBlock;
import com.holeydigsite.belt.ClumpBeltBlockEntity;
import com.holeydigsite.forge.CraftingForgeBlock;
import com.holeydigsite.forge.CraftingForgeBlockEntity;
import com.holeydigsite.forge.ForgeRecipes;
import com.holeydigsite.forge.RecipeWheelNetwork;
import com.holeydigsite.item.IngotItem;
import com.holeydigsite.registry.ModBlocks;
import com.holeydigsite.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * GitHub fixes: the Drop Chute in the creative tab and with its tooltip, chutes onto every belt kind but the Gem Cutter,
 * and the Cast button of the Crafting Forge wheel (the packet path behind it).
 */
@SuppressWarnings("removal")
@GameTestHolder(HoleyDigsite.MODID)
@PrefixGameTestTemplate(false)
public class GithubFixTests {
    private static void check(GameTestHelper h, boolean cond, String msg) {
        if (!cond) h.fail(msg);
    }

    private static void clear(GameTestHelper h) {
        for (int x = 0; x < 10; x++) for (int y = 1; y <= 8; y++) for (int z = 0; z < 5; z++) {
            h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
    }

    private static void place(GameTestHelper h, BlockPos rel, BlockState state) {
        BlockPos abs = h.absolutePos(rel);
        h.getLevel().setBlock(abs, Block.updateFromNeighbourShapes(state, h.getLevel(), abs), 3);
        TestWater.underBelt(h, rel);
    }

    private static ClumpBeltBlockEntity be(GameTestHelper h, BlockPos rel) {
        return (ClumpBeltBlockEntity) h.getBlockEntity(rel);
    }

    private static ItemStack clump() {
        return new ItemStack(ModItems.DIRT_CLUMP.get());
    }

    private static int worldItems(GameTestHelper h) {
        return h.getEntities(EntityType.ITEM).stream().map(ItemEntity::getItem).mapToInt(ItemStack::getCount).sum();
    }

    @GameTest(template = "empty_long")
    public static void dropChuteIsInCreativeTabWithTooltip(GameTestHelper h) {
        CreativeModeTabs.tryRebuildTabContents(h.getLevel().enabledFeatures(), true, h.getLevel().registryAccess());
        boolean found = false;
        for (CreativeModeTab t : BuiltInRegistries.CREATIVE_MODE_TAB) {
            for (ItemStack s : t.getDisplayItems()) {
                if (s.is(ModItems.DROP_CHUTE.get())) found = true;
            }
        }
        check(h, found, "drop chute is in a creative tab");

        List<net.minecraft.network.chat.Component> tip = new ArrayList<>();
        ModBlocks.DROP_CHUTE.get().appendHoverText(new ItemStack(ModItems.DROP_CHUTE.get()), Item.TooltipContext.EMPTY, tip, TooltipFlag.NORMAL);
        check(h, tip.size() == 1 && tip.get(0).getString().length() > 10 && !tip.get(0).getString().startsWith("tooltip."),
                "tooltip shows: " + tip);
        h.succeed();
    }

    /** A chute above the start of every belt kind puts the item on it. */
    @GameTest(template = "empty_long")
    public static void chuteDropsOntoEveryBeltKind(GameTestHelper h) {
        clear(h);
        BlockPos flat = new BlockPos(1, 1, 1);
        BlockPos corner = new BlockPos(3, 1, 1);
        BlockPos filter = new BlockPos(5, 1, 1);
        BlockPos splitter = new BlockPos(7, 1, 1);
        BlockPos cutter = new BlockPos(9, 1, 1);
        place(h, flat, ModBlocks.CLUMP_BELT.get().defaultBlockState().setValue(ClumpBeltBlock.FACING, Direction.EAST));
        place(h, corner, ModBlocks.CLUMP_BELT.get().defaultBlockState().setValue(ClumpBeltBlock.FACING, Direction.EAST)
                .setValue(ClumpBeltBlock.SHAPE, BeltShape.LEFT));
        place(h, filter, ModBlocks.FILTER_BELT.get().defaultBlockState().setValue(ClumpBeltBlock.FACING, Direction.EAST));
        place(h, splitter, ModBlocks.BELT_SPLITTER.get().defaultBlockState().setValue(ClumpBeltBlock.FACING, Direction.EAST));
        place(h, cutter, ModBlocks.GEM_CUTTER.get().defaultBlockState().setValue(ClumpBeltBlock.FACING, Direction.EAST));
        for (BlockPos p : new BlockPos[]{flat, corner, filter, splitter, cutter}) {
            h.setBlock(p.above(), ModBlocks.DROP_CHUTE.get().defaultBlockState());
        }
        ItemStack one = clump();
        for (BlockPos p : new BlockPos[]{flat, corner, filter, splitter}) {
            BlockState chute = h.getBlockState(p.above());
            check(h, ModBlocks.DROP_CHUTE.get().canAcceptItem(h.getLevel(), h.absolutePos(p.above()), chute, Direction.UP, one),
                    "chute over " + h.getBlockState(p).getBlock() + " accepts");
            ModBlocks.DROP_CHUTE.get().acceptItem(h.getLevel(), h.absolutePos(p.above()), chute, Direction.UP, one);
            check(h, be(h, p).clumpCount() == 1, "item on " + h.getBlockState(p).getBlock());
        }
        BlockState cc = h.getBlockState(cutter.above());
        check(h, !ModBlocks.DROP_CHUTE.get().canAcceptItem(h.getLevel(), h.absolutePos(cutter.above()), cc, Direction.UP, one),
                "chute over a gem cutter refuses");
        check(h, worldItems(h) == 0, "nothing dropped in the world");
        h.succeed();
    }

    /** A busy entry makes the chute refuse (the feeder waits), and the feeder moves on once the belt frees up. */
    @GameTest(template = "empty_long", timeoutTicks = 400)
    public static void blockedChuteFeederWakesWhenBeltFrees(GameTestHelper h) {
        clear(h);
        BlockPos target = new BlockPos(5, 1, 2);
        BlockPos chute = new BlockPos(5, 2, 2);
        BlockPos chute2 = new BlockPos(5, 3, 2);
        BlockPos feeder = new BlockPos(4, 3, 2);
        place(h, target, ModBlocks.CLUMP_BELT.get().defaultBlockState().setValue(ClumpBeltBlock.FACING, Direction.SOUTH));
        // a stone in front keeps the target belt blocked, so its items stay put
        h.setBlock(new BlockPos(5, 1, 3), Blocks.STONE);
        h.setBlock(chute, ModBlocks.DROP_CHUTE.get().defaultBlockState());
        h.setBlock(chute2, ModBlocks.DROP_CHUTE.get().defaultBlockState());
        place(h, feeder, ModBlocks.CLUMP_BELT.get().defaultBlockState().setValue(ClumpBeltBlock.FACING, Direction.EAST));

        for (int i = 0; i < 6; i++) {
            be(h, target).insertByPlayer(1);
        }
        int before = be(h, target).clumpCount();
        be(h, feeder).accept(Direction.WEST, 3, clump());
        h.startSequence()
                .thenExecuteAfter(60, () -> {
                    check(h, be(h, feeder).clumpCount() == 1, "feeder waits while the entry is busy");
                    check(h, be(h, target).clumpCount() == before, "nothing added to the busy belt");
                    be(h, target).takeAll();
                })
                .thenWaitUntil(() -> check(h, be(h, feeder).clumpCount() == 0 && be(h, target).clumpCount() == 1,
                        "feeder wakes and delivers"))
                .thenExecute(() -> check(h, worldItems(h) == 0, "nothing lost into the world"))
                .thenSucceed();
    }

    private static final BlockPos CF = new BlockPos(3, 1, 2);

    private static CraftingForgeBlockEntity forge(GameTestHelper h, boolean lit) {
        clear(h);
        h.setBlock(CF, ModBlocks.CRAFTING_FORGE.get().defaultBlockState().setValue(CraftingForgeBlock.FACING, Direction.WEST)
                .setValue(CraftingForgeBlock.LIT, lit));
        return (CraftingForgeBlockEntity) h.getBlockEntity(CF);
    }

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        BlockPos at = h.absolutePos(CF.north());
        p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return p;
    }

    private static void load(GameTestHelper h, ServerPlayer p) {
        CraftingForgeBlock.loadHeld(h.getLevel(), h.absolutePos(CF), p, IngotItem.of(ModItems.FOLKIRON_INGOT.get(), 200).copyWithCount(2));
        CraftingForgeBlock.loadHeld(h.getLevel(), h.absolutePos(CF), p, IngotItem.of(ModItems.FOLKIRON_INGOT.get(), 37));
        CraftingForgeBlock.loadHeld(h.getLevel(), h.absolutePos(CF), p, IngotItem.of(ModItems.GOLDCHRO_INGOT.get(), 50));
        CraftingForgeBlock.loadHeld(h.getLevel(), h.absolutePos(CF), p, IngotItem.of(ModItems.GOLDCHRO_INGOT.get(), 10));
        CraftingForgeBlock.loadHeld(h.getLevel(), h.absolutePos(CF), p, new ItemStack(ModItems.MINING_DRILL.get()));
    }

    @GameTest(template = "empty_long")
    public static void castButtonCastsWithMetalAndNothingWithout(GameTestHelper h) {
        CraftingForgeBlockEntity f = forge(h, true);
        ServerPlayer p = player(h);
        check(h, !RecipeWheelNetwork.handleCast(p, h.absolutePos(CF)), "no cast without metal");
        check(h, !f.isCasting(), "still idle");

        load(h, p);
        check(h, f.missing(f.recipe().recipe()) == null, "forge holds the recipe");
        check(h, RecipeWheelNetwork.castProblem(f) == null, "button is live with metal");
        check(h, RecipeWheelNetwork.handleCast(p, h.absolutePos(CF)), "cast with metal");
        check(h, f.isCasting(), "casting");
        check(h, !RecipeWheelNetwork.handleCast(p, h.absolutePos(CF)), "no second cast while casting");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void castButtonNeedsLightAndReportsWhy(GameTestHelper h) {
        CraftingForgeBlockEntity f = forge(h, false);
        ServerPlayer p = player(h);
        load(h, p);
        check(h, RecipeWheelNetwork.castProblem(f) != null, "greyed out when unlit");
        check(h, !RecipeWheelNetwork.handleCast(p, h.absolutePos(CF)), "no cast when unlit");
        check(h, !f.isCasting(), "idle");
        CraftingForgeBlockEntity empty = forge(h, true);
        check(h, RecipeWheelNetwork.castProblem(empty) != null, "greyed out without metal");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void recipeSwitchAloneNeverCasts(GameTestHelper h) {
        CraftingForgeBlockEntity f = forge(h, true);
        ServerPlayer p = player(h);
        load(h, p);
        var all = ForgeRecipes.all(h.getLevel().registryAccess());
        check(h, all.size() > 1, "more than one recipe");
        var other = all.get(all.size() - 1);
        RecipeWheelNetwork.handleSelect(p, new RecipeWheelNetwork.SelectRecipePayload(h.absolutePos(CF), other.id()));
        check(h, !f.isCasting(), "choosing a recipe does not cast");
        check(h, f.recipe().id().equals(other.id()), "recipe switched");
        h.succeed();
    }
}
