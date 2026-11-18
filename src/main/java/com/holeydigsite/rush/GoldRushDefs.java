package com.holeydigsite.rush;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.holeydigsite.HoleyDigsite;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

/** The numbers of a Gold Rush, from {@code data/holeydigsite/events/gold_rush.json}. */
@EventBusSubscriber(modid = HoleyDigsite.MODID)
public final class GoldRushDefs {
    private GoldRushDefs() {}

    /**
     * {@code findMultiplier}: how much likelier a find roll is. {@code epicMultiplier}, {@code legendaryMultiplier}: how much likelier
     * those rarities are in a crate found in a rush. {@code firstCrateRolls}: find rolls after which a player with no crate yet gets one.
     */
    public record Def(double findMultiplier, double epicMultiplier, double legendaryMultiplier, long firstCrateRolls,
                      int randomLengthMinutes, double gapMinHours, double gapMaxHours, int soloLengthMinutes) {}

    private static final Def FALLBACK = new Def(3, 2, 2, 720, 60, 4, 6, 20);
    private static volatile Def def = FALLBACK;

    static {
        try (InputStream in = GoldRushDefs.class.getResourceAsStream("/data/holeydigsite/events/gold_rush.json")) {
            if (in != null) def = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (Exception e) {
            HoleyDigsite.LOGGER.warn("Bad gold_rush.json: {}", e.toString());
        }
    }

    public static Def get() {
        return def;
    }

    /** Test hook: use these numbers until the data is reloaded. */
    public static void setForTest(Def d) {
        def = d;
    }

    static Def parse(JsonObject o) {
        JsonObject solo = o.has("single_player") ? o.getAsJsonObject("single_player") : new JsonObject();
        return new Def(
                num(o, "find_multiplier", FALLBACK.findMultiplier()),
                num(o, "epic_multiplier", FALLBACK.epicMultiplier()),
                num(o, "legendary_multiplier", FALLBACK.legendaryMultiplier()),
                (long) num(o, "first_crate_rolls", FALLBACK.firstCrateRolls()),
                (int) num(o, "random_length_minutes", FALLBACK.randomLengthMinutes()),
                num(solo, "gap_min_hours", FALLBACK.gapMinHours()),
                num(solo, "gap_max_hours", FALLBACK.gapMaxHours()),
                (int) num(solo, "length_minutes", FALLBACK.soloLengthMinutes()));
    }

    private static double num(JsonObject o, String key, double fallback) {
        return o.has(key) ? o.get(key).getAsDouble() : fallback;
    }

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new SimplePreparableReloadListener<Void>() {
            @Override
            protected Void prepare(ResourceManager rm, ProfilerFiller profiler) {
                return null;
            }

            @Override
            protected void apply(Void v, ResourceManager rm, ProfilerFiller profiler) {
                rm.getResource(HoleyDigsite.id("events/gold_rush.json")).ifPresent(res -> {
                    try (Reader r = res.openAsReader()) {
                        def = parse(JsonParser.parseReader(r).getAsJsonObject());
                    } catch (Exception e) {
                        HoleyDigsite.LOGGER.warn("Bad gold_rush.json: {}", e.toString());
                    }
                });
            }
        });
    }
}
