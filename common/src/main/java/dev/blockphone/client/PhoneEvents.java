package dev.blockphone.client;

public final class PhoneEvents {
    public static void onLogin() {
        dev.blockphone.client.maps.MapsEvents.onLogin();
        PrivacyClient.onLogin();
        dev.blockphone.client.radar.RadarClientEvents.onLogin();
    }

    public static void onLogout() {
        dev.blockphone.client.games.GamesEvents.onLogout();
        dev.blockphone.client.maps.MapsEvents.onLogout();
        PrivacyClient.onLogout();
        dev.blockphone.client.radar.RadarClientEvents.onLogout();
    }

    private static final boolean HUD_TEST = Boolean.getBoolean("blockphone.test.callHud");

    public static void onClientTick() {
        if (HUD_TEST) CallHudTest.tick(net.minecraft.client.Minecraft.getInstance());
        dev.blockphone.client.games.GamesEvents.onClientTick();
        dev.blockphone.client.maps.MapsEvents.onClientTick();
        PhoneTones.onClientTick();
        dev.blockphone.client.radar.RadarClientEvents.onClientTick();
        TotemClient.onClientTick();
    }

}
