package dev.mchandy.client;

import com.mojang.logging.LogUtils;
import dev.mchandy.MCHandy;
import dev.mchandy.api.client.PhoneApp;
import dev.mchandy.api.client.PhoneUi;
import dev.mchandy.api.client.RegisterPhoneAppsEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModLoader;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Innenleben von {@link dev.mchandy.api.client.PhoneApps}: Liste aller Apps, Oeffnen, Mitteilungen. */
public final class PhoneAppsImpl {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<ResourceLocation, PhoneApp> APPS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, Integer> UNSEEN = new HashMap<>();

    private PhoneAppsImpl() {}

    /** Beim Start (Client-Setup): eingebaute Apps, dann alle Zusatzmods fragen. */
    public static void setup() {
        BuiltinApps.register();
        ModLoader.postEventWrapContainerInModOrder(new RegisterPhoneAppsEvent());
        LOGGER.info("Blockphone: {} apps on the phone", APPS.size());
    }

    public static synchronized void register(PhoneApp app) {
        if (APPS.containsKey(app.id())) {
            throw new IllegalArgumentException("Phone app " + app.id() + " is already registered");
        }
        APPS.put(app.id(), app);
        if (!app.id().getNamespace().equals(MCHandy.MOD_ID)) LOGGER.info("Blockphone: app {} registered", app.id());
    }

    public static synchronized PhoneApp get(ResourceLocation id) {
        return APPS.get(id);
    }

    /** Sortiert nach order, bei gleichem Wert in der Reihenfolge der Anmeldung. */
    public static synchronized List<PhoneApp> all() {
        List<PhoneApp> list = new ArrayList<>(APPS.values());
        list.sort(Comparator.comparingInt(PhoneApp::order));
        return List.copyOf(list);
    }

    static List<PhoneApp> visible() {
        List<PhoneApp> list = new ArrayList<>();
        for (PhoneApp app : all()) if (app.isVisible()) list.add(app);
        return list;
    }

    public static boolean open(ResourceLocation id) {
        PhoneApp app = get(id);
        Minecraft mc = Minecraft.getInstance();
        if (app == null || mc.player == null) return false;
        if (mc.screen instanceof PhoneScreen ps) {
            ps.openApp(app);
            return true;
        }
        if (!hasPhone(mc.player)) return false;
        PhoneScreen ps = new PhoneScreen();
        mc.setScreen(ps);
        ps.openApp(app);
        return true;
    }

    static boolean hasPhone(Player p) {
        return p.getInventory().hasAnyMatching(st -> st.is(MCHandy.PHONE.get())) || TripodClient.hasPlacedPhone();
    }

    public static boolean isPhoneOpen() {
        return Minecraft.getInstance().screen instanceof PhoneScreen;
    }

    public static boolean isOpen(ResourceLocation id) {
        return Minecraft.getInstance().screen instanceof PhoneScreen ps && id.equals(ps.openAppId());
    }

    public static void notify(ResourceLocation appId, String title, String rawText) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            // Server-Apps duerfen einen Schluessel aus der Sprachdatei schicken, dann in der Sprache des Spielers
            String text = rawText != null && I18n.exists(rawText) ? I18n.get(rawText) : rawText;
            PhoneApp app = get(appId);
            String appName = app != null ? app.name().getString() : appId.getPath();
            int color = app != null ? app.color() : PhoneUi.GREY;
            PhoneNotifications.app(appName, color, title == null ? "" : title, text == null ? "" : text);
            if (isOpen(appId)) return;
            synchronized (PhoneAppsImpl.class) {
                UNSEEN.merge(appId, 1, Integer::sum);
            }
            if (PrivacyClient.dnd()) return; // "Nicht stoeren": kein Ton, kein Banner
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME, 1.6f));
            String preview = text == null ? "" : text.length() > 40 ? text.substring(0, 40) + "…" : text;
            SystemToast.addOrUpdate(mc.getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                    Component.literal(appName + ": " + title), Component.literal(preview));
        });
    }

    public static synchronized int unseen(ResourceLocation id) {
        return UNSEEN.getOrDefault(id, 0);
    }

    static synchronized void markSeen(ResourceLocation id) {
        UNSEEN.remove(id);
    }

    /** Beim Verlassen eines Servers. */
    static synchronized void clearSession() {
        UNSEEN.clear();
    }
}
