package com.holeydigsite.rush;

import com.holeydigsite.HoleyDigsite;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Gold Rush: a window when crates turn up more often and good skins are likelier. A rush is a manual, random or single player
 * window saved in {@link GoldRushData}, or a weekly window from the schedule in the config. Whether one runs is worked out from
 * the clock when asked; the only regular work is a check every five seconds that tells the players when it starts and ends.
 */
@EventBusSubscriber(modid = HoleyDigsite.MODID)
public final class GoldRush {
    private GoldRush() {}

    /** A weekly window: day, start minute of the day and length in minutes. */
    public record Window(DayOfWeek day, int startMinute, int minutes) {}

    private static final long MINUTE = 60_000L;
    private static final long WEEK_MINUTES = 7 * 24 * 60;
    /** Longer gaps between two find rolls or logins are not counted as play time. */
    private static final long ACTIVE_GAP = 10 * MINUTE;
    private static final int CHECK_TICKS = 100;

    private static volatile LongSupplier clock = System::currentTimeMillis;
    private static volatile ZoneId zone = ZoneId.systemDefault();
    @Nullable
    private static volatile List<String> scheduleOverride;
    private static List<String> parsedFrom = List.of();
    private static List<Window> parsed = List.of();

    public static long now() {
        return clock.getAsLong();
    }

    public static void setClockForTest(@Nullable LongSupplier c) {
        clock = c == null ? System::currentTimeMillis : c;
    }

    public static void setZoneForTest(@Nullable ZoneId z) {
        zone = z == null ? ZoneId.systemDefault() : z;
    }

    public static void setScheduleForTest(@Nullable List<String> lines) {
        scheduleOverride = lines;
    }

