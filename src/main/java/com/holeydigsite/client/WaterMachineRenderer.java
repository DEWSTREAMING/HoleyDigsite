package com.holeydigsite.client;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.machine.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

/**
 * Renders floating status labels when focused, and turns moving parts while working.
 * Zero renderer overhead at rest beyond the label check.
 */
public class WaterMachineRenderer<T extends WaterProcessingBlockEntity> implements BlockEntityRenderer<T> {
    public static final ModelResourceLocation THRESHING_DRUM_ROTOR = ModelResourceLocation.standalone(HoleyDigsite.id("block/threshing_drum_rotor"));
    public static final ModelResourceLocation ROPE_MACHINE_WHEEL = ModelResourceLocation.standalone(HoleyDigsite.id("block/rope_machine_wheel"));
    public static final ModelResourceLocation SAWMILL_BLADE = ModelResourceLocation.standalone(HoleyDigsite.id("block/sawmill_blade"));

    public static final ModelResourceLocation ROLLING_MILL_ROLLER = ModelResourceLocation.standalone(HoleyDigsite.id("block/rolling_mill_roller"));
    public static final ModelResourceLocation PRESS_HAMMER = ModelResourceLocation.standalone(HoleyDigsite.id("block/press_hammer"));

    public static final ModelResourceLocation ASSEMBLER_ARM = ModelResourceLocation.standalone(HoleyDigsite.id("block/assembler_arm"));

    /** Pixels: lower roller axis height, gap between the two roller axes, and how far the hammer drops. */
    private static final double ROLLER_Y = 17.0, ROLLER_GAP = 5.0, HAMMER_STROKE = 3.0, ARM_SLIDE = 3.0, ARM_DIP = 2.5;

    private static final Direction[] SIDES = {null, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN};
    private final RandomSource random = RandomSource.create();
    private final WeakHashMap<BakedModel, List<BakedQuad>> quadCache = new WeakHashMap<>();

    public WaterMachineRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public int getViewDistance() {
        return (int) FloatingText.itemRange();
    }

    @Override
    public void render(T machine, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!FloatingText.near(machine.getBlockPos(), FloatingText.itemRange())) {
            return;
        }
        if (FloatingText.focused(machine.getBlockPos(), 0.75)) {
            renderLabels(machine, pose, buffers, light);
        }

        BlockState state = machine.getBlockState();
        if (!state.hasProperty(WaterProcessingBlock.WORKING) || !state.getValue(WaterProcessingBlock.WORKING)) {
            return; // Moving parts stop when not working, so the renderer costs nothing at rest beyond the label check.
        }
        if (machine.getLevel() == null) {
            return;
        }

