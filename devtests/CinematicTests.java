package com.holeydigsite.devtest;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.registry.ModItems;
import com.holeydigsite.registry.ModParticles;
import com.holeydigsite.sluice.SluiceBoxBlockEntity;
import com.holeydigsite.util.GraphicsConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Cinematic look: the finds tag, the setting outside the client, the particles, and nothing new saved. */
@GameTestHolder(HoleyDigsite.MODID)
@PrefixGameTestTemplate(false)
public class CinematicTests {
    private static final TagKey<Item> GLINTS = TagKey.create(Registries.ITEM, HoleyDigsite.id("glints"));
    private static final TagKey<Item> GLINTS_OFTEN = TagKey.create(Registries.ITEM, HoleyDigsite.id("glints_often"));

    private static void check(GameTestHelper h, boolean cond, String msg) {
        if (!cond) h.fail(msg);
    }

    @GameTest(template = "empty")
    public static void glintTagHoldsTheValuableFinds(GameTestHelper h) {
        check(h, new ItemStack(ModItems.GOLDCHRO_CHUNK_LARGE.get()).is(GLINTS), "gold chunk should glint");
        check(h, new ItemStack(ModItems.GOLDCHRO_INGOT.get()).is(GLINTS), "gold ingot should glint");
        check(h, new ItemStack(ModItems.UNCUT_RUBY_MEDIUM.get()).is(GLINTS), "ruby should glint");
        check(h, new ItemStack(ModItems.FIRE_OPAL.get()).is(GLINTS_OFTEN), "opals glint more often");
        check(h, !new ItemStack(ModItems.DIRT_CLUMP.get()).is(GLINTS), "dirt should not glint");
        check(h, !new ItemStack(Items.DIRT).is(GLINTS), "plain dirt should not glint");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void settingIsOffOutsideTheClient(GameTestHelper h) {
        check(h, !GraphicsConfig.cinematic(), "Cinematic should not be on in a test run");
        check(h, GraphicsConfig.mode() == GraphicsConfig.Mode.NORMAL, "tests see the Normal numbers");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void particlesAreRegistered(GameTestHelper h) {
        check(h, ModParticles.GOLD_GLINT.isBound(), "gold glint not registered");
        check(h, ModParticles.EMBER.isBound(), "ember not registered");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void nothingNewIsSaved(GameTestHelper h) {
        BlockPos at = new BlockPos(2, 1, 2);
        h.setBlock(at, com.holeydigsite.registry.ModBlocks.SLUICE_BOX.get());
        SluiceBoxBlockEntity s = (SluiceBoxBlockEntity) h.getBlockEntity(at);
        s.addToTray(new ItemStack(ModItems.GOLDCHRO_CHUNK_MEDIUM.get(), 2));
        CompoundTag tag = s.saveWithoutMetadata(h.getLevel().registryAccess());
        for (String key : tag.getAllKeys()) {
            String k = key.toLowerCase();
            check(h, !k.contains("glint") && !k.contains("cinematic") && !k.contains("shadow") && !k.contains("tumble"),
                    "unexpected saved key " + key);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void pourTipsTheCrucibleAndMoldSavesNoGlowTime(GameTestHelper h) {
        BlockPos crucible = new BlockPos(2, 1, 2);
        BlockPos mold = new BlockPos(3, 1, 2);
        h.setBlock(crucible, com.holeydigsite.registry.ModBlocks.CRUCIBLE.get().defaultBlockState()
                .setValue(com.holeydigsite.forge.CrucibleBlock.FACING, net.minecraft.core.Direction.EAST));
        h.setBlock(mold, com.holeydigsite.registry.ModBlocks.MOLD.get());
        ((com.holeydigsite.forge.CrucibleBlockEntity) h.getBlockEntity(crucible)).setContents(HoleyDigsite.id("folkiron"), 0, 40);
        com.holeydigsite.forge.CrucibleBlock.pour(h.getLevel(), h.absolutePos(crucible), h.getBlockState(crucible), null);
        check(h, h.getBlockState(crucible).getValue(com.holeydigsite.forge.CrucibleBlock.TIPPING), "crucible should tip while pouring");
        CompoundTag tag = h.getBlockEntity(mold).getUpdateTag(h.getLevel().registryAccess());
        for (String key : tag.getAllKeys()) {
            check(h, !key.toLowerCase().contains("cool"), "cooling time should not be sent to the client: " + key);
        }
        h.succeed();
    }
}
