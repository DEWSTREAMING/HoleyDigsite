package com.holeydigsite.client;

import com.holeydigsite.forge.CrucibleBlock;
import com.holeydigsite.forge.CrucibleBlockEntity;
import com.holeydigsite.forge.CrucibleLabel;
import com.holeydigsite.forge.MoldBlock;
import com.holeydigsite.forge.MoltenMetal;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Objects;
import java.util.WeakHashMap;

/**
 * Crucible floating text "Folkiron: 87 g molten (+12 g melting)" and, while auto-pour is on, "Auto-pour" under it. Only
 * when it holds metal or has auto-pour on, and the player is near. The molten level, glow and chunks are baked block-state
 * models, so nothing else is drawn. Text is cached per block entity.
 */
public class CrucibleRenderer implements BlockEntityRenderer<CrucibleBlockEntity> {
    private record Cached(Object metal, int molten, int unmelted, BlockState state, List<Component> lines) {}
    private final WeakHashMap<CrucibleBlockEntity, Cached> cache = new WeakHashMap<>();

    public CrucibleRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public int getViewDistance() {
        return (int) FloatingText.textRange();
    }

    @Override
    public void render(CrucibleBlockEntity c, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = c.getBlockState();
        if (state.getValue(CrucibleBlock.TIPPING) && com.holeydigsite.util.GraphicsConfig.cinematic()) {
            pour(c, state, partialTick, pose, buffers);
        }
        boolean auto = state.getBlock() instanceof CrucibleBlock b && b.autoPour(state);
        if ((c.total() <= 0 && !auto) || !FloatingText.focused(c.getBlockPos(), 0.5)) {
            return;
        }
        Cached k = cache.get(c);
        if (k == null || !Objects.equals(k.metal, c.metal()) || k.molten != c.molten() || k.unmelted != c.unmelted() || k.state != state) {
            k = new Cached(c.metal(), c.molten(), c.unmelted(), state, CrucibleLabel.lines(c));
            cache.put(c, k);
        }
        float sc = FloatingText.labelScale(c.getBlockPos());
        java.util.List<Component> shown = new java.util.ArrayList<>();
        for (Component line : k.lines) {
            boolean autoLine = line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                    && t.getKey().equals("text.holeydigsite.crucible.auto");
            shown.add(autoLine ? line.copy().withStyle(ChatFormatting.GRAY) : line);
        }
        FloatingText.drawLines(pose, buffers, shown, 0.5, 0.95, 0.5, sc, light);
    }

    /** The stream from the spout into the mold in front, only while the crucible tips. */
    private static void pour(CrucibleBlockEntity c, BlockState state, float partialTick, PoseStack pose, MultiBufferSource buffers) {
        var level = c.getLevel();
        if (level == null) {
            return;
        }
        Direction facing = state.getValue(CrucibleBlock.FACING);
        BlockPos moldPos = MoldBlock.findInFront(level, c.getBlockPos(), facing);
        if (moldPos == null) {
            return;
        }
        BlockState mold = level.getBlockState(moldPos);
        BlockPos at = c.getBlockPos();
        double[] from = {0.5 + facing.getStepX() * 0.6, 0.55, 0.5 + facing.getStepZ() * 0.6};
        double top = (1 + Math.max(1, mold.getValue(MoldBlock.LEVEL))) / 16.0 + 0.02;
        double[] to = {moldPos.getX() - at.getX() + 0.5, moldPos.getY() - at.getY() + top, moldPos.getZ() - at.getZ() + 0.5};
        MoltenMetal metal = state.getValue(CrucibleBlock.METAL);
        if (metal == MoltenMetal.NONE) {
            metal = mold.getValue(MoldBlock.METAL);
        }
        if (CinematicFx.oncePerTick(at.asLong(), level.getGameTime()) && level.getGameTime() % 2 == 0) {
            com.holeydigsite.util.MachineFx.landing(level, moldPos, top, level.random);
        }
        MoltenFx.stream(pose, buffers, facing, from, to, metal, level.getGameTime() + partialTick);
    }
}