        Direction facing = state.getValue(WaterProcessingBlock.FACING);
        long gameTime = machine.getLevel().getGameTime();

        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-((facing.toYRot() + 180.0F) % 360.0F)));
        pose.translate(-0.5, -0.5, -0.5);

        if (machine instanceof ThreshingDrumBlockEntity) {
            // Slatted drum over the belt at y=24, z=8; turns around X axis
            float angle = ((gameTime % 3600) + partialTick) * 12.0f % 360f;
            pose.pushPose();
            pose.translate(0.5, 24.0 / 16.0, 8.0 / 16.0);
            pose.mulPose(Axis.XP.rotationDegrees(angle));
            pose.translate(-0.5, -24.0 / 16.0, -8.0 / 16.0);
            renderBakedModel(THRESHING_DRUM_ROTOR, state, pose, buffers, light, overlay);
            pose.popPose();
        } else if (machine instanceof RopeMachineBlockEntity) {
            // Twisting wheel on the front at z=1.5, y=25; turns around Z axis
            float angle = ((gameTime % 3600) + partialTick) * 10.0f % 360f;
            pose.pushPose();
            pose.translate(0.5, 25.0 / 16.0, 1.5 / 16.0);
            pose.mulPose(Axis.ZP.rotationDegrees(angle));
            pose.translate(-0.5, -25.0 / 16.0, -1.5 / 16.0);
            renderBakedModel(ROPE_MACHINE_WHEEL, state, pose, buffers, light, overlay);
            pose.popPose();
        } else if (machine instanceof SawmillBlockEntity) {
            // Saw blade through the table slot, centre y=14, z=8; turns fast around X axis
            float angle = ((gameTime % 3600) + partialTick) * 36.0f % 360f;
            pose.pushPose();
            pose.translate(0.5, 14.0 / 16.0, 8.0 / 16.0);
            pose.mulPose(Axis.XP.rotationDegrees(angle));
            pose.translate(-0.5, -14.0 / 16.0, -8.0 / 16.0);
            renderBakedModel(SAWMILL_BLADE, state, pose, buffers, light, overlay);
            pose.popPose();
        } else if (machine instanceof RollingMillBlockEntity) {
            // Two rollers one above the other, turning against each other so they pull the ingot towards the output
            float angle = ((gameTime % 3600) + partialTick) * 14.0f % 360f;
            for (int i = 0; i < 2; i++) {
                double dy = i == 0 ? 0.0 : ROLLER_GAP / 16.0;
                pose.pushPose();
                pose.translate(0.5, ROLLER_Y / 16.0 + dy, 8.0 / 16.0);
                pose.mulPose(Axis.XP.rotationDegrees(i == 0 ? -angle : angle));
                pose.translate(-0.5, -ROLLER_Y / 16.0, -8.0 / 16.0);
                renderBakedModel(ROLLING_MILL_ROLLER, state, pose, buffers, light, overlay);
                pose.popPose();
            }
        } else if (machine instanceof PressBlockEntity) {
            // Slow lift, short hold, fast drop, short rest on the plate; one stroke per second
            float p = ((gameTime % 20) + partialTick) / 20.0f;
            float down = p < 0.5f ? 1.0f - p / 0.5f : (p < 0.7f ? 0.0f : (p < 0.8f ? (p - 0.7f) / 0.1f : 1.0f));
            pose.pushPose();
            pose.translate(0.0, -down * HAMMER_STROKE / 16.0, 0.0);
            renderBakedModel(PRESS_HAMMER, state, pose, buffers, light, overlay);
            pose.popPose();
        } else if (machine instanceof AssemblerBlockEntity) {
            // The arm slides along the rails and the clamp dips twice per pass; one pass every 2 seconds
            float p = ((gameTime % 40) + partialTick) / 40.0f;
            double slide = Math.sin(p * Math.PI * 2.0) * ARM_SLIDE / 16.0;
            double dip = Math.max(0.0, Math.sin(p * Math.PI * 4.0)) * ARM_DIP / 16.0;
            pose.pushPose();
            pose.translate(0.0, -dip, slide);
            renderBakedModel(ASSEMBLER_ARM, state, pose, buffers, light, overlay);
            pose.popPose();
        }

        pose.popPose();
    }

    private void renderBakedModel(ModelResourceLocation loc, BlockState state, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(loc);
        if (model == null) return;
        List<BakedQuad> quads = quadCache.computeIfAbsent(model, m -> {
            List<BakedQuad> out = new ArrayList<>();
            for (Direction side : SIDES) {
                random.setSeed(42L);
                out.addAll(m.getQuads(state, side, random, net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null));
            }
            return List.copyOf(out);
        });
        VertexConsumer vc = buffers.getBuffer(RenderType.cutout());
        PoseStack.Pose last = pose.last();
        for (BakedQuad quad : quads) {
            vc.putBulkData(last, quad, 1f, 1f, 1f, 1f, light, overlay);
        }
    }

    private void renderLabels(T machine, PoseStack pose, MultiBufferSource buffers, int light) {
        double y = 2.05;
        float scale = FloatingText.labelScale(machine.getBlockPos());

        if (!machine.isWaterPowered()) {
            Component label = Component.translatable("message.holeydigsite.machine.no_water").withStyle(ChatFormatting.RED);
            FloatingText.draw(pose, buffers, label, 0.5, y, 0.5, scale, light);
            y += 0.22;
        } else if (machine.isBufferFull()) {
            Component label = Component.translatable("message.holeydigsite.machine.buffer_full").withStyle(ChatFormatting.YELLOW);
            FloatingText.draw(pose, buffers, label, 0.5, y, 0.5, scale, light);
            y += 0.22;
        }

        if (machine instanceof PressBlockEntity press) {
            boolean nails = "nails".equalsIgnoreCase(press.mode());
            String key = nails ? "message.holeydigsite.press.mode_nails" : "message.holeydigsite.press.mode_bolts";
            FloatingText.draw(pose, buffers, Component.translatable(key).withStyle(ChatFormatting.AQUA), 0.5, y, 0.5, scale, light);
        }

        if (machine instanceof AssemblerBlockEntity assembler) {
            FloatingText.draw(pose, buffers, Component.translatable(assembler.modeMessageKey()).withStyle(ChatFormatting.AQUA), 0.5, y, 0.5, scale, light);
        }

        if (machine instanceof SawmillBlockEntity sawmill) {
            boolean isBeam = "beam".equalsIgnoreCase(sawmill.mode());
            String key = isBeam ? "message.holeydigsite.sawmill.mode_beam" : "message.holeydigsite.sawmill.mode_pit_prop";
            Component modeLabel = Component.translatable(key).withStyle(ChatFormatting.AQUA);
            FloatingText.draw(pose, buffers, modeLabel, 0.5, y, 0.5, scale, light);
        }
    }
}
