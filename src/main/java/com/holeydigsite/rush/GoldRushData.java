package com.holeydigsite.rush;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The state of the Gold Rush, saved with the world. Times are wall clock milliseconds, so a rush that ended while the server was
 * down is over when it comes back. {@code endsAt}: end of a rush started by a command, at random or in single player.
 * {@code stoppedUntil}: a scheduled window stopped by command stays off until then. {@code lastSeen} and {@code playMillis}: play time
 * for single player rushes, counted at find rolls and logins. {@code gapMillis}: play time to the next single player rush (0 = pick).
 * {@code announced}: what the players were last told.
 */
public class GoldRushData extends SavedData {
    public static final String NAME = "holeydigsite_gold_rush";

    long endsAt;
    long stoppedUntil;
    long lastSeen;
    long playMillis;
    long gapMillis;
    boolean announced;

    public static GoldRushData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(GoldRushData::new, GoldRushData::load, null), NAME);
    }

    public static GoldRushData load(CompoundTag tag, HolderLookup.Provider registries) {
        GoldRushData d = new GoldRushData();
        d.endsAt = tag.getLong("EndsAt");
        d.stoppedUntil = tag.getLong("StoppedUntil");
        d.lastSeen = tag.getLong("LastSeen");
        d.playMillis = tag.getLong("PlayMillis");
        d.gapMillis = tag.getLong("GapMillis");
        d.announced = tag.getBoolean("Announced");
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("EndsAt", endsAt);
        tag.putLong("StoppedUntil", stoppedUntil);
        tag.putLong("LastSeen", lastSeen);
        tag.putLong("PlayMillis", playMillis);
        tag.putLong("GapMillis", gapMillis);
        tag.putBoolean("Announced", announced);
        return tag;
    }

    public long endsAt() {
        return endsAt;
    }

    public long playMillis() {
        return playMillis;
    }

    public long gapMillis() {
        return gapMillis;
    }
}
