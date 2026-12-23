package dev.blockphone.client;

public final class PhoneEvents {
    private static boolean sessionActive;

    public static void onLogin() {
        if (sessionActive) onLogout();
        sessionActive = true;
        dev.blockphone.client.maps.MapsEvents.onLogin();
        PrivacyClient.onLogin();
        dev.blockphone.client.radar.RadarClientEvents.onLogin();
    }

    public static void onLogout() {
        if (!sessionActive) return;
        sessionActive = false;
        dev.blockphone.client.games.GamesEvents.onLogout();
        dev.blockphone.client.maps.MapsEvents.onLogout();
        PrivacyClient.onLogout();
        dev.blockphone.client.radar.RadarClientEvents.onLogout();
        ClientCall.reset();
        AvatarCache.clear();
        VideoCache.clear();
        SelfieCamera.clear();
        CameraMode.reset();
        Photos.clear();
        PhoneScreen.dropParked();
        HandScreens.clear();
        Messages.unload();
        PhoneChat.clearDrafts();
        PhoneNotifications.clearSession();
        PhoneAppsImpl.clearSession();
        dev.blockphone.client.feed.FeedClient.clear();
        PlayerHeads.clear();
        TripodClient.reset();
        ServerFeatures.clear();
    }

    // @dev
    private static final boolean MATRIX_TEST = Boolean.getBoolean("blockphone.matrix");
    private static final boolean HUD_TEST = Boolean.getBoolean("blockphone.test.callHud");
    // @end-dev

    public static void onClientTick() {
        // @dev
        if (DevHarness.AVAILABLE && MATRIX_TEST) MatrixHarness.tick(net.minecraft.client.Minecraft.getInstance());
        if (DevHarness.AVAILABLE && HUD_TEST) CallHudTest.tick(net.minecraft.client.Minecraft.getInstance());
        if (DevHarness.AVAILABLE && Boolean.getBoolean("blockphone.test.flicker")) FlickerTest.tick(net.minecraft.client.Minecraft.getInstance());
        if (DevHarness.AVAILABLE && System.getProperty("blockphone.test.call") != null) CallShaderTest.tick(net.minecraft.client.Minecraft.getInstance());
        // @end-dev
        dev.blockphone.client.games.GamesEvents.onClientTick();
        dev.blockphone.client.maps.MapsEvents.onClientTick();
        Messages.onClientTick();
        PhoneTones.onClientTick();
        dev.blockphone.client.radar.RadarClientEvents.onClientTick();
        TotemClient.onClientTick();
    }

}
