package com.holeydigsite.forge;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.machine.AssemblerBlock;
import com.holeydigsite.machine.AssemblerBlockEntity;
import com.holeydigsite.machine.PressBlock;
import com.holeydigsite.machine.PressBlockEntity;
import com.holeydigsite.machine.SawmillBlock;
import com.holeydigsite.machine.SawmillBlockEntity;
import com.holeydigsite.machine.WaterProcessingBlock;
import com.holeydigsite.plot.PlotLock;
import com.holeydigsite.site.SiteProtection;
import com.holeydigsite.smith.AnvilRecipes;
import com.holeydigsite.smith.SmithingAnvilBlockEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Handles client to server networking for the recipe radial wheel on the Crafting Forge and Smithing Anvil.
 * The server validates range, plot ownership, workstation state and recipe existence before switching.
 */
@EventBusSubscriber(modid = HoleyDigsite.MODID)
public final class RecipeWheelNetwork {
    private RecipeWheelNetwork() {}

    public record SelectRecipePayload(BlockPos pos, ResourceLocation recipeId) implements CustomPacketPayload {
        public static final Type<SelectRecipePayload> TYPE = new Type<>(HoleyDigsite.id("select_recipe"));
        public static final StreamCodec<ByteBuf, SelectRecipePayload> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, SelectRecipePayload::pos,
                ResourceLocation.STREAM_CODEC, SelectRecipePayload::recipeId,
                SelectRecipePayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The wheel's Cast button: asks the forge at {@code pos} to cast its current recipe. */
    public record CastPayload(BlockPos pos) implements CustomPacketPayload {
        public static final Type<CastPayload> TYPE = new Type<>(HoleyDigsite.id("cast_recipe"));
        public static final StreamCodec<ByteBuf, CastPayload> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, CastPayload::pos,
                CastPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToServer(SelectRecipePayload.TYPE, SelectRecipePayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    handleSelect(sp, payload);
                }
            });
        });
        registrar.playToServer(CastPayload.TYPE, CastPayload.STREAM_CODEC, (payload, ctx) -> {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    handleCast(sp, payload.pos());
                }
            });
        });
    }

    /** Why the forge can't cast right now, or null if it can. The server checks again. */
    @org.jetbrains.annotations.Nullable
    public static Component castProblem(CraftingForgeBlockEntity forge) {
        if (forge.isCasting()) {
            return Component.translatable("screen.holeydigsite.radial.cast_busy");
        }
        if (forge.hasOutput()) {
            return Component.translatable("message.holeydigsite.crafting_forge.output_waiting");
        }
        ForgeRecipes.Entry e = forge.recipe();
        if (e == null) {
            return Component.translatable("message.holeydigsite.crafting_forge.no_recipes");
        }
        net.minecraft.world.level.block.state.BlockState st = forge.getBlockState();
        if (st.hasProperty(CraftingForgeBlock.LIT) && !st.getValue(CraftingForgeBlock.LIT)) {
            return Component.translatable("message.holeydigsite.crafting_forge.unlit");
        }
        CraftingForgeBlockEntity.Missing m = forge.missing(e.recipe());
        if (m != null) {
            return m.metal() != null
                    ? Component.translatable("message.holeydigsite.crafting_forge.needs_metal", m.amount(), Metals.name(m.metal()))
                    : Component.translatable("message.holeydigsite.crafting_forge.needs_part", m.amount(),
                            new net.minecraft.world.item.ItemStack(m.part()).getHoverName());
        }
        return null;
    }

    public static void sendCastToServer(BlockPos pos) {
        PacketDistributor.sendToServer(new CastPayload(pos));
    }

    /** Casts the forge's current recipe if it can, with the same checks and messages as the lever. */
    public static boolean handleCast(ServerPlayer player, BlockPos pos) {
        if (player == null || player.isSpectator() || pos == null) {
            return false;
        }
        Level level = player.level();
        if (!level.isLoaded(pos)
                || player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0
                || PlotLock.access(player, level, pos) != PlotLock.Access.OK
                || !(level.getBlockEntity(pos) instanceof CraftingForgeBlockEntity)) {
            return false;
        }
        return CraftingForgeBlock.tryCast(level, pos, player);
    }

    public static void sendToServer(BlockPos pos, ResourceLocation recipeId) {
        PacketDistributor.sendToServer(new SelectRecipePayload(pos, recipeId));
    }

    public static boolean handleSelect(ServerPlayer player, SelectRecipePayload payload) {
        if (player == null || player.isSpectator() || payload == null || payload.pos() == null || payload.recipeId() == null) {
            return false;
        }
        Level level = player.level();
        BlockPos pos = payload.pos();
        if (!level.isLoaded(pos)) {
            return false;
        }
        if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0) {
            return false;
        }
        if (PlotLock.access(player, level, pos) != PlotLock.Access.OK) {
            return false;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof CraftingForgeBlockEntity forge) {
            if (forge.isCasting() || forge.hasOutput()) {
                return false;
            }
            ForgeRecipes.Entry entry = ForgeRecipes.find(level.registryAccess(), payload.recipeId());
            if (entry == null) {
                return false;
            }
            forge.select(entry.id());
            level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.5F, 1.0F);
            player.displayClientMessage(
                    Component.translatable("message.holeydigsite.crafting_forge.recipe", entry.recipe().name(level.registryAccess()))
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            return true;
        }
        if (be instanceof SmithingAnvilBlockEntity anvil) {
            AnvilRecipes.Entry entry = AnvilRecipes.find(level.registryAccess(), payload.recipeId());
            if (entry == null) {
                return false;
            }
            anvil.select(entry.id());
            level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.5F, 1.0F);
            player.displayClientMessage(
                    Component.translatable("message.holeydigsite.anvil.recipe", entry.recipe().name(level.registryAccess()))
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            return true;
        }
        return selectMachineMode(player, level, pos, be, payload.recipeId());
    }

    private static boolean selectMachineMode(
            ServerPlayer player, Level level, BlockPos pos, @org.jetbrains.annotations.Nullable BlockEntity be, ResourceLocation id) {
        if (!HoleyDigsite.MODID.equals(id.getNamespace())) {
            return false;
        }
        if (SiteProtection.restricted(player) && SiteProtection.isProtected(level, pos)) {
            return false;
        }
        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
        String name = id.getPath();
        if (be instanceof SawmillBlockEntity && state.hasProperty(SawmillBlock.MODE)) {
            SawmillBlock.Mode mode = SawmillBlock.Mode.byName(name);
            if (mode == null) return false;
            WaterProcessingBlock.applyMode(level, pos, state, SawmillBlock.MODE, mode, player, mode.messageKey());
            return true;
        }
        if (be instanceof PressBlockEntity && state.hasProperty(PressBlock.MODE)) {
            PressBlock.Mode mode = PressBlock.Mode.byName(name);
            if (mode == null) return false;
            WaterProcessingBlock.applyMode(level, pos, state, PressBlock.MODE, mode, player, mode.messageKey());
            return true;
        }
        if (be instanceof AssemblerBlockEntity && state.hasProperty(AssemblerBlock.MODE)) {
            AssemblerBlock.Mode mode = AssemblerBlock.Mode.byName(name);
            if (mode == null) return false;
            WaterProcessingBlock.applyMode(level, pos, state, AssemblerBlock.MODE, mode, player, mode.messageKey());
            return true;
        }
        return false;
    }
}
