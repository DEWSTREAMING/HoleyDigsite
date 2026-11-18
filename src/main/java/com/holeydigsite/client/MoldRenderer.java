package com.holeydigsite.client;

import com.holeydigsite.forge.Metals;
import com.holeydigsite.forge.MoldBlock;
import com.holeydigsite.forge.MoldBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;

import java.util.Objects;
import java.util.WeakHashMap;

/**
 * Mold floating text, when the player is near: "Mold: 50 g" (empty), "Folkiron: 30 / 50 g - cooling" (hot) or
 * "Folkiron: 50 g - ready" (solid). The metal itself is a baked block-state model. Text is cached per block entity.
 */
public class MoldRenderer implements BlockEntityRenderer<MoldBlockEntity> {
    private record Cached(int target, Object metal, int grams, boolean solid, Component label) {}
    private final WeakHashMap<MoldBlockEntity, Cached> cache = new WeakHashMap<>();

    /** Game time (with partial tick) at which a mold was seen going solid, per block entity. -1 for a mold first seen solid. */
    private final WeakHashMap<MoldBlockEntity, float[]> casts = new WeakHashMap<>();

    public MoldRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public int getViewDistance() {
        return (int) FloatingText.textRange();
    }

    @Override
    public void render(MoldBlockEntity m, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        boolean solid = m.getBlockState().getValue(MoldBlock.SOLID);
        if (com.holeydigsite.util.GraphicsConfig.cinematic() && m.getLevel() != null) {
            glow(m, solid, partialTick, pose, buffers);
        }
        if (!FloatingText.focused(m.getBlockPos(), 0.3)) {
            return;
        }
        Cached k = cache.get(m);
        if (k == null || k.target != m.target() || !Objects.equals(k.metal, m.metal()) || k.grams != m.grams() || k.solid != solid) {
            Component label;
            if (m.isEmpty()) {
                label = Component.translatable("text.holeydigsite.mold", m.target());
            } else if (solid) {
                label = Component.translatable("text.holeydigsite.mold.ready", Metals.name(m.metal()), m.grams());
            } else {
                label = Component.translatable("text.holeydigsite.mold.hot", Metals.name(m.metal()), m.grams(), m.target());
            }
            k = new Cached(m.target(), m.metal(), m.grams(), solid, label);
            cache.put(m, k);
        }
        FloatingText.draw(pose, buffers, k.label, 0.5, 0.55, 0.5, FloatingText.labelScale(m.getBlockPos()), light);
    }

    /**
     * A freshly cast ingot glows and cools over {@link MoltenFx#COOL_TICKS}. The client only sees the mold turn solid, so
     * the time is taken from that change; a mold that is already solid when it comes into view does not glow.
     */
    private void glow(MoldBlockEntity m, boolean solid, float partialTick, PoseStack pose, MultiBufferSource buffers) {
        float now = m.getLevel().getGameTime() + partialTick;
        float[] seen = casts.get(m);
        if (seen == null) {
            seen = new float[]{solid ? 0 : 1, -1};
            casts.put(m, seen);
        }
        boolean wasSolid = seen[0] == 0;
        if (solid && !wasSolid) {
            seen[1] = now;
        }
        seen[0] = solid ? 0 : 1;
        if (!solid || seen[1] < 0 || m.getBlockState().getValue(MoldBlock.METAL) == com.holeydigsite.forge.MoltenMetal.NONE) {
            return;
        }
        float heat = 1.0F - (now - seen[1]) / MoltenFx.COOL_TICKS;
        if (heat > 0) {
            MoltenFx.ingotGlow(pose, buffers, m.getBlockState().getValue(MoldBlock.LEVEL), heat);
        }
    }
}
