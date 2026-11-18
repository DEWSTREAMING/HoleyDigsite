package com.holeydigsite.devtest;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.forge.RecipeWheelNetwork;
import com.holeydigsite.machine.AssemblerBlock;
import com.holeydigsite.machine.AssemblerBlockEntity;
import com.holeydigsite.machine.PressBlock;
import com.holeydigsite.machine.PressBlockEntity;
import com.holeydigsite.machine.SawmillBlock;
import com.holeydigsite.machine.SawmillBlockEntity;
import com.holeydigsite.registry.ModBlocks;
import com.holeydigsite.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@SuppressWarnings("removal")
@GameTestHolder(HoleyDigsite.MODID)
@PrefixGameTestTemplate(false)
public class MachineWheelTests {
    private static final BlockPos SAWMILL = new BlockPos(1, 1, 2);
    private static final BlockPos PRESS = new BlockPos(3, 1, 2);
    private static final BlockPos ASSEMBLER = new BlockPos(5, 1, 2);

    private static void check(GameTestHelper h, boolean cond, String msg) {
        if (!cond) {
            h.fail(msg);
        }
    }

    private static void placeMachines(GameTestHelper h) {
        for (int x = 0; x < 7; x++) {
            for (int y = 1; y <= 3; y++) {
                for (int z = 0; z < 5; z++) {
                    h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        h.setBlock(SAWMILL, ModBlocks.SAWMILL.get().defaultBlockState());
        h.setBlock(PRESS, ModBlocks.PRESS.get().defaultBlockState());
        h.setBlock(ASSEMBLER, ModBlocks.ASSEMBLER.get().defaultBlockState());
    }

    private static boolean send(GameTestHelper h, ServerPlayer p, BlockPos rel, ResourceLocation id) {
        return RecipeWheelNetwork.handleSelect(p, new RecipeWheelNetwork.SelectRecipePayload(h.absolutePos(rel), id));
    }

    private static void clickEmpty(GameTestHelper h, ServerPlayer p, BlockPos rel) {
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        BlockPos abs = h.absolutePos(rel);
        p.gameMode.useItemOn(p, h.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs).add(0, 0.5, 0), Direction.UP, abs, false));
    }

    @GameTest(template = "empty_long", timeoutTicks = 40)
    public static void wheelSetsEachMode(GameTestHelper h) {
        placeMachines(h);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        BlockPos near = h.absolutePos(PRESS);
        p.setPos(near.getX() + 0.5, near.getY(), near.getZ() + 1.5);

        check(h, send(h, p, SAWMILL, HoleyDigsite.id("pit_prop")), "sawmill -> pit_prop");
        check(h, h.getBlockState(SAWMILL).getValue(SawmillBlock.MODE) == SawmillBlock.Mode.PIT_PROP, "sawmill is pit_prop");
        check(h, send(h, p, SAWMILL, HoleyDigsite.id("beam")), "sawmill -> beam");
        check(h, h.getBlockState(SAWMILL).getValue(SawmillBlock.MODE) == SawmillBlock.Mode.BEAM, "sawmill is beam");

        check(h, send(h, p, PRESS, HoleyDigsite.id("bolts")), "press -> bolts");
        check(h, h.getBlockState(PRESS).getValue(PressBlock.MODE) == PressBlock.Mode.BOLTS, "press is bolts");
        check(h, send(h, p, PRESS, HoleyDigsite.id("nails")), "press -> nails");
        check(h, h.getBlockState(PRESS).getValue(PressBlock.MODE) == PressBlock.Mode.NAILS, "press is nails");

        for (AssemblerBlock.Mode m : ListModes.ASSEMBLER) {
            check(h, send(h, p, ASSEMBLER, HoleyDigsite.id(m.getSerializedName())), "assembler -> " + m.getSerializedName());
            check(h, h.getBlockState(ASSEMBLER).getValue(AssemblerBlock.MODE) == m, "assembler is " + m.getSerializedName());
        }

        h.succeed();
    }

    private static final class ListModes {
        static final AssemblerBlock.Mode[] ASSEMBLER = {
                AssemblerBlock.Mode.RIVETED_PLATE_SLAB,
                AssemblerBlock.Mode.BOLTED_BEAM,
                AssemblerBlock.Mode.STUDDED_CRATE,
                AssemblerBlock.Mode.RIVETED_PLATE
        };
    }

    @GameTest(template = "empty_long", timeoutTicks = 40)
    public static void wheelRefusesInvalidAndOutOfRange(GameTestHelper h) {
        placeMachines(h);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        BlockPos near = h.absolutePos(PRESS);
        p.setPos(near.getX() + 0.5, near.getY(), near.getZ() + 1.5);

        // Unknown mode
        check(h, !send(h, p, SAWMILL, HoleyDigsite.id("bogus")), "sawmill refuses bogus");
        check(h, !send(h, p, PRESS, HoleyDigsite.id("bogus")), "press refuses bogus");
        check(h, !send(h, p, ASSEMBLER, HoleyDigsite.id("bogus")), "assembler refuses bogus");

        // Wrong machine's mode or non-machine block
        check(h, !send(h, p, SAWMILL, HoleyDigsite.id("bolts")), "sawmill refuses press mode");
        check(h, !send(h, p, PRESS, HoleyDigsite.id("beam")), "press refuses sawmill mode");
        check(h, !send(h, p, ASSEMBLER, HoleyDigsite.id("nails")), "assembler refuses press mode");
        check(h, !send(h, p, new BlockPos(0, 2, 0), HoleyDigsite.id("beam")), "air refuses mode");

        // Too far away (> 8 blocks)
        p.setPos(near.getX() + 20.5, near.getY(), near.getZ() + 20.5);
        check(h, !send(h, p, SAWMILL, HoleyDigsite.id("pit_prop")), "sawmill refuses out of range");
        check(h, !send(h, p, PRESS, HoleyDigsite.id("bolts")), "press refuses out of range");
        check(h, !send(h, p, ASSEMBLER, HoleyDigsite.id("bolted_beam")), "assembler refuses out of range");

        check(h, h.getBlockState(SAWMILL).getValue(SawmillBlock.MODE) == SawmillBlock.Mode.BEAM, "sawmill unchanged");
        check(h, h.getBlockState(PRESS).getValue(PressBlock.MODE) == PressBlock.Mode.NAILS, "press unchanged");
        check(h, h.getBlockState(ASSEMBLER).getValue(AssemblerBlock.MODE) == AssemblerBlock.Mode.RIVETED_PLATE, "assembler unchanged");
        h.succeed();
    }

    @GameTest(template = "empty_long", timeoutTicks = 40)
    public static void sneakCycleTapOutputAndKeepParts(GameTestHelper h) {
        placeMachines(h);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        BlockPos near = h.absolutePos(PRESS);
        p.setPos(near.getX() + 0.5, near.getY(), near.getZ() + 1.5);

        // Sneak + empty hand still cycles modes
        p.setShiftKeyDown(true);
        clickEmpty(h, p, SAWMILL);
        check(h, h.getBlockState(SAWMILL).getValue(SawmillBlock.MODE) == SawmillBlock.Mode.PIT_PROP, "sneak cycles sawmill");
        clickEmpty(h, p, PRESS);
        check(h, h.getBlockState(PRESS).getValue(PressBlock.MODE) == PressBlock.Mode.BOLTS, "sneak cycles press");
        clickEmpty(h, p, ASSEMBLER);
        check(h, h.getBlockState(ASSEMBLER).getValue(AssemblerBlock.MODE) == AssemblerBlock.Mode.RIVETED_PLATE_SLAB, "sneak cycles assembler");
        p.setShiftKeyDown(false);

        // Quick tap without sneak still takes finished parts out
        SawmillBlockEntity sawmill = (SawmillBlockEntity) h.getBlockEntity(SAWMILL);
        PressBlockEntity press = (PressBlockEntity) h.getBlockEntity(PRESS);
        AssemblerBlockEntity assembler = (AssemblerBlockEntity) h.getBlockEntity(ASSEMBLER);

        sawmill.outputBuffer().add(new ItemStack(ModItems.BEAM.get(), 2));
        press.outputBuffer().add(new ItemStack(ModItems.FOLKIRON_NAIL.get(), 4));
        assembler.outputBuffer().add(new ItemStack(ModItems.RIVETED_PLATE.get(), 2));

        clickEmpty(h, p, SAWMILL);
        clickEmpty(h, p, PRESS);
        clickEmpty(h, p, ASSEMBLER);

        check(h, sawmill.outputBuffer().isEmpty(), "tap empties sawmill output");
        check(h, press.outputBuffer().isEmpty(), "tap empties press output");
        check(h, assembler.outputBuffer().isEmpty(), "tap empties assembler output");

        // Assembler keeps parts for other modes when switched via the wheel
        check(h, send(h, p, ASSEMBLER, HoleyDigsite.id("riveted_plate")), "assembler -> riveted_plate");
        assembler.acceptInput(new ItemStack(ModItems.FOLKIRON_PLATE.get(), 4));
        check(h, send(h, p, ASSEMBLER, HoleyDigsite.id("bolted_beam")), "assembler -> bolted_beam");
        check(h, send(h, p, ASSEMBLER, HoleyDigsite.id("riveted_plate")), "assembler back -> riveted_plate");
        assembler.acceptInput(new ItemStack(ModItems.FOLKIRON_PLATE.get(), 4));
        check(h, !assembler.canAcceptInput(new ItemStack(ModItems.FOLKIRON_PLATE.get())), "kept plates plus 4 fills 2-set stock");

        h.succeed();
    }
}
