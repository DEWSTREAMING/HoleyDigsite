package com.holeydigsite.client;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.util.GraphicsConfig;
import com.holeydigsite.util.LowFpsHint;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Shows the Potato tip once, from the frames the game already draws. */
@EventBusSubscriber(modid = HoleyDigsite.MODID, value = Dist.CLIENT)
public final class LowFpsHintClient {
    private static final LowFpsHint HINT = new LowFpsHint();
    private static final double RANGE = 32;
    private static long last;

    private LowFpsHintClient() {}

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) {
        long now = System.nanoTime();
        long frame = now - last;
        last = now;
        if (!GraphicsConfig.SPEC.isLoaded() || !GraphicsConfig.LOW_FPS_HINT.get() || GraphicsConfig.LOW_FPS_HINT_SHOWN.get()
                || GraphicsConfig.mode() == GraphicsConfig.Mode.POTATO) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused() || mc.screen != null) {
            HINT.reset();
            return;
        }
        if (HINT.frame(now, frame, LowFpsHintClient::nearbyMachines)) {
            mc.player.displayClientMessage(Component.translatable("chat.holeydigsite.low_fps_hint"), false);
            GraphicsConfig.LOW_FPS_HINT_SHOWN.set(true);
            GraphicsConfig.SPEC.save();
        }
    }

    /** The mod's block entities near the player; the screen is not exact but close enough for a tip. */
    private static int nearbyMachines() {
        Minecraft mc = Minecraft.getInstance();
        BlockPos center = mc.player.blockPosition();
        int n = 0;
        int r = ((int) RANGE >> 4) + 1;
        ChunkPos cp = new ChunkPos(center);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                var chunk = mc.level.getChunkSource().getChunkNow(cp.x + dx, cp.z + dz);
                if (chunk == null) continue;
                for (var be : chunk.getBlockEntities().values()) {
                    if (be.getBlockPos().closerThan(center, RANGE)
                            && HoleyDigsite.MODID.equals(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()).getNamespace())) {
                        n++;
                    }
                }
            }
        }
        return n;
    }
}
