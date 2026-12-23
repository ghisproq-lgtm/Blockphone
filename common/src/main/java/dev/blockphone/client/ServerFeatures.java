package dev.blockphone.client;

import dev.blockphone.client.feed.FeedClient;
import dev.blockphone.net.ServerFeatureFlags;

/** Nur fuer die Anzeige, nicht fuer Entscheidungen auf dem integrierten Server. */
public final class ServerFeatures {
    private static boolean totemInPhone;

    private ServerFeatures() {}
    public static boolean totemInPhone() { return totemInPhone; }

    public static void update(ServerFeatureFlags flags) {
        totemInPhone = flags.totemInPhone();
        FeedClient.setEnabled(flags.blockfeed());
    }

    static void clear() { totemInPhone = false; }
}
