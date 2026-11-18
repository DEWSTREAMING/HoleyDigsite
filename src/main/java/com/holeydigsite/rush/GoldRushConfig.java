package com.holeydigsite.rush;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Server config for Gold Rush events ({@code holeydigsite-goldrush.toml}, per world). */
public final class GoldRushConfig {
    private GoldRushConfig() {}

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue SINGLE_PLAYER_RUSHES;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> SCHEDULE;
    public static final ModConfigSpec.IntValue RANDOM_RUSH_HOURS;
    public static final ModConfigSpec.BooleanValue RUSH_CHAT_MESSAGES;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("goldrush");
        SINGLE_PLAYER_RUSHES = b.comment("Single player only: a short Gold Rush every few hours of play. Off: no automatic rushes.")
                .define("singlePlayerRushes", true);
        SCHEDULE = b.comment("Servers: weekly Gold Rush windows as \"DAY HH:MM minutes\" in server local time, for example \"SAT 19:00 120\".",
                        "Days are MON TUE WED THU FRI SAT SUN. Empty means no schedule.")
                .defineListAllowEmpty("schedule", List.of(), () -> "SAT 19:00 120", o -> o instanceof String);
        RANDOM_RUSH_HOURS = b.comment("Servers: a 60 minute Gold Rush at random, on average every this many hours. 0 is off.")
                .defineInRange("randomRushHours", 0, 0, 1000);
        RUSH_CHAT_MESSAGES = b.comment("Servers: send a chat line to every player when a Gold Rush starts and ends.")
                .define("rushChatMessages", true);
        b.pop();
        SPEC = b.build();
    }

    public static boolean singlePlayerRushes() {
        return !SPEC.isLoaded() || SINGLE_PLAYER_RUSHES.get();
    }

    public static List<String> schedule() {
        if (!SPEC.isLoaded()) return List.of();
        return List.copyOf(SCHEDULE.get());
    }

    public static boolean chatMessages() {
        return !SPEC.isLoaded() || RUSH_CHAT_MESSAGES.get();
    }

    public static int randomRushHours() {
        return SPEC.isLoaded() ? RANDOM_RUSH_HOURS.get() : 0;
    }
}
