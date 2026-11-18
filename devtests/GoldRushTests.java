package com.holeydigsite.devtest;

import com.holeydigsite.HoleyDigsite;
import com.holeydigsite.crate.CrateBlock;
import com.holeydigsite.crate.CrateDefs;
import com.holeydigsite.crate.CrateFinds;
import com.holeydigsite.crate.CrateRolls;
import com.holeydigsite.ledger.LedgerData;
import com.holeydigsite.registry.ModBlocks;
import com.holeydigsite.registry.ModItems;
import com.holeydigsite.rush.GoldRush;
import com.holeydigsite.rush.GoldRushData;
import com.holeydigsite.rush.GoldRushDefs;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/** Gold Rush: raised find chances, the first crate guarantee, rush odds and finds, commands, schedule, saved state, tooltip. */
@GameTestHolder(HoleyDigsite.MODID)
@PrefixGameTestTemplate(false)
public class GoldRushTests {
    private static final ZoneId UTC = ZoneId.of("UTC");

    private static void check(GameTestHelper h, boolean cond, String msg) {
        if (!cond) h.fail(msg);
    }

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        LedgerData.get(p).resetAll();
        LedgerData.get(p).setCratesOn(true);
        LedgerData.get(p).setFirstCrateDone(true);
        return p;
    }

    private static void reset(MinecraftServer server) {
        GoldRush.setClockForTest(null);
        GoldRush.setScheduleForTest(null);
        GoldRush.setZoneForTest(null);
        GoldRush.stop(server);
    }

    private static long at(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, UTC).toInstant().toEpochMilli();
    }

    private static int hits(GameTestHelper h, ServerPlayer p, String source, int n) {
        BlockPos at = h.absolutePos(new BlockPos(2, 1, 2));
        int hits = 0;
        for (int i = 0; i < n; i++) if (!CrateFinds.roll(h.getLevel(), at, source, p).isEmpty()) hits++;
        return hits;
    }

    @GameTest(template = "empty_long")
    public static void findTablesAreRaised(GameTestHelper h) {
        for (String id : List.of("prospector_crate", "goldfields_crate", "outback_crate")) {
            CrateDefs.CrateTier t = CrateDefs.tier(id);
            check(h, t != null && t.findOneIn("pan") == 1333 && t.findOneIn("sluice") == 960 && t.findOneIn("drill") == 960
                    && t.findOneIn("shovel") == 2000, id + " finds");
        }
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void firstCrateGuaranteeComesOnce(GameTestHelper h) {
        ServerPlayer p = player(h);
        LedgerData d = LedgerData.get(p);
        d.setFirstCrateDone(false);
        long limit = GoldRushDefs.get().firstCrateRolls();
        BlockPos at = h.absolutePos(new BlockPos(2, 1, 2));
        boolean found = false;
        for (long i = 0; i <= limit && !found; i++) found = !CrateFinds.roll(h.getLevel(), at, "pan", p).isEmpty();
        check(h, found && d.firstCrateDone(), "a crate by roll " + (limit + 1) + ", found " + found);
        check(h, d.findRolls() <= limit + 1, "the guarantee came by the limit: " + d.findRolls());
        int later = hits(h, p, "pan", 2000);
        check(h, later <= 12, "no more guarantees: " + later);
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void oldPlayersAreNotGuaranteed(GameTestHelper h) {
        ServerPlayer p = player(h);
        LedgerData d = LedgerData.get(p);
        d.setFirstCrateDone(true);
        for (int i = 0; i < 5000; i++) d.addFindRoll();
        int n = hits(h, p, "pan", 1000);
        check(h, n <= 8, "old player, finds at the normal rate: " + n);
        CompoundTag tag = new CompoundTag();
        ListTag coll = new ListTag();
        coll.add(StringTag.valueOf("prospector_crate/skin:rustic"));
        tag.put("Collected", coll);
        LedgerData withCrate = new LedgerData();
        withCrate.deserializeNBT(h.getLevel().registryAccess(), tag);
        check(h, withCrate.firstCrateDone(), "collection items mean done");
        LedgerData fresh = new LedgerData();
        fresh.deserializeNBT(h.getLevel().registryAccess(), new CompoundTag());
        check(h, !fresh.firstCrateDone() && fresh.findRolls() == 0, "new player not done");
        CompoundTag saved = fresh.serializeNBT(h.getLevel().registryAccess());
        saved.putLong("FindRolls", 77);
        LedgerData again = new LedgerData();
        again.deserializeNBT(h.getLevel().registryAccess(), saved);
        check(h, again.findRolls() == 77, "roll counter saved");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void rushOdds(GameTestHelper h) {
        GoldRushDefs.Def def = GoldRushDefs.get();
        CrateDefs.CrateTier p = CrateDefs.tier("prospector_crate").rushed(def.epicMultiplier(), def.legendaryMultiplier());
        check(h, Math.abs(p.percent("epic") - 6) < 1e-9 && Math.abs(p.percent("legendary") - 2) < 1e-9
                && Math.abs(p.percent("rare") - 16) < 1e-9 && Math.abs(p.percent("common") - 76) < 1e-9, "prospector 76/16/6/2");
        CrateDefs.CrateTier g = CrateDefs.tier("goldfields_crate").rushed(def.epicMultiplier(), def.legendaryMultiplier());
        check(h, Math.abs(g.percent("epic") - 8) < 1e-9 && g.percent("legendary") == 0 && Math.abs(g.percent("common") - 76) < 1e-9, "goldfields has no legendary");
        RandomSource r = RandomSource.create(7);
        int n = 200000, normalLeg = 0, rushLeg = 0;
        CrateDefs.CrateTier base = CrateDefs.tier("prospector_crate");
        for (int i = 0; i < n; i++) {
            if ("legendary".equals(CrateRolls.roll(base, r, false).rolledRarity())) normalLeg++;
            if ("legendary".equals(CrateRolls.roll(base, r, true).rolledRarity())) rushLeg++;
        }
        check(h, normalLeg > 1700 && normalLeg < 2300, "normal legendary about 1%: " + normalLeg);
        check(h, rushLeg > 3500 && rushLeg < 4500, "rush legendary about 2%: " + rushLeg);
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void rushTriplesFindsAndMarksTheCrate(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = player(h);
        try {
            GoldRush.start(server, 30);
            check(h, GoldRush.active(server), "rush runs");
            int n = 300000;
            int hits = hits(h, p, "sluice", n);
            double expected = n * 3 / 960.0;
            check(h, Math.abs(hits - expected) < expected * 0.15, "finds x3: " + hits + " vs " + expected);
            BlockPos at = h.absolutePos(new BlockPos(2, 1, 2));
            ItemStack crate = ItemStack.EMPTY;
            for (int i = 0; i < 20000 && crate.isEmpty(); i++) crate = CrateFinds.roll(h.getLevel(), at, "sluice", p);
            check(h, !crate.isEmpty() && CrateBlock.isRush(crate) && CrateBlock.isLocked(crate), "crate found in a rush is marked");
            GoldRush.stop(server);
            ItemStack plain = ItemStack.EMPTY;
            for (int i = 0; i < 20000 && plain.isEmpty(); i++) plain = CrateFinds.roll(h.getLevel(), at, "sluice", p);
            check(h, !plain.isEmpty() && !CrateBlock.isRush(plain), "a normal find has no mark");
        } finally {
            reset(server);
        }
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void crateSwitchWinsDuringARush(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = player(h);
        LedgerData.get(p).setCratesOn(false);
        try {
            GoldRush.start(server, 30);
            int n = hits(h, p, "sluice", 50000);
            check(h, n == 0, "crates off, no finds in a rush: " + n);
        } finally {
            reset(server);
        }
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void rushCommands(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerPlayer p = player(h);
        CommandSourceStack src = p.createCommandSourceStack().withPermission(2).withSuppressedOutput();
        var cmds = server.getCommands();
        try {
            GoldRush.setClockForTest(() -> 1_000_000_000_000L);
            cmds.performPrefixedCommand(src, "holeydigsite rush start 10");
            check(h, GoldRush.remainingMillis(server, GoldRush.now()) == 10 * 60_000L, "start 10 minutes");
            check(h, GoldRushData.get(server).endsAt() == 1_000_000_000_000L + 600_000L, "end time saved");
            GoldRush.setClockForTest(() -> 1_000_000_000_000L + 4 * 60_000L);
            check(h, GoldRush.remainingMillis(server, GoldRush.now()) == 6 * 60_000L, "status 6 minutes left");
            cmds.performPrefixedCommand(src, "holeydigsite rush status");
            GoldRush.setClockForTest(() -> 1_000_000_000_000L + 11 * 60_000L);
            check(h, !GoldRush.active(server), "over after the time");
            GoldRush.setClockForTest(() -> 1_000_000_000_000L);
            cmds.performPrefixedCommand(src, "holeydigsite rush stop");
            check(h, !GoldRush.active(server), "stop ends it");
            CommandSourceStack low = p.createCommandSourceStack().withPermission(1).withSuppressedOutput();
            cmds.performPrefixedCommand(low, "holeydigsite rush start 10");
            check(h, !GoldRush.active(server), "level 1 cannot start a rush");
        } finally {
            reset(server);
        }
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void scheduleParsing(GameTestHelper h) {
        GoldRush.Window w = GoldRush.parseWindow("SAT 19:00 120");
        check(h, w != null && w.day() == java.time.DayOfWeek.SATURDAY && w.startMinute() == 19 * 60 && w.minutes() == 120, "reads SAT 19:00 120");
        check(h, GoldRush.parseWindow("sun 07:05 30") != null, "lower case day");
        for (String bad : List.of("", "SAT", "SAT 19:00", "FUN 19:00 120", "SAT 25:00 60", "SAT 19:61 60", "SAT 19:00 0", "SAT 19:00 x", "SAT 1900 60")) {
            check(h, GoldRush.parseWindow(bad) == null, "rejects \"" + bad + "\"");
        }
        check(h, GoldRush.parseSchedule(List.of("SAT 19:00 120", "nonsense", "WED 12:00 60")).size() == 2, "bad lines are skipped");
        List<GoldRush.Window> sched = GoldRush.parseSchedule(List.of("SAT 19:00 120"));
        check(h, GoldRush.scheduleRemaining(sched, at(2026, 11, 21, 18, 59), UTC) == 0, "before the window");
        check(h, GoldRush.scheduleRemaining(sched, at(2026, 11, 21, 19, 0), UTC) == 120 * 60_000L, "at the start");
        check(h, GoldRush.scheduleRemaining(sched, at(2026, 11, 21, 20, 30), UTC) == 30 * 60_000L, "half way");
        check(h, GoldRush.scheduleRemaining(sched, at(2026, 11, 21, 21, 0), UTC) == 0, "at the end");
        check(h, GoldRush.scheduleRemaining(sched, at(2026, 11, 28, 19, 30), UTC) == 90 * 60_000L, "next week too");
        List<GoldRush.Window> wrap = GoldRush.parseSchedule(List.of("SUN 23:00 120"));
        check(h, GoldRush.scheduleRemaining(wrap, at(2026, 11, 23, 0, 30), UTC) == 30 * 60_000L, "a window over the week end");
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void scheduledWindowRunsAndStops(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        try {
            GoldRush.setZoneForTest(UTC);
            GoldRush.setScheduleForTest(List.of("SAT 19:00 120"));
            GoldRush.setClockForTest(() -> at(2026, 11, 21, 18, 0));
            check(h, !GoldRush.active(server), "off before the window");
            GoldRush.setClockForTest(() -> at(2026, 11, 21, 19, 30));
            check(h, GoldRush.active(server), "on in the window");
            GoldRush.stop(server);
            check(h, !GoldRush.active(server), "stopped by command");
            GoldRush.setClockForTest(() -> at(2026, 11, 28, 19, 30));
            check(h, GoldRush.active(server), "next week's window is back");
        } finally {
            reset(server);
        }
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void randomRushAndPlayTime(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        try {
            long t0 = 2_000_000_000_000L;
            long[] now = {t0};
            GoldRush.setClockForTest(() -> now[0]);
            GoldRushData d = GoldRushData.get(server);
            GoldRush.touch(server, RandomSource.create(1));
            long before = d.playMillis();
            now[0] = t0 + 5 * 60_000L;
            GoldRush.touch(server, RandomSource.create(1));
            long gain = d.playMillis() - before;
            check(h, gain == 5 * 60_000L, "five minutes of play counted, got " + gain);
            long mark = d.playMillis();
            now[0] = t0 + 60 * 60_000L;
            GoldRush.touch(server, RandomSource.create(1));
            check(h, d.playMillis() == mark, "a long gap is not play time");
            if (!server.isSingleplayer()) {
                check(h, !GoldRush.rollRandom(server, RandomSource.create(1), 1000, 0), "random rushes off at 0");
                check(h, GoldRush.rollRandom(server, RandomSource.create(1), 3_600_000L, 1), "chance 1 starts one");
                check(h, GoldRush.remainingMillis(server, now[0]) == GoldRushDefs.get().randomLengthMinutes() * 60_000L, "60 minutes");
            }
        } finally {
            reset(server);
        }
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void rushSurvivesARestart(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        try {
            long t0 = 3_000_000_000_000L;
            GoldRush.setClockForTest(() -> t0);
            GoldRush.start(server, 45);
            GoldRushData saved = GoldRushData.get(server);
            CompoundTag tag = saved.save(new CompoundTag(), h.getLevel().registryAccess());
            GoldRushData loaded = GoldRushData.load(tag, h.getLevel().registryAccess());
            check(h, loaded.endsAt() == t0 + 45 * 60_000L, "end time kept");
            check(h, GoldRush.remaining(loaded, t0 + 20 * 60_000L) == 25 * 60_000L, "continues after a restart");
            check(h, GoldRush.remaining(loaded, t0 + 50 * 60_000L) == 0, "a rush that ended while down is over");
        } finally {
            reset(server);
        }
        h.succeed();
    }

    @GameTest(template = "empty_long")
    public static void rushTooltipAndPlacement(GameTestHelper h) {
        ItemStack crate = CrateBlock.stack(ModItems.PROSPECTOR_CRATE.get(), true, true);
        check(h, CrateBlock.isRush(crate) && CrateBlock.isLocked(crate), "marked stack");
        List<Component> tip = new ArrayList<>();
        ModBlocks.PROSPECTOR_CRATE.get().appendHoverText(crate, Item.TooltipContext.EMPTY, tip, TooltipFlag.NORMAL);
        boolean line = tip.stream().anyMatch(c -> c.getContents() instanceof TranslatableContents t && t.getKey().equals("tooltip.holeydigsite.crate.rush"));
        check(h, line, "Found in a Gold Rush line");
        List<Component> plainTip = new ArrayList<>();
        ModBlocks.PROSPECTOR_CRATE.get().appendHoverText(CrateBlock.stack(ModItems.PROSPECTOR_CRATE.get(), true), Item.TooltipContext.EMPTY, plainTip,
                TooltipFlag.NORMAL);
        check(h, plainTip.stream().noneMatch(c -> c.getContents() instanceof TranslatableContents t && t.getKey().equals("tooltip.holeydigsite.crate.rush")),
                "no line on a plain crate");
        var state = ModBlocks.PROSPECTOR_CRATE.get().defaultBlockState().setValue(CrateBlock.LOCKED, true).setValue(CrateBlock.RUSH, true);
        ItemStack back = ModBlocks.PROSPECTOR_CRATE.get().getCloneItemStack(h.getLevel(), BlockPos.ZERO, state);
        check(h, CrateBlock.isRush(back) && CrateBlock.isLocked(back), "the mark survives placing and picking up");
        h.succeed();
    }
}