    /** "SAT 19:00 120" to a window; null if it does not read. */
    @Nullable
    public static Window parseWindow(String line) {
        if (line == null) return null;
        String[] p = line.trim().split("\\s+");
        if (p.length != 3) return null;
        DayOfWeek day = switch (p[0].toUpperCase(java.util.Locale.ROOT)) {
            case "MON" -> DayOfWeek.MONDAY;
            case "TUE" -> DayOfWeek.TUESDAY;
            case "WED" -> DayOfWeek.WEDNESDAY;
            case "THU" -> DayOfWeek.THURSDAY;
            case "FRI" -> DayOfWeek.FRIDAY;
            case "SAT" -> DayOfWeek.SATURDAY;
            case "SUN" -> DayOfWeek.SUNDAY;
            default -> null;
        };
        if (day == null) return null;
        String[] hm = p[1].split(":");
        try {
            if (hm.length != 2) return null;
            int h = Integer.parseInt(hm[0]), m = Integer.parseInt(hm[1]);
            int len = Integer.parseInt(p[2]);
            if (h < 0 || h > 23 || m < 0 || m > 59 || len <= 0 || len > WEEK_MINUTES) return null;
            return new Window(day, h * 60 + m, len);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static List<Window> parseSchedule(List<String> lines) {
        List<Window> out = new ArrayList<>();
        for (String line : lines) {
            Window w = parseWindow(line);
            if (w != null) out.add(w);
            else HoleyDigsite.LOGGER.warn("Gold Rush schedule: cannot read \"{}\"", line);
        }
        return out;
    }

    private static List<Window> schedule() {
        List<String> lines = scheduleOverride != null ? scheduleOverride : GoldRushConfig.schedule();
        synchronized (GoldRush.class) {
            if (!lines.equals(parsedFrom)) {
                parsed = parseSchedule(lines);
                parsedFrom = List.copyOf(lines);
            }
            return parsed;
        }
    }

    /** Milliseconds left of the scheduled window running at {@code nowMs}, 0 if none. */
    public static long scheduleRemaining(List<Window> windows, long nowMs, ZoneId z) {
        if (windows.isEmpty()) return 0;
        ZonedDateTime t = Instant.ofEpochMilli(nowMs).atZone(z);
        long offset = ((t.getDayOfWeek().getValue() - 1) * 24L * 60 + t.getHour() * 60L + t.getMinute()) * MINUTE
                + t.getSecond() * 1000L + t.getNano() / 1_000_000L;
        long best = 0;
        for (Window w : windows) {
            long start = ((w.day().getValue() - 1) * 24L * 60 + w.startMinute()) * MINUTE;
            long end = start + w.minutes() * MINUTE;
            for (long shift = 0; shift <= 1; shift++) {
                long o = offset + shift * WEEK_MINUTES * MINUTE;
                if (o >= start && o < end) best = Math.max(best, end - o);
            }
        }
        return best;
    }

    /** Milliseconds a rush still runs, 0 if there is none. */
    public static long remainingMillis(MinecraftServer server, long nowMs) {
        return remaining(GoldRushData.get(server), nowMs);
    }

    public static long remaining(GoldRushData d, long nowMs) {
        long manual = Math.max(0, d.endsAt - nowMs);
        long sched = nowMs < d.stoppedUntil ? 0 : scheduleRemaining(schedule(), nowMs, zone);
        return Math.max(manual, sched);
    }

    public static boolean active(@Nullable MinecraftServer server) {
        return server != null && remainingMillis(server, now()) > 0;
    }

    /** Starts a rush of this length (replacing one that runs). */
    public static void start(MinecraftServer server, int minutes) {
        GoldRushData d = GoldRushData.get(server);
        d.endsAt = now() + minutes * MINUTE;
        d.stoppedUntil = 0;
        d.setDirty();
        refresh(server);
    }

    /** Ends the rush now, a scheduled window too (until that window is over). */
    public static void stop(MinecraftServer server) {
        GoldRushData d = GoldRushData.get(server);
        long now = now();
        d.stoppedUntil = now + scheduleRemaining(schedule(), now, zone);
        d.endsAt = 0;
        d.setDirty();
        refresh(server);
    }

    /** Counts play time at a find roll or a login and starts a single player rush when it is due. */
    public static void touch(MinecraftServer server, RandomSource random) {
        GoldRushData d = GoldRushData.get(server);
        long now = now();
        long delta = d.lastSeen == 0 ? 0 : now - d.lastSeen;
        d.lastSeen = now;
        if (delta > 0 && delta <= ACTIVE_GAP) d.playMillis += delta;
        d.setDirty();
        if (!server.isSingleplayer() || !GoldRushConfig.singlePlayerRushes()) return;
        GoldRushDefs.Def def = GoldRushDefs.get();
        if (d.gapMillis <= 0) d.gapMillis = pickGap(def, random);
        if (d.playMillis >= d.gapMillis && remainingMillis(server, now) <= 0) {
            d.playMillis = 0;
            d.gapMillis = pickGap(def, random);
            start(server, def.soloLengthMinutes());
        }
    }

    private static long pickGap(GoldRushDefs.Def def, RandomSource random) {
        double hours = def.gapMinHours() + random.nextDouble() * Math.max(0, def.gapMaxHours() - def.gapMinHours());
        return (long) (hours * 60 * MINUTE);
    }

    /** Servers: one chance for a random rush after {@code intervalMillis} passed. True if one started. */
    public static boolean rollRandom(MinecraftServer server, RandomSource random, long intervalMillis, int hours) {
        if (hours <= 0 || server.isSingleplayer() || remainingMillis(server, now()) > 0) return false;
        if (random.nextDouble() >= intervalMillis / (hours * 3_600_000.0)) return false;
        start(server, GoldRushDefs.get().randomLengthMinutes());
        return true;
    }

    /** The chat line for a rush starting or ending, or null on single player or with the switch off. */
    public static Component chatLine(boolean started, boolean singleplayer, boolean enabled) {
        if (singleplayer || !enabled) return null;
        return Component.translatable(started ? "chat.holeydigsite.rush.chat_start" : "chat.holeydigsite.rush.chat_end");
    }

    /** Tells everyone when a rush starts or ends and sends the countdown. */
    public static void refresh(MinecraftServer server) {
        GoldRushData d = GoldRushData.get(server);
        long remaining = remainingMillis(server, now());
        boolean on = remaining > 0;
        if (on != d.announced) {
            d.announced = on;
            d.setDirty();
            Component text = Component.translatable(on ? "message.holeydigsite.rush.start" : "message.holeydigsite.rush.end");
            for (ServerPlayer p : server.getPlayerList().getPlayers()) p.displayClientMessage(text, true);
            Component line = chatLine(on, server.isSingleplayer(), GoldRushConfig.chatMessages());
            if (line != null) server.getPlayerList().broadcastSystemMessage(line, false);
        } else if (!on) {
            return;
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) RushNetwork.send(p, remaining);
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        GoldRushData d = GoldRushData.get(event.getServer());
        d.announced = remainingMillis(event.getServer(), now()) > 0;
        d.setDirty();
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % CHECK_TICKS != 0 || server.getPlayerCount() == 0) return;
        rollRandom(server, server.overworld().random, CHECK_TICKS * 50L, GoldRushConfig.randomRushHours());
        refresh(server);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp) || sp.getServer() == null) return;
        touch(sp.getServer(), sp.getRandom());
        RushNetwork.send(sp, remainingMillis(sp.getServer(), now()));
    }
}
