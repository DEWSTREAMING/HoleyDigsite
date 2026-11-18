package com.holeydigsite.devtest;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.belt.ClumpBeltBlock;
import com.holeydigsite.belt.ClumpBeltBlockEntity;
import com.holeydigsite.drill.DrillStatus;
import com.holeydigsite.drill.MiningDrillBlock;
import com.holeydigsite.forge.CrucibleBlock;
import com.holeydigsite.forge.CrucibleBlockEntity;
import com.holeydigsite.forge.ForgeBlock;
import com.holeydigsite.forge.MoldBlock;
import com.holeydigsite.machine.WaterProcessingBlock;
import com.holeydigsite.sluice.SluiceStatus;
import com.holeydigsite.ledger.LedgerData;
import com.holeydigsite.ledger.ModAttachments;
import com.holeydigsite.power.WaterIntakeBlock;
import com.holeydigsite.power.WaterNetworks;
import com.holeydigsite.registry.ModBlocks;
import com.holeydigsite.registry.ModItems;
import com.holeydigsite.shop.PadBlockEntity;
import com.holeydigsite.sluice.SluiceBoxBlock;
import com.holeydigsite.sluice.SluiceBoxBlockEntity;
import com.holeydigsite.tier.DirtTier;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * FPS bench (dev only, run by {@code tools/fps_bench.py}, {@code -Dholeydigsite.bench=true}). Builds a big factory in a
 * void world (belt loops full of items, blocked belt lines, drills, sluices, pads), then for every graphics mode and
 * camera view waits for the chunks, times frames for a few seconds and writes {@code bench_result.json} in the game
 * directory. Works on builds without the graphics setting too (then it measures one mode, "default").
 */
@EventBusSubscriber(modid = HoleyDigsite.MODID, value = Dist.CLIENT)
public final class FpsBench {
    private FpsBench() {}

    private static final boolean ON = Boolean.getBoolean("holeydigsite.bench");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final BlockPos O = new BlockPos(0, 100, 0);
    private static final int LOOPS = 12;
    private static final int LOOP_LEN = 20;
    private static final int LINES = 6;
    private static final int LINE_LEN = 16;
    private static final long MEASURE_NANOS = 8_000_000_000L;

    private record View(String id, double[] eye, double[] target) {}

    /** Overview from above the corner, standing beside one loop, and looking away into the void as a baseline. */
    private static final List<View> VIEWS = List.of(
            new View("overview", new double[]{-6, 118, -6}, new double[]{14, 100, 24}),
            new View("close", new double[]{10, 103.6, -3}, new double[]{10, 100, 6}),
            new View("far", new double[]{-40, 112, 18}, new double[]{12, 100, 22}),
            new View("void", new double[]{-6, 118, -6}, new double[]{-60, 130, -60}),
            new View("forges", new double[]{40, 103.2, 7.5}, new double[]{32.4, 100.6, 7.5}),
            new View("water", new double[]{34, 102.8, 22.5}, new double[]{27.5, 100.4, 22.5}));

    private enum Phase { BOOT, WAIT_WORLD, BUILD, FILL, APPLY, SETTLE, MEASURE, FINISH, DONE }

    private static Phase phase = Phase.BOOT;
    private static int wait;
    private static int titleWait;
    private static volatile boolean serverDone;
    private static volatile Throwable serverError;
    private static final List<BlockPos> loopBelts = new ArrayList<>();
    private static final List<String> modes = new ArrayList<>();
    private static int caseIndex = -1;
    private static long lastFrame;
    private static long measureStart;
    private static final List<Long> frames = new ArrayList<>();
    private static final List<Long> serverTicks = new ArrayList<>();
    private static final List<Long> clientTicks = new ArrayList<>();
    private static long tickStart;
    private static final JsonArray results = new JsonArray();
    private static String error;
    private static double atlasAnimMs = -1;

