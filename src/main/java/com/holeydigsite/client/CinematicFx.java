package com.holeydigsite.client;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.block.PanBlock;
import com.holeydigsite.crate.CrateBlock;
import com.holeydigsite.registry.ModParticles;
import com.holeydigsite.util.GraphicsConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Client side extras of the Cinematic graphics setting that renderers share: glints on valuable finds, sparkle bursts
 * and item shadows. Everything here is only called after a {@link GraphicsConfig#cinematic()} check.
 */
@EventBusSubscriber(modid = HoleyDigsite.MODID, value = Dist.CLIENT)
public final class CinematicFx {
    private CinematicFx() {}

    public static final TagKey<Item> GLINTS = TagKey.create(Registries.ITEM, HoleyDigsite.id("glints"));
    public static final TagKey<Item> GLINTS_OFTEN = TagKey.create(Registries.ITEM, HoleyDigsite.id("glints_often"));
    private static final ResourceLocation SHADOW = HoleyDigsite.id("textures/misc/soft_shadow.png");

    /** Shadows are only drawn this close to the camera and fade out with distance. */
    public static final double SHADOW_RANGE = 40.0;

    private static final long[] GATE = new long[512];

    /** True the first time a key is asked in a game tick, so renderers (many frames a tick) roll once per tick. */
    public static boolean oncePerTick(long key, long tick) {
        int i = (int) ((key * 0x9E3779B97F4A7C15L) >>> 55);
        if (GATE[i] == tick) {
            return false;
        }
        GATE[i] = tick;
        return true;
    }

    /** Now and then one small sparkle on a valuable item lying at the given world spot. Rarer items glint more often. */
    public static void glint(Level level, BlockPos pos, int slot, ItemStack stack, double x, double y, double z) {
        if (!oncePerTick(pos.asLong() * 31L + slot, level.getGameTime())) {
            return;
        }
        if (level.random.nextInt(24) != 0) {
            return;
        }
        boolean often = stack.is(GLINTS_OFTEN);
        if (!often && (level.random.nextBoolean() || !stack.is(GLINTS))) {
            return;
        }
        level.addParticle(ModParticles.GOLD_GLINT.get(), x + (level.random.nextDouble() - 0.5) * 0.12, y + level.random.nextDouble() * 0.08,
                z + (level.random.nextDouble() - 0.5) * 0.12, 0, 0.002, 0);
    }

    /** A short sparkle burst, small or big. */
    public static void burst(Level level, double x, double y, double z, int count, double speed) {
        for (int i = 0; i < count; i++) {
            double a = level.random.nextDouble() * Math.PI * 2;
            double s = speed * (0.4 + level.random.nextDouble() * 0.6);
            level.addParticle(ModParticles.GOLD_GLINT.get(), x, y, z, Math.cos(a) * s, (0.3 + level.random.nextDouble() * 0.7) * speed, Math.sin(a) * s);
        }
        level.addParticle(ParticleTypes.FLASH, x, y, z, 0, 0, 0);
    }

    /** A soft round shadow of the given radius on the plane y = 0 of the current pose. */
    public static void shadow(PoseStack pose, MultiBufferSource buffers, float radius, float alpha) {
        if (alpha <= 0.01F) {
            return;
        }
        VertexConsumer vc = buffers.getBuffer(RenderType.entityShadow(SHADOW));
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        vertex(vc, last, m, -radius, -radius, 0, 0, alpha);
        vertex(vc, last, m, -radius, radius, 0, 1, alpha);
        vertex(vc, last, m, radius, radius, 1, 1, alpha);
        vertex(vc, last, m, radius, -radius, 1, 0, alpha);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, Matrix4f m, float x, float z, float u, float v, float alpha) {
        vc.addVertex(m, x, 0.0F, z).setColor(1.0F, 1.0F, 1.0F, alpha).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(15728880).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    /** Shadow strength for a block at its distance from the camera. */
    public static float fade(BlockPos pos) {
        return (float) Mth.clamp(1.0 - Math.sqrt(FloatingText.distSq(pos)) / SHADOW_RANGE, 0.0, 1.0);
    }

    // ------------------------------------------------------------------------------------------------
    // Finds popping out of a pan
    // ------------------------------------------------------------------------------------------------

    private static final List<ItemEntity> PENDING = new ArrayList<>();

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() || !GraphicsConfig.cinematic() || !(event.getEntity() instanceof ItemEntity item)) {
            return;
        }
        // the stack arrives with the next data packet, so look again on the next ticks
        if (event.getLevel().getBlockState(BlockPos.containing(item.getX(), item.getY(), item.getZ())).getBlock() instanceof PanBlock
                && item.getDeltaMovement().y > 0.15) {
            PENDING.add(item);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (PENDING.isEmpty()) {
            return;
        }
        Level level = Minecraft.getInstance().level;
        for (int i = PENDING.size() - 1; i >= 0; i--) {
            ItemEntity e = PENDING.get(i);
            ItemStack stack = e.getItem();
            if (level == null || e.isRemoved() || e.tickCount > 6) {
                PENDING.remove(i);
            } else if (!stack.isEmpty()) {
                PENDING.remove(i);
                boolean crate = stack.getItem() instanceof BlockItem b && b.getBlock() instanceof CrateBlock;
                if (crate) {
                    burst(level, e.getX(), e.getY() + 0.3, e.getZ(), 18, 0.12);
                } else if (stack.is(GLINTS)) {
                    burst(level, e.getX(), e.getY() + 0.3, e.getZ(), stack.is(GLINTS_OFTEN) ? 14 : 8, 0.08);
                }
            }
        }
    }
}
