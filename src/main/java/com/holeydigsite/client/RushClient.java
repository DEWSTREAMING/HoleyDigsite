package com.holeydigsite.client;

/** The Gold Rush countdown as the client knows it. */
public final class RushClient {
    private RushClient() {}

    private static long endsAt;

    public static void set(long remainingMillis) {
        endsAt = remainingMillis > 0 ? System.currentTimeMillis() + remainingMillis : 0;
    }

    public static long remainingMillis() {
        return Math.max(0, endsAt - System.currentTimeMillis());
    }

    public static void clear() {
        endsAt = 0;
    }
}