    // ------------------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) {
        if (!ON || phase != Phase.MEASURE) {
            return;
        }
        long now = System.nanoTime();
        if (lastFrame != 0) {
            frames.add(now - lastFrame);
        }
        lastFrame = now;
    }

    @SubscribeEvent
    public static void onClientTickStart(ClientTickEvent.Pre event) {
        if (ON && phase == Phase.MEASURE) {
            tickStart = System.nanoTime();
        }
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onClientTickEnd(ClientTickEvent.Post event) {
        if (ON && phase == Phase.MEASURE && tickStart != 0) {
            clientTicks.add(System.nanoTime() - tickStart);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!ON || phase == Phase.DONE) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui != null) {
            mc.gui.getChat().clearMessages(true);
        }
        mc.getToasts().clear();
        if (phase.ordinal() >= Phase.BUILD.ordinal() && phase != Phase.FINISH) {
            // the Field Guide opens on a first join; menus blur the world and can pause the game
            if (mc.screen != null) {
                mc.setScreen(null);
            }
            mc.options.hideGui = true;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        try {
            switch (phase) {
                case BOOT -> boot(mc);
                case WAIT_WORLD -> waitWorld(mc);
                case BUILD -> build(mc);
                case FILL -> fill(mc);
                case APPLY -> apply(mc);
                case SETTLE -> settle(mc);
                case MEASURE -> measure(mc);
                case FINISH -> finish(mc);
                default -> {}
            }
        } catch (Throwable t) {
            HoleyDigsite.LOGGER.error("BENCH failed", t);
            error = t.toString();
            phase = Phase.FINISH;
        }
    }

    // ------------------------------------------------------------------------------------------------

    private static void boot(Minecraft mc) {
        if (!(mc.screen instanceof TitleScreen) && (mc.screen == null || mc.level != null || ++titleWait <= 120)) {
            return;
        }
        mc.options.renderDistance().set(12);
        mc.options.simulationDistance().set(12);
        mc.options.enableVsync().set(false);
        mc.options.framerateLimit().set(260);
        mc.options.cloudStatus().set(CloudStatus.OFF);
        mc.options.particles().set(ParticleStatus.ALL);
        mc.options.bobView().set(false);
        mc.options.chatVisibility().set(ChatVisiblity.HIDDEN);
        mc.options.tutorialStep = TutorialSteps.NONE;
        mc.options.onboardAccessibility = false;
        mc.options.pauseOnLostFocus = false;
        long win = mc.getWindow().getWindow();
        if (win != 0L) {
            GLFW.glfwSetWindowPos(win, 40, 40);
            GLFW.glfwSetWindowSize(win, 1600, 900);
        }
        modes.addAll(graphicsModes());
        measureAtlas(mc);
        if (Files.exists(mc.gameDirectory.toPath().resolve("bench_atlas_only"))) {
            phase = Phase.FINISH;
            return;
        }
        LevelSettings settings = new LevelSettings("bench", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel("bench_" + System.currentTimeMillis(), settings,
                new WorldOptions(1L, false, false), reg -> {
                    WorldDimensions dims = reg.registryOrThrow(Registries.WORLD_PRESET)
                            .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions();
                    if (dims.overworld() instanceof FlatLevelSource flat) {
                        flat.settings().getLayersInfo().clear();
                        flat.settings().getLayersInfo().add(new FlatLayerInfo(1, Blocks.AIR));
                        flat.settings().updateLayers();
                    }
                    return dims;
                }, mc.screen);
        phase = Phase.WAIT_WORLD;
    }

    /** Cost of one tick of block atlas animations, averaged over 200 ticks after 40 to warm up. */
    private static void measureAtlas(Minecraft mc) {
        var atlas = mc.getModelManager().getAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);
        for (int i = 0; i < 40; i++) {
            atlas.cycleAnimationFrames();
        }
        long t0 = System.nanoTime();
        for (int i = 0; i < 200; i++) {
            atlas.cycleAnimationFrames();
        }
        atlasAnimMs = Math.round((System.nanoTime() - t0) / 200.0 / 1e4) / 100.0;
    }

    private static void waitWorld(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.level == null || mc.player == null || server == null || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        onServer(server, (level, sp) -> {
            GameRules rules = level.getGameRules();
            rules.getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
            rules.getRule(GameRules.RULE_RANDOMTICKING).set(0, server);
            level.setDayTime(6000L);
            LedgerData data = sp.getData(ModAttachments.LEDGER_DATA);
            data.setStarterGiven(true);
            data.setStarterBedGiven(true);
            data.setStarterFieldGuideGiven(true);
            data.setFieldGuideOpened(true);
            sp.getInventory().clearContent();
            sp.setGameMode(GameType.SPECTATOR);
            sp.teleportTo(level, -6, 118, -6, 0, 30);
        });
        wait = 40;
        phase = Phase.BUILD;
    }

    private static void build(Minecraft mc) {
        if (!serverDone) {
            return;
        }
        onServer(mc.getSingleplayerServer(), FpsBench::buildFactory);
        wait = 20;
        phase = Phase.FILL;
        caseIndex = -400; // fill ticks counted up to 0
    }

    private static void fill(Minecraft mc) {
        if (!serverDone) {
            return;
        }
        if (serverError != null) {
            throw new IllegalStateException("build failed", serverError);
        }
        if (caseIndex < -1) {
            caseIndex++;
            MinecraftServer server = mc.getSingleplayerServer();
            server.execute(() -> topUp(server.overworld()));
            return;
        }
        caseIndex = -1;
        phase = Phase.APPLY;
    }

    private static int caseCount() {
        return modes.size() * VIEWS.size();
    }

    private static void apply(Minecraft mc) {
        caseIndex++;
        if (caseIndex >= caseCount()) {
            phase = Phase.FINISH;
            return;
        }
        String mode = modes.get(caseIndex / VIEWS.size());
        View view = VIEWS.get(caseIndex % VIEWS.size());
        setGraphicsMode(mode);
        double dx = view.target[0] - view.eye[0], dy = view.target[1] - view.eye[1], dz = view.target[2] - view.eye[2];
        float yaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)));
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
        onServer(mc.getSingleplayerServer(), (level, sp) ->
                sp.teleportTo(level, view.eye[0], view.eye[1] - sp.getEyeHeight(), view.eye[2], yaw, pitch));
        wait = 40;
        phase = Phase.SETTLE;
    }

    private static void settle(Minecraft mc) {
        if (!serverDone || mc.getOverlay() != null || !mc.levelRenderer.hasRenderedAllSections()) {
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        server.execute(() -> topUp(server.overworld()));
        frames.clear();
        serverTicks.clear();
        clientTicks.clear();
        tickStart = 0;
        lastFrame = 0;
        measureStart = System.nanoTime();
        phase = Phase.MEASURE;
    }

    private static boolean coolPhase;
    private static int measureTicks;

    /** Every 100 ticks the odd molds go hot for two ticks and then solid again, so a fresh ingot is always cooling in view. */
    private static void recast(MinecraftServer server, boolean hot) {
        server.execute(() -> {
            ServerLevel l = server.overworld();
            coolPhase = hot;
            for (int i = 1; i < 6; i += 2) {
                BlockPos mold = O.offset(LOOP_LEN + 12, 0, i * 3);
                BlockState m = l.getBlockState(mold);
                if (m.hasProperty(MoldBlock.SOLID)) {
                    l.setBlock(mold, m.setValue(MoldBlock.SOLID, !hot), 3);
                }
            }
        });
    }

    private static void measure(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        measureTicks++;
        if (measureTicks % 100 == 1) {
            recast(server, true);
        } else if (measureTicks % 100 == 3) {
            recast(server, false);
        }
        serverTicks.add(server.getAverageTickTimeNanos());
        if (System.nanoTime() - measureStart < MEASURE_NANOS) {
            return;
        }
        server.execute(() -> topUp(server.overworld()));
        String mode = modes.get(caseIndex / VIEWS.size());
        View view = VIEWS.get(caseIndex % VIEWS.size());
        long[] f = frames.stream().mapToLong(Long::longValue).sorted().toArray();
        JsonObject r = new JsonObject();
        r.addProperty("mode", mode);
        r.addProperty("view", view.id);
        r.addProperty("frames", f.length);
        if (f.length > 0) {
            double total = Arrays.stream(f).sum() / 1e9;
            r.addProperty("avg_fps", round(f.length / total));
            r.addProperty("avg_ms", round(Arrays.stream(f).average().orElse(0) / 1e6));
            r.addProperty("p99_ms", round(f[Math.min(f.length - 1, (int) (f.length * 0.99))] / 1e6));
            int lowCount = Math.max(1, f.length / 100);
            double lowAvg = Arrays.stream(f, f.length - lowCount, f.length).average().orElse(0);
            r.addProperty("low1_fps", round(1e9 / lowAvg));
        }
        long[] ct = clientTicks.stream().mapToLong(Long::longValue).sorted().toArray();
        if (ct.length > 0) {
            r.addProperty("client_tick_ms", round(Arrays.stream(ct).average().orElse(0) / 1e6));
            r.addProperty("client_tick_max_ms", round(ct[ct.length - 1] / 1e6));
        }
        r.addProperty("server_mspt", round(serverTicks.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6));
        r.addProperty("potato_pack", mc.getResourcePackRepository().getSelectedIds().stream().anyMatch(id -> id.endsWith(":potato")));
        results.add(r);
        if (!view.id.equals("void")) {
            Path shots = mc.gameDirectory.toPath().resolve("bench_shots");
            try {
                Files.createDirectories(shots);
                try (com.mojang.blaze3d.platform.NativeImage img = net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                    img.writeToFile(shots.resolve(mode.toLowerCase(java.util.Locale.ROOT) + "_" + view.id + ".png"));
                }
            } catch (IOException e) {
                HoleyDigsite.LOGGER.warn("BENCH screenshot failed", e);
            }
        }
        HoleyDigsite.LOGGER.info("BENCH {} {}: {}", mode, view.id, r);
        phase = Phase.APPLY;
    }

    private static void finish(Minecraft mc) {
        phase = Phase.DONE;
        JsonObject out = new JsonObject();
        out.addProperty("version", modVersion());
        out.addProperty("gpu", com.mojang.blaze3d.platform.GlUtil.getRenderer());
        out.addProperty("cpu", com.mojang.blaze3d.platform.GlUtil.getCpuInfo());
        out.addProperty("window", mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
        out.addProperty("block_atlas_animation_ms_per_tick", atlasAnimMs);
        out.addProperty("belts_in_loops", loopBelts.size());
        out.addProperty("belts_blocked", LINES * LINE_LEN);
        if (error != null) {
            out.addProperty("error", error);
        }
        out.add("results", results);
        try {
            Files.writeString(mc.gameDirectory.toPath().resolve("bench_result.json"), GSON.toJson(out), StandardCharsets.UTF_8);
        } catch (IOException e) {
            HoleyDigsite.LOGGER.error("BENCH cannot write result", e);
        }
        HoleyDigsite.LOGGER.info("BENCH DONE, {} cases", results.size());
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(30_000L);
            } catch (InterruptedException e) {
                return;
            }
            Runtime.getRuntime().halt(0);
        }, "bench-shutdown-watchdog");
        t.setDaemon(true);
        t.start();
        mc.stop();
    }

    // ------------------------------------------------------------------------------------------------
    // Scene
    // ------------------------------------------------------------------------------------------------

    private interface ServerJob {
        void run(ServerLevel level, ServerPlayer sp) throws Exception;
    }

    private static void onServer(MinecraftServer server, ServerJob job) {
        serverDone = false;
        serverError = null;
        server.execute(() -> {
            try {
                job.run(server.overworld(), server.getPlayerList().getPlayers().get(0));
            } catch (Throwable t) {
                serverError = t;
            } finally {
                serverDone = true;
            }
        });
    }

    private static void set(ServerLevel l, BlockPos p, BlockState s) {
        l.setBlock(p, s, 3);
    }

    private static BlockState belt(Direction facing) {
        return ModBlocks.CLUMP_BELT.get().defaultBlockState().setValue(ClumpBeltBlock.FACING, facing);
    }

    /** Stone floor under the whole factory with a water intake under the given belt. */
    private static void intakeUnder(ServerLevel l, BlockPos beltPos, List<BlockPos> anchors) {
        BlockPos in = beltPos.below();
        set(l, in, ModBlocks.WATER_INTAKE.get().defaultBlockState().setValue(WaterIntakeBlock.WATERLOGGED, true));
        anchors.add(in);
    }

    private static void buildFactory(ServerLevel l, ServerPlayer sp) {
        List<BlockPos> anchors = new ArrayList<>();
        int depth = LOOPS * 3 + LINES * 2 + 12;
        for (int x = -2; x <= LOOP_LEN + 14; x++) {
            for (int z = -2; z <= depth; z++) {
                set(l, O.offset(x, -1, z), Blocks.STONE_BRICKS.defaultBlockState());
                set(l, O.offset(x, -2, z), Blocks.STONE.defaultBlockState());
            }
        }
        // Belt loops, two belts wide, each row three blocks apart
        for (int i = 0; i < LOOPS; i++) {
            int z0 = i * 3;
            for (int x = 0; x < LOOP_LEN; x++) {
                BlockPos a = O.offset(x, 0, z0), b = O.offset(x, 0, z0 + 1);
                Direction top = x == LOOP_LEN - 1 ? Direction.SOUTH : Direction.EAST;
                Direction bottom = x == 0 ? Direction.NORTH : Direction.WEST;
                set(l, a, belt(top));
                set(l, b, belt(bottom));
                loopBelts.add(a);
                loopBelts.add(b);
            }
            intakeUnder(l, O.offset(0, 0, z0), anchors);
        }
        // Lines that run into a wall, so their belts back up and sit BLOCKED
        int lz = LOOPS * 3 + 2;
        for (int i = 0; i < LINES; i++) {
            int z = lz + i * 2;
            for (int x = 0; x < LINE_LEN; x++) {
                set(l, O.offset(x, 0, z), belt(Direction.EAST));
            }
            set(l, O.offset(LINE_LEN, 0, z), Blocks.STONE_BRICK_WALL.defaultBlockState());
            intakeUnder(l, O.offset(0, 0, z), anchors);
        }
        // A row of drills, sluices with full trays and pads with items, east of the loops
        ItemStack[] finds = {new ItemStack(ModItems.FOLKIRON_CHUNK_LARGE.get()), new ItemStack(ModItems.GOLDCHRO_CHUNK_MEDIUM.get()),
                new ItemStack(ModItems.UNCUT_RUBY_MEDIUM.get()), new ItemStack(ModItems.FOLKIRON_INGOT.get())};
        for (int i = 0; i < LOOPS; i++) {
            int z = i * 3;
            BlockPos drill = O.offset(LOOP_LEN + 3, 0, z);
            set(l, drill.below(), ModBlocks.DIRTROCK.get().defaultBlockState());
            set(l, drill, ModBlocks.MINING_DRILL.get().defaultBlockState().setValue(MiningDrillBlock.FACING, Direction.EAST));
            BlockPos sluice = O.offset(LOOP_LEN + 6, 0, z);
            set(l, sluice, ModBlocks.SLUICE_BOX.get().defaultBlockState().setValue(SluiceBoxBlock.FACING, Direction.EAST));
            if (l.getBlockEntity(sluice) instanceof SluiceBoxBlockEntity s) {
                s.addClumps(SluiceBoxBlockEntity.MAX_QUEUE);
                for (ItemStack f : finds) {
                    s.addToTray(f.copyWithCount(3));
                }
            }
            BlockPos pad = O.offset(LOOP_LEN + 9, 0, z);
            set(l, pad, ModBlocks.SELL_PAD.get().defaultBlockState());
            if (l.getBlockEntity(pad) instanceof PadBlockEntity p) {
                p.insert(finds[i % finds.length].copyWithCount(4));
            }
        }
        // Forges with crucibles and molds, and one of each water machine, further east
        for (int i = 0; i < LOOPS; i++) {
            int z = i * 3;
            BlockPos at = O.offset(LOOP_LEN + 11, 0, z);
            if (i < 6) {
                set(l, at, ModBlocks.FORGE.get().defaultBlockState().setValue(ForgeBlock.FACING, Direction.EAST));
                set(l, at.above(), ModBlocks.CRUCIBLE.get().defaultBlockState().setValue(CrucibleBlock.FACING, Direction.EAST));
                if (l.getBlockEntity(at.above()) instanceof CrucibleBlockEntity c) {
                    c.setContents(HoleyDigsite.id("folkiron"), 0, 40);
                }
                set(l, at.east(), ModBlocks.MOLD.get().defaultBlockState());
            } else {
                Block machine = switch (i % 3) {
                    case 0 -> ModBlocks.THRESHING_DRUM.get();
                    case 1 -> ModBlocks.ROPE_MACHINE.get();
                    default -> ModBlocks.SAWMILL.get();
                };
                set(l, at, machine.defaultBlockState().setValue(WaterProcessingBlock.FACING, Direction.EAST));
            }
        }
        for (BlockPos p : BlockPos.betweenClosed(O.offset(-2, -1, -2), O.offset(LOOP_LEN + 14, 1, depth))) {
            BlockState s = l.getBlockState(p);
            if (!s.isAir()) {
                l.setBlock(p, Block.updateFromNeighbourShapes(s, l, p), 3);
            }
        }
        for (BlockPos a : anchors) {
            WaterNetworks.recompute(l, java.util.Set.of(a.immutable()));
        }
        HoleyDigsite.LOGGER.info("BENCH factory: {} loop belts, {} blocked belts", loopBelts.size(), LINES * LINE_LEN);
    }

    /** Forces the working looks on, so the particle code of every machine is in the measurement. */
    private static void showStates(ServerLevel l) {
        for (int i = 0; i < LOOPS; i++) {
            int z = i * 3;
            BlockPos at = O.offset(LOOP_LEN + 11, 0, z);
            BlockState s = l.getBlockState(at);
            if (s.hasProperty(ForgeBlock.LIT) && !s.getValue(ForgeBlock.LIT)) {
                l.setBlock(at, s.setValue(ForgeBlock.LIT, true), 3);
            }
            if (s.hasProperty(WaterProcessingBlock.WORKING) && !s.getValue(WaterProcessingBlock.WORKING)) {
                l.setBlock(at, s.setValue(WaterProcessingBlock.WORKING, true), 3);
            }
            BlockState c = l.getBlockState(at.above());
            if (c.hasProperty(CrucibleBlock.HEATED) && (!c.getValue(CrucibleBlock.HEATED) || c.getValue(CrucibleBlock.FILL) < 2)) {
                l.setBlock(at.above(), c.setValue(CrucibleBlock.HEATED, true).setValue(CrucibleBlock.FILL, 3), 3);
            }
            if (i < 6 && i % 2 == 0 && c.hasProperty(CrucibleBlock.TIPPING) && !l.getBlockState(at.above()).getValue(CrucibleBlock.TIPPING)) {
                l.setBlock(at.above(), l.getBlockState(at.above()).setValue(CrucibleBlock.TIPPING, true), 3);
            }
            BlockPos mold = at.east();
            BlockState m = l.getBlockState(mold);
            if (m.hasProperty(MoldBlock.LEVEL) && (m.getValue(MoldBlock.LEVEL) < 2 || m.getValue(MoldBlock.METAL) == com.holeydigsite.forge.MoltenMetal.NONE)) {
                m = m.setValue(MoldBlock.LEVEL, 2).setValue(MoldBlock.METAL, com.holeydigsite.forge.MoltenMetal.FOLKIRON);
                l.setBlock(mold, m, 3);
            }
            if (i < 6 && i % 2 == 1 && m.hasProperty(MoldBlock.SOLID) && !m.getValue(MoldBlock.SOLID) && !coolPhase) {
                l.setBlock(mold, l.getBlockState(mold).setValue(MoldBlock.SOLID, true), 3);
            }
            BlockPos sluice = O.offset(LOOP_LEN + 6, 0, z);
            BlockState sl = l.getBlockState(sluice);
            if (sl.hasProperty(SluiceBoxBlock.STATUS) && sl.getValue(SluiceBoxBlock.STATUS) != SluiceStatus.WORKING) {
                l.setBlock(sluice, sl.setValue(SluiceBoxBlock.STATUS, SluiceStatus.WORKING), 3);
            }
            BlockPos drill = O.offset(LOOP_LEN + 3, 0, z);
            BlockState d = l.getBlockState(drill);
            if (d.hasProperty(MiningDrillBlock.STATUS) && d.getValue(MiningDrillBlock.STATUS) != DrillStatus.WORKING) {
                l.setBlock(drill, d.setValue(MiningDrillBlock.STATUS, DrillStatus.WORKING), 3);
            }
        }
    }

    /** Keeps every loop belt carrying about three items and the blocked lines full. */
    private static void topUp(ServerLevel l) {
        showStates(l);
        ItemStack[] kinds = {DirtTier.clumps(1, 1), DirtTier.clumps(3, 1), new ItemStack(ModItems.FOLKIRON_CHUNK_LARGE.get()),
                new ItemStack(ModItems.GOLDCHRO_CHUNK_MEDIUM.get()), new ItemStack(ModItems.UNCUT_RUBY_MEDIUM.get()),
                new ItemStack(ModItems.GOLDCHRO_INGOT.get())};
        int i = 0;
        for (BlockPos p : loopBelts) {
            if (l.getBlockEntity(p) instanceof ClumpBeltBlockEntity b && b.clumpCount() < 3) {
                b.insertByPlayer(kinds[i % kinds.length], 1);
            }
            i++;
        }
        int lz = LOOPS * 3 + 2;
        for (int line = 0; line < LINES; line++) {
            if (l.getBlockEntity(O.offset(0, 0, lz + line * 2)) instanceof ClumpBeltBlockEntity b) {
                b.insertByPlayer(kinds[line % kinds.length], 1);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------
    // Graphics setting, looked up by name so the bench also runs on builds that don't have it
    // ------------------------------------------------------------------------------------------------

    private static List<String> graphicsModes() {
        try {
            Class<?> mode = Class.forName("com.holeydigsite.util.GraphicsConfig$Mode");
            List<String> out = new ArrayList<>();
            for (Object c : mode.getEnumConstants()) {
                out.add(((Enum<?>) c).name());
            }
            return out;
        } catch (ClassNotFoundException e) {
            return List.of("default");
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setGraphicsMode(String name) {
        if (name.equals("default")) {
            return;
        }
        try {
            Class<?> cfg = Class.forName("com.holeydigsite.util.GraphicsConfig");
            Class mode = Class.forName("com.holeydigsite.util.GraphicsConfig$Mode");
            ModConfigSpec.ConfigValue<Object> value = (ModConfigSpec.ConfigValue<Object>) cfg.getField("GRAPHICS").get(null);
            value.set(Enum.valueOf(mode, name));
            Class.forName("com.holeydigsite.client.PotatoTextures").getMethod("sync").invoke(null);
        } catch (ClassNotFoundException e) {
            HoleyDigsite.LOGGER.info("BENCH no Potato texture pack in this build");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static double round(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private static String modVersion() {
        return net.neoforged.fml.ModList.get().getModContainerById(HoleyDigsite.MODID)
                .map(c -> c.getModInfo().getVersion().toString()).orElse("unknown");
    }
}
