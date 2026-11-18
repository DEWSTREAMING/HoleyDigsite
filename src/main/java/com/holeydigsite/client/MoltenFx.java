package com.holeydigsite.client;

import com.holeydigsite.forge.MoltenMetal;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Cinematic extras for the forge: the stream while a crucible pours, and the glow of a fresh ingot. */
public final class MoltenFx {
    private MoltenFx() {}

    /** How long a fresh ingot takes to lose its glow, in game ticks. */
    public static final int COOL_TICKS = 100;

    /** Average colour of each metal's molten texture, as {r, g, b}. */
    public static int[] molten(MoltenMetal m) {
        return switch (m) {
            case FOLKIRON -> new int[]{244, 165, 88};
            case GOLDCHRO -> new int[]{242, 194, 58};
            case ORCHREMIA -> new int[]{227, 126, 58};
            case SILVANE -> new int[]{220, 231, 242};
            default -> new int[]{226, 146, 88};
        };
    }

    /** The stream from the lip at {@code from} to the mold top at {@code to} (block-local coordinates), thin and a little unsteady. */
    public static void stream(PoseStack pose, MultiBufferSource buffers, Direction facing, double[] from, double[] to,
                              MoltenMetal metal, float time) {
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        int[] c = molten(metal);
        float fx = facing.getStepX(), fz = facing.getStepZ();
        int segs = 6;
        for (int pass = 0; pass < 2; pass++) {
            float w = pass == 0 ? 0.055F : 0.025F;
            int r = pass == 0 ? c[0] : (c[0] + 255) / 2, g = pass == 0 ? c[1] : (c[1] + 255) / 2, b = pass == 0 ? c[2] : (c[2] + 255) / 2;
            float alpha = pass == 0 ? 0.55F : 0.85F;
            for (int s = 0; s < segs; s++) {
                float t0 = s / (float) segs, t1 = (s + 1) / (float) segs;
                double[] a = point(from, to, t0), z = point(from, to, t1);
                float wob0 = 1.0F + 0.25F * Mth.sin(time * 0.9F + s * 1.7F), wob1 = 1.0F + 0.25F * Mth.sin(time * 0.9F + (s + 1) * 1.7F);
                float a0 = w * wob0 * (1.0F - 0.3F * t0), a1 = w * wob1 * (1.0F - 0.3F * t1);
                // one ribbon across the pour direction, one along it
                ribbon(vc, m, a, z, -fz * a0, fx * a0, -fz * a1, fx * a1, r, g, b, alpha);
                ribbon(vc, m, a, z, fx * a0, fz * a0, fx * a1, fz * a1, r, g, b, alpha);
            }
        }
    }

    private static double[] point(double[] from, double[] to, float t) {
        double h = 1.0 - (1.0 - t) * (1.0 - t);
        return new double[]{from[0] + (to[0] - from[0]) * h, from[1] + (to[1] - from[1]) * t * t, from[2] + (to[2] - from[2]) * h};
    }

    private static void ribbon(VertexConsumer vc, Matrix4f m, double[] a, double[] b, float ax, float az, float bx, float bz,
                               int r, int g, int bl, float alpha) {
        int al = (int) (alpha * 255);
        float[][] p = {
                {(float) a[0] - ax, (float) a[1], (float) a[2] - az}, {(float) a[0] + ax, (float) a[1], (float) a[2] + az},
                {(float) b[0] + bx, (float) b[1], (float) b[2] + bz}, {(float) b[0] - bx, (float) b[1], (float) b[2] - bz}};
        for (int i = 0; i < 4; i++) {
            vc.addVertex(m, p[i][0], p[i][1], p[i][2]).setColor(r, g, bl, al);
        }
    }

    /**
     * An orange glow over the ingot of a mold, fading out as {@code heat} goes from 1 to 0. The ingot is the box
     * 4..12, 5..11 wide and 1 to {@code 1 + level} sixteenths high, like the baked models.
     */
    public static void ingotGlow(PoseStack pose, MultiBufferSource buffers, int level, float heat) {
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        float e = 0.004F;
        float x0 = 4 / 16F - e, x1 = 12 / 16F + e, z0 = 5 / 16F - e, z1 = 11 / 16F + e, y0 = 1 / 16F, y1 = (1 + level) / 16F + e;
        int r = 255, g = (int) (110 + 40 * (1 - heat)), b = (int) (30 * heat);
        int a = (int) (Mth.clamp(heat, 0F, 1F) * 0.7F * 255);
        quad(vc, m, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, r, g, b, a);
        quad(vc, m, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, r, g, b, a);
        quad(vc, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a);
        quad(vc, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a);
        quad(vc, m, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, int r, int g, int b, int a) {
        vc.addVertex(m, ax, ay, az).setColor(r, g, b, a);
        vc.addVertex(m, bx, by, bz).setColor(r, g, b, a);
        vc.addVertex(m, cx, cy, cz).setColor(r, g, b, a);
        vc.addVertex(m, dx, dy, dz).setColor(r, g, b, a);
    }
}
