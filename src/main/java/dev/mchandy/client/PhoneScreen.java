package dev.mchandy.client;

import dev.mchandy.net.Payloads.CallState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import dev.mchandy.api.client.PhoneApp;
import dev.mchandy.api.client.PhoneAppScreen;
import dev.mchandy.api.client.PhoneUi;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import java.util.function.BooleanSupplier;
import net.minecraft.util.FormattedCharSequence;
import java.util.UUID;
import java.util.Map;
import java.time.Instant;
import java.time.ZoneId;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Handy-Bildschirm im iOS-Stil: Startbildschirm, FaceTime-Kontakte (antippen = anrufen)
 * und die grosse Anrufansicht mit Kamerabild und Knoepfen.
 */
public class PhoneScreen extends Screen {
    private static final int PHONE_W = 150;
    /** So hoch, dass der Bildschirm dieselbe Form hat wie der am 3D-Handy in der Hand (siehe HandScreens). */
    private static final int PHONE_H = 309;
    private static final int BEZEL = 6;
    static final int SCREEN_W = PHONE_W - 2 * BEZEL;
    static final int SCREEN_H = PHONE_H - 2 * BEZEL;
    /** Ecken des Handys; der Bildschirm darin ist konzentrisch gerundet (Rahmen-Radius minus Rand). */
    private static final int FRAME_RADIUS = 14;
    private static final int SCREEN_RADIUS = PhoneUi.innerRadius(FRAME_RADIUS, BEZEL);

    private static final int COLOR_FRAME = 0xFF1C1C1E;
    private static final int COLOR_SCREEN_TOP = 0xFF3A6EA5;
    private static final int COLOR_SCREEN_BOTTOM = 0xFF9B5DE5;
    private static final int COLOR_FACETIME = 0xFF34C759;
    private static final int COLOR_LIST_BG = 0xFFF2F2F7;
    private static final int COLOR_TEXT_DARK = 0xFF000000;
    private static final int COLOR_TEXT_GREY = 0xFF8E8E93;
    private static final int COLOR_WHITE = 0xFFFFFFFF;
    private static final int COLOR_RED = 0xFFFF3B30;

    private static final int ROW_H = 18;
    private static final int BUTTON_R = 12;

    private enum Page { LOCK, HOME, CONTACTS, MESSAGES, CHAT, GALLERY, PHOTO, PICK, APP }

    private static final Logger LOGGER = LogUtils.getLogger();

    // Startbildschirm: 3 Spalten, 4 Reihen pro Seite
    private static final int HOME_COLS = 3, HOME_ROWS = 4, HOME_PER_PAGE = HOME_COLS * HOME_ROWS, HOME_PITCH_Y = 46;
    private int homePage;

    // Offene App (eigene oder von Zusatzmods)
    private PhoneAppScreen app;
    private PhoneApp appInfo;
    private final PhoneAppScreen.Host host = new PhoneAppScreen.Host() {
        @Override public void goHome() { go(Page.HOME); }
        @Override public void closePhone() { onClose(); }
        @Override public void openApp(ResourceLocation id) {
            PhoneApp a = PhoneAppsImpl.get(id);
            if (a != null) PhoneScreen.this.openApp(a);
        }
        @Override public void addWidget(AbstractWidget w) { PhoneScreen.this.addWidget(w); }
        @Override public void removeWidget(AbstractWidget w) { PhoneScreen.this.removeWidget(w); }
        @Override public void focus(GuiEventListener w) { setFocused(w); }
        @Override public void scissor(GuiGraphics g, int x0, int y0, int x1, int y1) { PhoneScreen.this.scissor(g, x0, y0, x1, y1); }
    };

    private record PhotoHit(int x, int y, int w, int h, java.io.File file) {}
    private final List<PhotoHit> photoHits = new ArrayList<>();
    private Page photoReturn = Page.GALLERY;
    private java.io.File photo;
    private int galleryScroll;

    private static final int COLOR_BLUE = 0xFF0A84FF;
    private static final int COLOR_BUBBLE_OTHER = 0xFFE5E5EA;
    private UUID chatWith;
    private String chatName = "";
    private EditBox input;
    private String draft = "";
    private int scroll;
    /** Chat-Zusaetze: Blockieren-Menue, "+"-Knopf. pickFor = Foto fuer diesen Chat aussuchen (Galerie). */
    private final ChatExtras chatExtras = new ChatExtras();
    private UUID pickFor;
    private String pickForName = "";

    private Page page = Page.LOCK;
    private int left, top;

    public PhoneScreen() {
        super(Component.translatable("screen.mchandy.phone"));
    }

    /** Handy direkt mit dem Startbildschirm oeffnen (ohne Sperrbildschirm). */
    public static PhoneScreen unlocked() {
        PhoneScreen ps = new PhoneScreen();
        ps.page = Page.HOME;
        return ps;
    }

    // ------------------------------------------------------------ Weggelegt: Seite bleibt auf dem Handy in der Hand

    /** Handy, dessen Menue zu ist, dessen Seite aber auf dem Handy in der Hand weiterlaeuft (sonst null). */
    private static PhoneScreen parked;
    /** true, waehrend das weggelegte Handy in sein Bild gezeichnet wird (dann keine Verkleinerung). */
    private boolean offscreen;

    static PhoneScreen parked() { return parked; }

    /** Klick neben das Handy: Menue zu, die offene Seite bleibt auf dem Handy in der Hand. */
    private void park() {
        parked = this;
        Minecraft.getInstance().setScreen(null);
    }

    /** Weggelegtes Handy vergessen (Handy neu geoeffnet, Welt verlassen). */
    static void dropParked() {
        PhoneScreen p = parked;
        if (p == null) return;
        parked = null;
        p.closeApp();
        Photos.releaseFull();
    }

    /** Apps laufen weiter (z. B. laedt die Karte nach), Spiele stehen auf Pause. */
    static void tickParked() {
        PhoneScreen p = parked;
        if (p != null && Minecraft.getInstance().screen != p) p.tick();
    }

    /** Bildschirm ohne Rahmen zeichnen, linke obere Ecke bei 0,0 (siehe HandScreens). */
    void renderParked(HandScreens.HandGraphics g, float partialTick) {
        offscreen = true;
        g.offset(sx0(), sy0());
        g.pose().pushPose();
        g.pose().translate(-sx0(), -sy0(), 0);
        try {
            renderPhone(g, -10_000, -10_000, partialTick);
        } finally {
            g.pose().popPose();
            offscreen = false;
        }
    }

    @Override
    protected void init() {
        if (parked == this) {
            parked = null;
            if (page == Page.CHAT) Messages.markRead(chatWith);
        } else {
            dropParked();
        }
        float sc = uiScale();
        left = Math.round((width / sc - PHONE_W) / 2);
        top = Math.round((height / sc - PHONE_H) / 2);
        if (input != null) draft = input.getValue();
        input = new EditBox(font, sx0() + 24, sy1() - 19, sx1() - sx0() - 50, 10, Component.translatable("screen.mchandy.type_message"));
        input.setBordered(false);
        input.setTextColor(COLOR_TEXT_DARK);
        input.setMaxLength(dev.mchandy.net.Payloads.MAX_MESSAGE);
        input.setHint(Component.translatable("screen.mchandy.type_message"));
        input.setValue(draft);
        addRenderableWidget(input);
        if (app != null) layoutApp(); // Widgets der App nach Groessenaenderung neu anlegen
        updateInput();
    }

    private void updateInput() {
        boolean show = page == Page.CHAT && !inCallView();
        input.visible = show;
        input.active = show;
        if (show) setFocused(input);
        else if (getFocused() == input) setFocused(null);
    }

    /** true, wenn gerade die Unterhaltung mit diesem Spieler offen ist. */
    public boolean isReading(UUID id) {
        return page == Page.CHAT && !inCallView() && id.equals(chatWith);
    }

    private void openChat(UUID id, String name) {
        chatWith = id;
        chatName = name;
        scroll = 0;
        page = Page.CHAT;
        pickFor = null;
        chatExtras.closeMenu();
        Messages.markRead(id);
        updateInput();
    }

    /** Nur fuer das Testfenster: Seite direkt oeffnen. */
    void debugShow(String what, UUID id, String name, String typed) {
        switch (what) {
            case "messages" -> go(Page.MESSAGES);
            case "chat" -> { openChat(id, name); input.setValue(typed); }
            case "send" -> { openChat(id, name); input.setValue(typed); sendDraft(); }
            case "gallery" -> go(Page.GALLERY);
            case "tap_note" -> clickScaled(sx0() + 20, sy0() + 100, 0);  // echte Klicks: erste Mitteilung
            case "tap_lock" -> clickScaled(cx(), sy1() - 40, 0);         // freie Stelle auf dem Sperrbildschirm
            case "photo" -> { if (!Photos.list().isEmpty()) { photo = Photos.list().get(0); go(Page.PHOTO); } }
            case "chat_menu" -> { openChat(id, name); chatExtras.openMenu(); }
            case "pick" -> { openChat(id, name); pickPhotoFor(id, name); }
            default -> go(Page.HOME);
        }
    }

    private void go(Page p) {
        if (p != Page.APP) closeApp();
        if (p != Page.GALLERY) pickFor = null;
        page = p;
        updateInput();
    }

    // ------------------------------------------------------------ Apps

    void showContacts() { go(Page.CONTACTS); }

    void showMessages() { go(Page.MESSAGES); }

    void showGallery() {
        galleryScroll = 0;
        go(Page.GALLERY);
        pickFor = null;
    }

    /** "+" im Chat: Galerie zum Aussuchen oeffnen, das gewaehlte Foto geht direkt in diesen Chat. */
    private void pickPhotoFor(UUID id, String name) {
        galleryScroll = 0;
        go(Page.GALLERY);
        pickFor = id;
        pickForName = name;
    }

    /** Foto aus der Galerie in den Chat schicken (nach "+"). Auch fuer das Testfenster. */
    void sendPickedPhoto(java.io.File f) {
        UUID to = pickFor;
        String name = pickForName;
        if (to == null) return;
        Messages.sendPhoto(to, name, f);
        openChat(to, name);
    }

    /** ID der gerade offenen App (eigene Seiten von Zusatzmods), sonst null. */
    ResourceLocation openAppId() {
        return page == Page.APP && appInfo != null ? appInfo.id() : null;
    }

    /** App vom Startbildschirm oder ueber PhoneApps.open oeffnen. */
    void openApp(PhoneApp info) {
        PhoneAppsImpl.markSeen(info.id());
        Runnable action = info.action();
        if (action != null) {
            if (page == Page.APP) go(Page.HOME);
            try {
                action.run();
            } catch (RuntimeException | LinkageError e) {
                appCrashed(info, e);
            }
            return;
        }
        PhoneAppScreen created;
        try {
            created = info.createScreen();
        } catch (RuntimeException | LinkageError e) {
            appCrashed(info, e);
            return;
        }
        if (created == null) return;
        closeApp();
        app = created;
        appInfo = info;
        page = Page.APP;
        layoutApp();
        updateInput();
    }

    private int appTop(PhoneAppScreen a) {
        return safe(a::showHeader) ? sy0() + 44 : sy0() + 16;
    }

    private void layoutApp() {
        PhoneAppScreen a = app;
        if (a == null) return;
        int top = appTop(a);
        try {
            a.setup(host, appInfo, sx0(), top, sx1() - sx0(), sy1() - 8 - top);
        } catch (RuntimeException | LinkageError e) {
            appCrashed(appInfo, e);
        }
    }

    private void closeApp() {
        PhoneAppScreen a = app;
        if (a == null) return;
        app = null;
        appInfo = null;
        for (AbstractWidget w : List.copyOf(a.widgets())) {
            if (getFocused() == w) setFocused(null);
            removeWidget(w);
        }
        try {
            a.removed();
        } catch (RuntimeException | LinkageError e) {
            LOGGER.error("MC-Handy: Fehler beim Schliessen einer App", e);
        }
    }

    /** Eine App wirft einen Fehler: App schliessen statt das ganze Spiel abstuerzen lassen. */
    private void appCrashed(PhoneApp info, Throwable e) {
        String name = info != null ? info.name().getString() : "?";
        LOGGER.error("MC-Handy: App {} ist abgestuerzt", info != null ? info.id() : "?", e);
        if (page == Page.APP) {
            app = null; // nicht noch einmal removed() aufrufen
            appInfo = null;
            clearWidgets();
            init();
            page = Page.HOME;
            updateInput();
        }
        Minecraft mc = Minecraft.getInstance();
        SystemToast.addOrUpdate(mc.getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                Component.translatable("toast.mchandy.app_crashed", name), Component.literal(String.valueOf(e.getMessage())));
    }

    private boolean safe(BooleanSupplier call) {
        try {
            return call.getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            appCrashed(appInfo, e);
            return true;
        }
    }

    private void appBack() {
        PhoneAppScreen a = app;
        if (a == null || !safe(a::back)) go(Page.HOME);
    }

    @Override
    public void tick() {
        super.tick();
        PhoneAppScreen a = app;
        if (a != null && page == Page.APP) safe(() -> { a.tick(); return false; });
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // Bildschirmflaeche innerhalb des Rahmens
    private int sx0() { return left + BEZEL; }
    private int sy0() { return top + BEZEL; }
    private int sx1() { return left + PHONE_W - BEZEL; }
    private int sy1() { return top + PHONE_H - BEZEL; }
    private int cx() { return left + PHONE_W / 2; }

    private static final int APP_SIZE = 28;

    private int listY() { return sy0() + 48; }
    private int buttonY() { return sy1() - 40; }

    private boolean inCallView() {
        return ClientCall.state() != CallState.NONE;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        // Auf kleinen Bildschirmen (oder grosser GUI-Skalierung) das ganze Handy verkleinern, damit nichts abgeschnitten wird
        float sc = uiScale();
        g.pose().pushPose();
        g.pose().scale(sc, sc, 1f);
        // Scharf: jeder Handy-Pixel ist eine ganze Zahl Bildpunkte gross (Schrift/Items darauf einrasten)
        float pixels = sc * (float) Minecraft.getInstance().getWindow().getGuiScale();
        if (PhoneHd.enabled() && Math.abs(pixels - Math.round(pixels)) < 1e-3f) PhoneHd.begin(Math.round(pixels));
        try {
            renderPhone(g, Math.round(mouseX / sc), Math.round(mouseY / sc), partialTick);
        } finally {
            PhoneHd.end();
            g.pose().popPose();
        }
    }

    /** Schere in Handy-Koordinaten (die Schere selbst kennt die Verkleinerung nicht). */
    private void scissor(GuiGraphics g, int x0, int y0, int x1, int y1) {
        float sc = uiScale();
        g.enableScissor((int) Math.floor(x0 * sc), (int) Math.floor(y0 * sc), (int) Math.ceil(x1 * sc), (int) Math.ceil(y1 * sc));
    }

    /**
     * Verkleinerung, damit das Handy (309 hoch) ganz auf den Bildschirm passt. Scharf (Einstellung
     * sharpScreen): nur so, dass ein Handy-Pixel eine ganze Zahl Bildpunkte bleibt (z. B. 3 statt 3,7),
     * sonst werden Schrift-Pixel ungleich breit. Wuerde das Handy dadurch mehr als ein Viertel kleiner
     * (sehr kleine Fenster), lieber wie frueher verkleinern.
     */
    private float uiScale() {
        if (offscreen) return 1f;
        float fit = Math.min(1f, (height - 8) / (float) PHONE_H);
        if (fit >= 1f || !PhoneHd.enabled()) return fit;
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        int pixels = (int) Math.floor(gui * fit + 1e-4);
        if (pixels < 1 || pixels < 0.75 * gui * fit) return fit;
        return (float) (pixels / gui);
    }

    private void renderPhone(GuiGraphics g, int mouseX, int mouseY, float partialTick) {

        roundedRect(g, left, top, left + PHONE_W, top + PHONE_H, FRAME_RADIUS, COLOR_FRAME);

        if (input.visible != (page == Page.CHAT && !inCallView())) updateInput();
        boolean darkText;
        if (inCallView()) {
            renderCall(g, mouseX, mouseY);
            darkText = false;
        } else if (page == Page.LOCK) {
            LockScreen.draw(g, PhoneNotifications.latestNotes(LOCK_NOTES), sx0(), sy0(), sx1(), sy1(), mouseX, mouseY);
            darkText = false;
        } else if (page == Page.HOME) {
            g.fillGradient(sx0(), sy0(), sx1(), sy1(), COLOR_SCREEN_TOP, COLOR_SCREEN_BOTTOM);
            renderHome(g, mouseX, mouseY);
            darkText = false;
        } else if (page == Page.CONTACTS) {
            g.fill(sx0(), sy0(), sx1(), sy1(), COLOR_LIST_BG);
            renderContacts(g, mouseX, mouseY);
            darkText = true;
        } else if (page == Page.MESSAGES) {
            g.fill(sx0(), sy0(), sx1(), sy1(), COLOR_LIST_BG);
            renderMessageList(g, mouseX, mouseY);
            darkText = true;
        } else if (page == Page.GALLERY) {
            g.fill(sx0(), sy0(), sx1(), sy1(), COLOR_WHITE);
            renderGallery(g, mouseX, mouseY);
            darkText = true;
        } else if (page == Page.PHOTO) {
            g.fill(sx0(), sy0(), sx1(), sy1(), 0xFF000000);
            renderPhoto(g, mouseX, mouseY);
            darkText = false;
        } else if (page == Page.PICK) {
            g.fill(sx0(), sy0(), sx1(), sy1(), COLOR_LIST_BG);
            renderPick(g, mouseX, mouseY);
            darkText = true;
        } else if (page == Page.APP && app != null) {
            darkText = renderApp(g, mouseX, mouseY, partialTick);
        } else if (page == Page.APP) {
            go(Page.HOME);
            g.fill(sx0(), sy0(), sx1(), sy1(), COLOR_SCREEN_TOP);
            darkText = false;
        } else {
            g.fill(sx0(), sy0(), sx1(), sy1(), COLOR_WHITE);
            renderChat(g, mouseX, mouseY);
            darkText = true;
        }
        if (input.visible) {
            roundedRect(g, sx0() + 19, sy1() - 23, sx1() - 22, sy1() - 7, 6, 0xFFE5E5EA);
            input.render(g, mouseX, mouseY, partialTick);
        }
        if (page == Page.CHAT && !inCallView()) {
            ChatExtras.drawBlockedBand(g, font, chatWith, sx0(), chatTop(), sx1());
            chatExtras.renderMenu(g, font, chatWith, chatName, sx0(), sy0(), sx1(), sy1() - 8, mouseX, mouseY);
        }

        // Statuszeile, Insel, Strich unten
        LockScreen.frame(g, sx0(), sy0(), sx1(), sy1(), darkText ? COLOR_TEXT_DARK : COLOR_WHITE, true);
        if (offscreen) return; // Handy in der Hand: eckig wie das 3D-Modell

        // Das Handy in der Hand zeigt genau dasselbe Bild, aber mit eckigen Ecken: kopieren, bevor sie rund werden
        g.flush();
        double gui = uiScale() * Minecraft.getInstance().getWindow().getGuiScale();
        HandScreens.mirror(sx0() * gui, sy0() * gui, SCREEN_W * gui, SCREEN_H * gui);

        // Im Menue: Ecken konzentrisch zum Rahmen runden (Radius Rahmen minus Rand)
        PhoneUi.cornerMask(g, sx0(), sy0(), sx1(), sy1(), SCREEN_RADIUS, COLOR_FRAME);
    }

    // ------------------------------------------------------------ Sperrbildschirm

    /** So viele Mitteilungen zeigt der Sperrbildschirm (auch am Handy in der Hand, siehe PhoneView). */
    private static final int LOCK_NOTES = 3;

    /** Klick auf den Sperrbildschirm: auf eine Mitteilung = dorthin, sonst zum Startbildschirm. */
    private void unlock(double mouseX, double mouseY) {
        List<PhoneNotifications.Entry> notes = PhoneNotifications.latest(LOCK_NOTES);
        int i = LockScreen.cardAt(notes.size(), sx0(), sy0(), sx1(), mouseX, mouseY);
        go(Page.HOME);
        if (i < 0) return;
        PhoneNotifications.Entry n = notes.get(i);
        switch (n.type()) {
            case CALL -> go(Page.CONTACTS);
            case MESSAGE -> {
                for (Map.Entry<UUID, Messages.Chat> e : Messages.list()) {
                    if (e.getValue().name.equals(n.title())) {
                        openChat(e.getKey(), e.getValue().name);
                        return;
                    }
                }
                go(Page.MESSAGES);
            }
            case APP -> {
                for (PhoneApp a : PhoneAppsImpl.visible()) {
                    if (a.name().getString().equals(n.appName())) {
                        openApp(a);
                        return;
                    }
                }
            }
        }
    }

    /** Seite einer App zeichnen. Gibt zurueck, ob die Schrift oben dunkel sein soll. */
    private boolean renderApp(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        PhoneAppScreen a = app;
        int bg;
        try {
            bg = a.backgroundColor();
        } catch (RuntimeException | LinkageError e) {
            appCrashed(appInfo, e);
            return false;
        }
        g.fill(sx0(), sy0(), sx1(), sy1(), bg);
        boolean dark = PhoneUi.isLight(bg);
        scissor(g, sx0(), sy0(), sx1(), sy1());
        g.pose().pushPose();
        try {
            a.render(g, mouseX, mouseY, partialTick);
            for (AbstractWidget w : List.copyOf(a.widgets())) w.render(g, mouseX, mouseY, partialTick);
        } catch (RuntimeException | LinkageError e) {
            appCrashed(appInfo, e);
        } finally {
            g.pose().popPose();
            g.disableScissor();
        }
        if (app == a && safe(a::showHeader)) {
            // Kopfzeile ueber allem, was die App vielleicht zu weit oben gezeichnet hat
            g.fill(sx0(), sy0(), sx1(), appTop(a) - 2, bg);
            boolean hoverBack = inside(mouseX, mouseY, sx0(), sy0() + 14, 60, 14);
            g.drawString(font, Component.translatable("screen.mchandy.back"), sx0() + 6, sy0() + 18,
                    hoverBack ? 0xFF64B5FF : 0xFF007AFF, false);
            Component title;
            try {
                title = a.title();
            } catch (RuntimeException | LinkageError e) {
                title = appInfo != null ? appInfo.name() : Component.empty();
            }
            g.drawString(font, PhoneUi.fit(title.getString(), sx1() - sx0() - 12), sx0() + 6, sy0() + 32,
                    dark ? COLOR_TEXT_DARK : COLOR_WHITE, false);
        }
        return dark;
    }

    private int homePitchX() { return (sx1() - sx0()) / HOME_COLS; }

    private int homeIconX(int col) { return sx0() + col * homePitchX() + (homePitchX() - APP_SIZE) / 2; }

    private int homeIconY(int row) { return sy0() + 22 + row * HOME_PITCH_Y; }

    private int homeDotsY() { return homeIconY(HOME_ROWS) - 6; }

    private int homePages(int apps) { return Math.max(1, (apps + HOME_PER_PAGE - 1) / HOME_PER_PAGE); }

    private void renderHome(GuiGraphics g, int mouseX, int mouseY) {
        List<PhoneApp> apps = PhoneAppsImpl.visible();
        int pages = homePages(apps.size());
        homePage = Mth.clamp(homePage, 0, pages - 1);
        int start = homePage * HOME_PER_PAGE;
        labelScale = homeLabelScale(apps, start);
        for (int i = start; i < Math.min(apps.size(), start + HOME_PER_PAGE); i++) {
            PhoneApp a = apps.get(i);
            int k = i - start;
            int x = homeIconX(k % HOME_COLS), y = homeIconY(k / HOME_COLS);
            boolean hover = inside(mouseX, mouseY, x, y, APP_SIZE, APP_SIZE);
            try {
                a.icon().draw(g, x, y, APP_SIZE, hover);
            } catch (RuntimeException | LinkageError e) {
                PhoneUi.iconTile(g, x, y, APP_SIZE, PhoneUi.GREY);
            }
            drawLabel(g, a.name().getString(), x + APP_SIZE / 2, y + APP_SIZE + 3, homePitchX() - 6);
            int badge = a.badge() + PhoneAppsImpl.unseen(a.id());
            if (badge > 0) {
                // ueber Items, die mit Tiefe gezeichnet werden
                g.pose().pushPose();
                g.pose().translate(0, 0, 400);
                String n = badge > 9 ? "9+" : String.valueOf(badge);
                circle(g, x + APP_SIZE - 1, y + 1, 6, COLOR_RED);
                g.drawCenteredString(font, n, x + APP_SIZE - 1, y - 3, COLOR_WHITE);
                g.pose().popPose();
            }
        }
        if (pages > 1) {
            for (int i = 0; i < pages; i++) {
                int dx = cx() - (pages - 1) * 4 + i * 8;
                circle(g, dx, homeDotsY(), 2, i == homePage ? COLOR_WHITE : 0x80FFFFFF);
            }
        }
        renderBanner(g, mouseX, mouseY);
    }

    /** Scharf: eine gemeinsame Schriftgroesse fuer alle Namen der Seite (sonst wirken sie ungleich). */
    private float labelScale = 1f;

    private float homeLabelScale(List<PhoneApp> apps, int start) {
        if (!PhoneHd.active()) return 1f;
        int maxW = homePitchX() - 6;
        float sc = 1f;
        for (int i = start; i < Math.min(apps.size(), start + HOME_PER_PAGE); i++) {
            int w = font.width(apps.get(i).name().getString());
            if (w > maxW) sc = Math.min(sc, Math.max(0.65f, maxW / (float) w));
        }
        if (sc >= 1f) return 1f;
        // nur Groessen mit ganzen Bildpunkten; lieber kuerzen als winzig
        float snapped = PhoneHd.snapScaleDown(sc);
        return snapped >= 0.65f ? snapped : 1f;
    }

    /** Name unter dem Symbol, bei Bedarf kleiner, damit er in die Spalte passt. */
    private void drawLabel(GuiGraphics g, String text, int centerX, int y, int maxW) {
        int w = font.width(text);
        if (w <= maxW && (!PhoneHd.active() || labelScale >= 1f)) {
            g.drawCenteredString(font, text, centerX, y, COLOR_WHITE);
            return;
        }
        float sc = PhoneHd.active() ? labelScale : Math.max(0.65f, maxW / (float) w);
        if (w * sc > maxW) {
            text = PhoneUi.fit(text, (int) (maxW / sc));
            w = font.width(text);
        }
        g.pose().pushPose();
        g.pose().translate(centerX, PhoneHd.snap(y + (1 - sc) * 4), 0);
        g.pose().scale(sc, sc, 1f);
        g.drawCenteredString(font, text, 0, 0, COLOR_WHITE);
        g.pose().popPose();
    }

    /** Welche App liegt unter der Maus (Startbildschirm)? */
    private PhoneApp homeHit(double mouseX, double mouseY) {
        List<PhoneApp> apps = PhoneAppsImpl.visible();
        int start = homePage * HOME_PER_PAGE;
        for (int i = start; i < Math.min(apps.size(), start + HOME_PER_PAGE); i++) {
            int k = i - start;
            int x = homeIconX(k % HOME_COLS), y = homeIconY(k / HOME_COLS);
            if (inside(mouseX, mouseY, x - 4, y - 2, APP_SIZE + 8, APP_SIZE + 14)) return apps.get(i);
        }
        return null;
    }

    private void turnHomePage(int delta) {
        int pages = homePages(PhoneAppsImpl.visible().size());
        homePage = Mth.clamp(homePage + delta, 0, pages - 1);
    }

    private int bannerY() { return sy1() - 44; }

    /** Neueste ungelesene Unterhaltung (fuer die Mitteilung auf dem Startbildschirm). */
    private Map.Entry<UUID, Messages.Chat> newestUnread() {
        for (Map.Entry<UUID, Messages.Chat> e : Messages.list()) if (e.getValue().unread > 0) return e;
        return null;
    }

    private void renderBanner(GuiGraphics g, int mouseX, int mouseY) {
        Map.Entry<UUID, Messages.Chat> e = newestUnread();
        if (e == null) return;
        Messages.Chat c = e.getValue();
        Messages.Msg last = c.msgs.isEmpty() ? null : c.msgs.get(c.msgs.size() - 1);
        int x0 = sx0() + 5, x1 = sx1() - 5, y = bannerY();
        boolean hover = inside(mouseX, mouseY, x0, y, x1 - x0, 30);
        roundedRect(g, x0, y, x1, y + 30, 7, hover ? 0xF0FFFFFF : 0xD8FFFFFF);
        roundedRect(g, x0 + 4, y + 4, x0 + 14, y + 14, PhoneUi.innerRadius(7, 4), COLOR_FACETIME);
        g.drawString(font, font.plainSubstrByWidth(c.name, x1 - x0 - 50), x0 + 18, y + 5, COLOR_TEXT_DARK, false);
        if (last != null) {
            String t = stamp(last);
            g.drawString(font, t, x1 - 4 - font.width(t), y + 5, COLOR_TEXT_GREY, false);
            g.drawString(font, font.plainSubstrByWidth(last.text, x1 - x0 - 10), x0 + 4, y + 18, 0xFF3C3C43, false);
        }
    }

    // ------------------------------------------------------------ Nachrichten

    private record Row(UUID id, String name, Messages.Chat chat, PlayerInfo info) {}

    /** Unterhaltungen (neueste zuerst), dann alle anderen Spieler, die online sind. */
    private List<Row> messageRows() {
        List<Row> rows = new ArrayList<>();
        List<PlayerInfo> online = onlinePlayers();
        java.util.Set<UUID> seen = new java.util.HashSet<>();
        for (Map.Entry<UUID, Messages.Chat> e : Messages.list()) {
            PlayerInfo info = online.stream().filter(i -> i.getProfile().getId().equals(e.getKey())).findFirst().orElse(null);
            rows.add(new Row(e.getKey(), e.getValue().name, e.getValue(), info));
            seen.add(e.getKey());
        }
        for (PlayerInfo info : online) {
            if (seen.add(info.getProfile().getId())) rows.add(new Row(info.getProfile().getId(), info.getProfile().getName(), null, info));
        }
        return rows;
    }

    private static final int MSG_ROW_H = 24;

    private void renderMessageList(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, Component.translatable("screen.mchandy.back"), sx0() + 6, sy0() + 18, 0xFF007AFF, false);
        g.drawString(font, Component.translatable("screen.mchandy.messages"), sx0() + 6, sy0() + 32, COLOR_TEXT_DARK, false);
        List<Row> rows = messageRows();
        int y = listY();
        if (rows.isEmpty()) {
            g.drawString(font, Component.translatable("screen.mchandy.no_chats"), sx0() + 6, y, COLOR_TEXT_GREY, false);
            return;
        }
        int w = sx1() - sx0();
        for (Row r : rows) {
            if (y > sy1() - 30) break;
            boolean hover = inside(mouseX, mouseY, sx0(), y - 2, w, MSG_ROW_H);
            g.fill(sx0(), y - 2, sx1(), y + MSG_ROW_H - 2, hover ? 0xFFE5E5EA : COLOR_WHITE);
            PlayerFaceRenderer.draw(g, PlayerHeads.skin(r.id()), sx0() + 4, y + 2, 14);
            boolean unread = r.chat() != null && r.chat().unread > 0;
            g.drawString(font, font.plainSubstrByWidth(r.name(), w - 60), sx0() + 22, y + 1, COLOR_TEXT_DARK, false);
            String preview;
            if (r.chat() != null && !r.chat().msgs.isEmpty()) {
                Messages.Msg last = r.chat().msgs.get(r.chat().msgs.size() - 1);
                preview = (last.mine ? I18n.get("screen.mchandy.you") + " " : "") + last.text;
                String time = stamp(last);
                g.drawString(font, time, sx1() - 4 - font.width(time), y + 1, COLOR_TEXT_GREY, false);
            } else {
                preview = I18n.get("screen.mchandy.new_chat");
            }
            g.drawString(font, font.plainSubstrByWidth(preview, w - 34), sx0() + 22, y + 11, COLOR_TEXT_GREY, false);
            if (unread) circle(g, sx1() - 8, y + 14, 3, COLOR_BLUE);
            g.fill(sx0() + 22, y + MSG_ROW_H - 3, sx1(), y + MSG_ROW_H - 2, 0xFFD1D1D6);
            y += MSG_ROW_H;
        }
    }

    /** Kurze Minecraft-Uhrzeit einer Nachricht (heute "HH:MM", sonst "Tag N"). */
    private static String stamp(Messages.Msg m) {
        return dev.mchandy.api.client.GameClock.shortStamp(m.gameTime());
    }

    private int chatTop() { return sy0() + 32; }
    private int chatBottom() { return sy1() - 26; }

    private void renderChat(GuiGraphics g, int mouseX, int mouseY) {
        Messages.markRead(chatWith);
        g.fill(sx0(), sy0(), sx1(), chatTop(), 0xFFF9F9F9);
        g.drawString(font, "< " + I18n.get("screen.mchandy.messages"), sx0() + 4, sy0() + 18, 0xFF007AFF, false);
        String title = font.plainSubstrByWidth(chatName, 52);
        g.drawString(font, title, sx1() - 18 - font.width(title), sy0() + 18, COLOR_TEXT_DARK, false);
        ChatExtras.drawInfoButton(g, sx1() - 9, sy0() + 22, ChatExtras.infoHit(mouseX, mouseY, sx1() - 9, sy0() + 22));
        g.fill(sx0(), chatTop() - 1, sx1(), chatTop(), 0xFFD1D1D6);

        // Senden-Knopf
        int bx = sx1() - 12, by = sy1() - 15;
        boolean hover = inCircle(mouseX, mouseY, bx, by, 7);
        circle(g, bx, by, 7, hover ? 0xFF3395FF : COLOR_BLUE);
        g.fill(bx - 1, by - 4, bx + 1, by + 4, COLOR_WHITE);
        g.fill(bx - 3, by - 2, bx + 3, by - 1, COLOR_WHITE);
        ChatExtras.drawPlusButton(g, sx0() + 11, by, ChatExtras.plusHit(mouseX, mouseY, sx0() + 11, by));

        Messages.Chat chat = Messages.chat(chatWith);
        if (chat == null || chat.msgs.isEmpty()) {
            String hi = I18n.get("screen.mchandy.say_hi");
            g.drawString(font, hi, cx() - font.width(hi) / 2, (chatTop() + chatBottom()) / 2, COLOR_TEXT_GREY, false);
            return;
        }
        int maxW = (sx1() - sx0()) * 7 / 10;
        photoHits.clear();
        // von unten nach oben aufbauen
        scissor(g, sx0(), chatTop(), sx1(), chatBottom());
        int y = chatBottom() - 4 + scroll;
        long nextTime = Long.MAX_VALUE;
        for (int i = chat.msgs.size() - 1; i >= 0 && y > chatTop() - 200; i--) {
            Messages.Msg m = chat.msgs.get(i);
            if (m.photo != null) {
                // Foto als Bild in der Unterhaltung (antippen = gross ansehen)
                int bw = 48, bh = 85;
                y -= bh;
                int x0 = m.mine ? sx1() - 5 - bw : sx0() + 5;
                java.io.File f = m.photoFile();
                int bubble = m.mine ? COLOR_BLUE : COLOR_BUBBLE_OTHER;
                roundedRect(g, x0 - 2, y - 2, x0 + bw + 2, y + bh + 2, 6, bubble);
                Photos.Image t = f.exists() ? Photos.thumb(f) : null;
                if (t != null) blitFit(g, t, x0, y, bw, bh, true);
                else g.fill(x0, y, x0 + bw, y + bh, 0xFFC7C7CC);
                PhoneUi.cornerMask(g, x0, y, x0 + bw, y + bh, PhoneUi.innerRadius(6, 2), bubble); // Foto-Ecken konzentrisch
                if (y + bh > chatTop() && y < chatBottom() && f.exists()) photoHits.add(new PhotoHit(x0, y, bw, bh, f));
                y -= 2;
            } else {
                List<FormattedCharSequence> lines = font.split(Component.literal(m.text), maxW - 8);
                int bw = 0;
                for (FormattedCharSequence l : lines) bw = Math.max(bw, font.width(l));
                bw += 8;
                int bh = lines.size() * 9 + 5;
                y -= bh;
                int x0 = m.mine ? sx1() - 5 - bw : sx0() + 5;
                roundedRect(g, x0, y, x0 + bw, y + bh, 4, m.mine ? COLOR_BLUE : COLOR_BUBBLE_OTHER);
                int ty = y + 3;
                for (FormattedCharSequence l : lines) {
                    g.drawString(font, l, x0 + 4, ty, m.mine ? COLOR_WHITE : COLOR_TEXT_DARK, false);
                    ty += 9;
                }
            }
            y -= 3;
            // Uhrzeit ueber einer Gruppe (mehr als 5 Minuten Abstand zur vorigen Nachricht)
            boolean first = i == 0 || m.time - chat.msgs.get(i - 1).time > 5 * 60_000;
            if (first) {
                y -= 10;
                String t = dev.mchandy.api.client.GameClock.dayAndTime(m.gameTime());
                g.drawString(font, t, cx() - font.width(t) / 2, y, COLOR_TEXT_GREY, false);
                y -= 2;
            }
        }
        g.disableScissor();
        // nicht ueber den Anfang hinaus scrollen
        if (y > chatTop() + 4 && scroll > 0) scroll = Math.max(0, scroll - (y - chatTop() - 4));
    }

    private void sendDraft() {
        String text = input.getValue();
        if (chatWith != null && Messages.send(chatWith, chatName, text)) {
            input.setValue("");
            scroll = 0;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        float sc = uiScale();
        return scrollScaled(mouseX / sc, mouseY / sc, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        float sc = uiScale();
        double mx = mouseX / sc, my = mouseY / sc, dx = dragX / sc, dy = dragY / sc;
        PhoneAppScreen a = app;
        if (a != null && page == Page.APP && !inCallView() && safe(() -> a.mouseDragged(mx, my, button, dx, dy))) return true;
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        float sc = uiScale();
        double mx = mouseX / sc, my = mouseY / sc;
        PhoneAppScreen a = app;
        if (a != null && page == Page.APP && !inCallView() && safe(() -> a.mouseReleased(mx, my, button))) return true;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (inCallView()) return false;
        PhoneAppScreen a = app;
        if (a != null && page == Page.APP && safe(() -> a.charTyped(c, modifiers))) return true;
        return super.charTyped(c, modifiers);
    }

    private boolean scrollScaled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inCallView()) return callView.scroll(scrollY);
        if (page == Page.APP && app != null) {
            PhoneAppScreen a = app;
            if (safe(() -> a.mouseScrolled(mouseX, mouseY, scrollY))) return true;
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        if (page == Page.LOCK) {
            if (scrollY != 0) go(Page.HOME);
            return true;
        }
        if (page == Page.HOME) {
            if (scrollY != 0) turnHomePage(scrollY < 0 ? 1 : -1);
            return true;
        }
        if (page == Page.GALLERY && !inCallView()) {
            galleryScroll = Math.max(0, galleryScroll - (int) (scrollY * 20));
            return true;
        }
        if (page == Page.CHAT && !inCallView()) {
            scroll = Math.max(0, scroll + (int) (scrollY * 12));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // ------------------------------------------------------------ Fotos

    private static final int GAP = 2, COLS = 3;

    private int cellW() { return (sx1() - sx0() - GAP * (COLS + 1)) / COLS; }
    private int cellH() { return cellW() * 16 / 9; }
    private int gridTop() { return listY() - 4; }

    private void renderGallery(GuiGraphics g, int mouseX, int mouseY) {
        if (pickFor != null) {
            g.drawString(font, Component.translatable("screen.mchandy.cancel"), sx0() + 6, sy0() + 18, 0xFF007AFF, false);
            g.drawString(font, Component.translatable("chat.mchandy.pick_photo"), sx0() + 6, sy0() + 32, COLOR_TEXT_DARK, false);
        } else {
            g.drawString(font, Component.translatable("screen.mchandy.back"), sx0() + 6, sy0() + 18, 0xFF007AFF, false);
            String folder = I18n.get("screen.mchandy.open_folder");
            g.drawString(font, folder, sx1() - 6 - font.width(folder), sy0() + 18, 0xFF007AFF, false);
            g.drawString(font, Component.translatable("screen.mchandy.photos"), sx0() + 6, sy0() + 32, COLOR_TEXT_DARK, false);
        }
        List<java.io.File> files = Photos.list();
        if (files.isEmpty()) {
            List<FormattedCharSequence> lines = font.split(Component.translatable("screen.mchandy.no_photos"), sx1() - sx0() - 12);
            int y = listY() + 10;
            for (FormattedCharSequence l : lines) {
                g.drawString(font, l, sx0() + 6, y, COLOR_TEXT_GREY, false);
                y += 10;
            }
            return;
        }
        int cw = cellW(), ch = cellH();
        int rows = (files.size() + COLS - 1) / COLS;
        int maxScroll = Math.max(0, rows * (ch + GAP) + GAP - (sy1() - gridTop() - 8));
        galleryScroll = Math.min(galleryScroll, maxScroll);
        scissor(g, sx0(), gridTop(), sx1(), sy1() - 8);
        for (int i = 0; i < files.size(); i++) {
            int x = sx0() + GAP + (i % COLS) * (cw + GAP);
            int y = gridTop() + GAP + (i / COLS) * (ch + GAP) - galleryScroll;
            if (y + ch < gridTop() || y > sy1()) continue;
            Photos.Image t = Photos.thumb(files.get(i));
            if (t == null) {
                g.fill(x, y, x + cw, y + ch, 0xFFE5E5EA);
            } else {
                blitFit(g, t, x, y, cw, ch, true);
            }
            if (inside(mouseX, mouseY, x, y, cw, ch)) g.fill(x, y, x + cw, y + ch, 0x30FFFFFF);
        }
        g.disableScissor();
        String count = I18n.get("screen.mchandy.photo_count", files.size());
        g.drawString(font, count, sx1() - 6 - font.width(count), sy0() + 32, COLOR_TEXT_GREY, false);
    }

    private java.io.File galleryHit(double mouseX, double mouseY) {
        if (mouseY < gridTop() || mouseY > sy1() - 8) return null;
        List<java.io.File> files = Photos.list();
        int cw = cellW(), ch = cellH();
        for (int i = 0; i < files.size(); i++) {
            int x = sx0() + GAP + (i % COLS) * (cw + GAP);
            int y = gridTop() + GAP + (i / COLS) * (ch + GAP) - galleryScroll;
            if (inside(mouseX, mouseY, x, y, cw, ch)) return files.get(i);
        }
        return null;
    }

    private void renderPhoto(GuiGraphics g, int mouseX, int mouseY) {
        if (photo == null || !photo.exists()) { closePhoto(); return; }
        int top = sy0() + 30, bottom = sy1() - 26;
        Photos.Image img = Photos.full(photo);
        if (img == null) img = Photos.thumb(photo);
        if (img != null) blitFit(g, img, sx0(), top, sx1() - sx0(), bottom - top, false);
        g.drawString(font, "< " + I18n.get("screen.mchandy.photos"), sx0() + 4, sy0() + 18, 0xFF0A84FF, false);
        Long shot = Photos.gameTime(photo);
        String date = shot == null ? "" : dev.mchandy.api.client.GameClock.dayAndTime(shot);
        g.drawString(font, date, sx1() - 6 - font.width(date), sy0() + 18, COLOR_WHITE, false);
        boolean hoverDel = inside(mouseX, mouseY, sx0() + 4, sy1() - 22, 50, 14);
        g.drawString(font, I18n.get("screen.mchandy.delete"), sx0() + 6, sy1() - 19, hoverDel ? 0xFFFF6961 : COLOR_RED, false);
        String send = I18n.get("screen.mchandy.send");
        boolean hoverSend = inside(mouseX, mouseY, sx1() - 10 - font.width(send), sy1() - 22, font.width(send) + 8, 14);
        g.drawString(font, send, sx1() - 6 - font.width(send), sy1() - 19, hoverSend ? 0xFF64B5FF : 0xFF0A84FF, false);
    }

    /** Empfaenger fuer ein Foto waehlen. */
    private void renderPick(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, Component.translatable("screen.mchandy.cancel"), sx0() + 6, sy0() + 18, 0xFF007AFF, false);
        g.drawString(font, Component.translatable("screen.mchandy.send_to"), sx0() + 6, sy0() + 32, COLOR_TEXT_DARK, false);
        List<Row> rows = messageRows();
        int y = listY();
        if (rows.isEmpty()) {
            g.drawString(font, Component.translatable("screen.mchandy.nobody_online"), sx0() + 6, y, COLOR_TEXT_GREY, false);
            return;
        }
        int w = sx1() - sx0();
        for (Row r : rows) {
            if (y > sy1() - 30) break;
            boolean hover = inside(mouseX, mouseY, sx0(), y - 2, w, ROW_H);
            g.fill(sx0(), y - 2, sx1(), y + 16, hover ? 0xFFE5E5EA : COLOR_WHITE);
            PlayerFaceRenderer.draw(g, PlayerHeads.skin(r.id()), sx0() + 4, y, 12);
            g.drawString(font, font.plainSubstrByWidth(r.name(), w - 30), sx0() + 20, y + 2, COLOR_TEXT_DARK, false);
            g.fill(sx0() + 20, y + 15, sx1(), y + 16, 0xFFD1D1D6);
            y += ROW_H;
        }
    }

    private void closePhoto() {
        photo = null;
        Photos.releaseFull();
        go(photoReturn);
    }

    /** Bild in ein Feld zeichnen: cover = ausfuellen (Rand abschneiden), sonst ganz zeigen. */
    public static void blitFit(GuiGraphics g, Photos.Image img, int x, int y, int w, int h, boolean cover) {
        float iw = img.width(), ih = img.height();
        if (cover) {
            float s = Math.max(w / iw, h / ih);
            float uw = w / s, vh = h / s;
            float u0 = (iw - uw) / 2, v0 = (ih - vh) / 2;
            g.blit(img.id(), x, y, w, h, u0, v0, Math.round(uw), Math.round(vh), img.width(), img.height());
        } else {
            float s = Math.min(w / iw, h / ih);
            int dw = Math.round(iw * s), dh = Math.round(ih * s);
            g.blit(img.id(), x + (w - dw) / 2, y + (h - dh) / 2, dw, dh, 0f, 0f, img.width(), img.height(),
                    img.width(), img.height());
        }
    }

    @Override
    public void removed() {
        if (parked == this) {
            // App behalten, aber speichern lassen; init() richtet sie beim naechsten Oeffnen wieder ein
            PhoneAppScreen a = app;
            if (a != null) safe(() -> { a.removed(); return false; });
            super.removed();
            return;
        }
        closeApp();
        Photos.releaseFull();
        super.removed();
    }

    private void renderContacts(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, Component.translatable("screen.mchandy.back"), sx0() + 6, sy0() + 18, 0xFF007AFF, false);
        g.drawString(font, Component.translatable("screen.mchandy.contacts"), sx0() + 6, sy0() + 32, COLOR_TEXT_DARK, false);

        List<PlayerInfo> players = onlinePlayers();
        int y = listY();
        if (players.isEmpty()) {
            g.drawString(font, Component.translatable("screen.mchandy.nobody_online"), sx0() + 6, y, COLOR_TEXT_GREY, false);
            return;
        }
        for (PlayerInfo info : players) {
            if (y > sy1() - 24) break;
            boolean hover = inside(mouseX, mouseY, sx0(), y - 2, sx1() - sx0(), ROW_H);
            g.fill(sx0(), y - 2, sx1(), y + 16, hover ? 0xFFE5E5EA : COLOR_WHITE);
            PlayerFaceRenderer.draw(g, info.getSkin(), sx0() + 4, y, 12);
            g.drawString(font, info.getProfile().getName(), sx0() + 20, y + 2, COLOR_TEXT_DARK, false);
            // Kamera-Symbol rechts
            int ix = sx1() - 16;
            g.fill(ix, y + 3, ix + 7, y + 10, COLOR_FACETIME);
            g.fill(ix + 7, y + 4, ix + 10, y + 9, COLOR_FACETIME);
            g.fill(sx0() + 20, y + 15, sx1(), y + 16, 0xFFD1D1D6);
            y += ROW_H;
        }
        g.drawString(font, Component.translatable("screen.mchandy.tap_to_call"), sx0() + 6, sy1() - 20, COLOR_TEXT_GREY, false);
    }

    private final CallView callView = new CallView();

    /** Grosse Anrufansicht (auch Gruppenanrufe), siehe CallView. */
    private void renderCall(GuiGraphics g, int mouseX, int mouseY) {
        callView.scale = this::uiScale;
        callView.render(g, sx0(), sy0(), sx1(), sy1(), mouseX, mouseY);
    }

    /** Fuer Tests: im Anruf die Liste "Person hinzufuegen" oeffnen. */
    void openAddPerson() {
        callView.openSheet();
    }

    private void button(GuiGraphics g, int x, int y, int color, String label, int mouseX, int mouseY) {
        boolean hover = inCircle(mouseX, mouseY, x, y, BUTTON_R);
        circle(g, x, y, BUTTON_R + (hover ? 1 : 0), color);
        g.fill(x - 6, y - 1, x + 6, y + 2, COLOR_WHITE);
        g.drawCenteredString(font, label, x, y + BUTTON_R + 4, COLOR_WHITE);
    }

    /** Kamerabild zeichnen (Render-Ziele stehen kopf, deshalb v umgedreht). */
    private static void blitVideo(GuiGraphics g, Tex tex, int x, int y, int w, int h) {
        if (tex.flipped()) g.blit(tex.id(), x, y, w, h, 0f, 1f, 1, -1, 1, 1);
        else g.blit(tex.id(), x, y, w, h, 0f, 0f, 1, 1, 1, 1);
    }

    private List<PlayerInfo> onlinePlayers() {
        Minecraft mc = Minecraft.getInstance();
        List<PlayerInfo> list = new ArrayList<>();
        if (mc.getConnection() == null || mc.player == null) return list;
        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            if (!info.getProfile().getId().equals(mc.player.getUUID())) list.add(info);
        }
        list.sort(Comparator.comparing(i -> i.getProfile().getName().toLowerCase()));
        return list;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        float sc = uiScale();
        return clickScaled(mouseX / sc, mouseY / sc, button);
    }

    private boolean clickScaled(double mouseX, double mouseY, int button) {
        if (button == 0 && !inside(mouseX, mouseY, left, top, PHONE_W, PHONE_H)) {
            park();
            return true;
        }
        if (inCallView()) {
            if (inside(mouseX, mouseY, sx0(), sy0(), sx1() - sx0(), sy1() - sy0())) callView.click(mouseX, mouseY, button);
            return true; // Felder von Apps darunter nicht anklicken
        }
        if (page == Page.LOCK) {
            if (button == 0 && inside(mouseX, mouseY, sx0(), sy0(), SCREEN_W, SCREEN_H)) unlock(mouseX, mouseY);
            return true;
        }
        // Strich unten = zum Startbildschirm (wie beim echten Handy)
        if (button == 0 && page != Page.HOME && inside(mouseX, mouseY, cx() - 24, sy1() - 6, 48, 10)) {
            if (page == Page.PHOTO) {
                photo = null;
                Photos.releaseFull();
            }
            go(Page.HOME);
            return true;
        }
        if (page == Page.APP && app != null) {
            PhoneAppScreen a = app;
            if (button == 0 && safe(a::showHeader) && inside(mouseX, mouseY, sx0(), sy0() + 14, 60, 14)) {
                appBack();
                return true;
            }
            if (safe(() -> a.mouseClicked(mouseX, mouseY, button))) return true;
            return app == a && super.mouseClicked(mouseX, mouseY, button);
        }
        if (button == 0) {
            if (page == Page.HOME) {
                PhoneApp hit = homeHit(mouseX, mouseY);
                if (hit != null) {
                    openApp(hit);
                    return true;
                }
                int pages = homePages(PhoneAppsImpl.visible().size());
                for (int i = 0; pages > 1 && i < pages; i++) {
                    int dx = cx() - (pages - 1) * 4 + i * 8;
                    if (inside(mouseX, mouseY, dx - 4, homeDotsY() - 5, 8, 10)) {
                        homePage = i;
                        return true;
                    }
                }
            }
            if (page == Page.HOME && newestUnread() != null
                    && inside(mouseX, mouseY, sx0() + 5, bannerY(), sx1() - sx0() - 10, 30)) {
                Map.Entry<UUID, Messages.Chat> e = newestUnread();
                openChat(e.getKey(), e.getValue().name);
                return true;
            }
            if (page == Page.GALLERY && pickFor != null) {
                if (inside(mouseX, mouseY, sx0(), sy0() + 14, 60, 14)) { openChat(pickFor, pickForName); return true; }
                java.io.File hit = galleryHit(mouseX, mouseY);
                if (hit != null) sendPickedPhoto(hit);
                return true;
            }
            if (page == Page.GALLERY) {
                if (inside(mouseX, mouseY, sx0(), sy0() + 14, 60, 14)) { go(Page.HOME); return true; }
                String folder = I18n.get("screen.mchandy.open_folder");
                if (inside(mouseX, mouseY, sx1() - 8 - font.width(folder), sy0() + 14, font.width(folder) + 8, 14)) {
                    Photos.dir().mkdirs();
                    net.minecraft.Util.getPlatform().openFile(Photos.dir());
                    return true;
                }
                java.io.File hit = galleryHit(mouseX, mouseY);
                if (hit != null) { photo = hit; photoReturn = Page.GALLERY; go(Page.PHOTO); return true; }
            }
            if (page == Page.PHOTO) {
                if (inside(mouseX, mouseY, sx0(), sy0() + 14, 60, 14)) { closePhoto(); return true; }
                if (photo != null && inside(mouseX, mouseY, sx0() + 4, sy1() - 22, 50, 14)) {
                    Photos.delete(photo);
                    closePhoto();
                    return true;
                }
                String send = I18n.get("screen.mchandy.send");
                if (photo != null && inside(mouseX, mouseY, sx1() - 10 - font.width(send), sy1() - 22, font.width(send) + 8, 14)) {
                    go(Page.PICK);
                    return true;
                }
            }
            if (page == Page.PICK) {
                if (inside(mouseX, mouseY, sx0(), sy0() + 14, 60, 14)) { go(Page.PHOTO); return true; }
                int y = listY();
                for (Row r : messageRows()) {
                    if (y > sy1() - 30) break;
                    if (inside(mouseX, mouseY, sx0(), y - 2, sx1() - sx0(), ROW_H)) {
                        java.io.File f = photo;
                        Photos.releaseFull();
                        photo = null;
                        if (Messages.sendPhoto(r.id(), r.name(), f)) openChat(r.id(), r.name());
                        else go(Page.GALLERY);
                        return true;
                    }
                    y += ROW_H;
                }
            }
            if (page == Page.MESSAGES) {
                if (inside(mouseX, mouseY, sx0(), sy0() + 14, 60, 14)) { go(Page.HOME); return true; }
                int y = listY();
                for (Row r : messageRows()) {
                    if (y > sy1() - 30) break;
                    if (inside(mouseX, mouseY, sx0(), y - 2, sx1() - sx0(), MSG_ROW_H)) {
                        openChat(r.id(), r.name());
                        return true;
                    }
                    y += MSG_ROW_H;
                }
            }
            if (page == Page.CHAT) {
                if (chatExtras.clickMenu(chatWith, chatName, mouseX, mouseY, sx0(), sx1(), sy1() - 8)) return true;
                if (ChatExtras.infoHit(mouseX, mouseY, sx1() - 9, sy0() + 22)) { chatExtras.openMenu(); return true; }
                if (ChatExtras.plusHit(mouseX, mouseY, sx0() + 11, sy1() - 15)) { pickPhotoFor(chatWith, chatName); return true; }
                if (inside(mouseX, mouseY, sx0(), sy0() + 14, 70, 14)) { go(Page.MESSAGES); return true; }
                for (PhotoHit h : photoHits) {
                    if (inside(mouseX, mouseY, h.x(), h.y(), h.w(), h.h())) {
                        photo = h.file();
                        photoReturn = Page.CHAT;
                        go(Page.PHOTO);
                        return true;
                    }
                }
                if (inCircle(mouseX, mouseY, sx1() - 12, sy1() - 15, 8)) { sendDraft(); return true; }
            }
            if (page == Page.CONTACTS) {
                if (inside(mouseX, mouseY, sx0(), sy0() + 14, 60, 14)) {
                    go(Page.HOME);
                    return true;
                }
                List<PlayerInfo> players = onlinePlayers();
                int y = listY();
                for (PlayerInfo info : players) {
                    if (y > sy1() - 24) break;
                    if (inside(mouseX, mouseY, sx0(), y - 2, sx1() - sx0(), ROW_H)) {
                        ClientCall.call(info.getProfile().getId());
                        return true;
                    }
                    y += ROW_H;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (page == Page.APP && app != null && !inCallView()) {
            PhoneAppScreen a = app;
            if (safe(() -> a.keyPressed(keyCode, scanCode, modifiers))) return true;
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
                appBack();
                return true;
            }
            // Tippen in ein Textfeld der App geht nicht an die Handy-Tasten (P, Y, N, C)
            if (getFocused() instanceof EditBox box && box.isFocused() && box.isVisible() && box.isActive()) {
                box.keyPressed(keyCode, scanCode, modifiers);
                return true;
            }
        }
        if (page == Page.LOCK && !inCallView() && (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE
                || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            go(Page.HOME);
            return true;
        }
        if (page == Page.HOME && !inCallView()) {
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT) { turnHomePage(1); return true; }
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT) { turnHomePage(-1); return true; }
        }
        if (page == Page.CHAT && !inCallView() && input.isFocused()) {
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
                sendDraft();
                return true;
            }
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
                if (chatExtras.isMenuOpen()) chatExtras.closeMenu();
                else go(Page.MESSAGES);
                return true;
            }
            // Tippen geht ins Textfeld, nicht an die Handy-Tasten (P, Y, N, C)
            input.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        if (inCallView() && keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && callView.closeSheet()) return true;
        if (MCHandyClient.OPEN_PHONE.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        if (MCHandyClient.ACCEPT.matches(keyCode, scanCode)) {
            ClientCall.accept();
            return true;
        }
        if (MCHandyClient.SWITCH_CAMERA.matches(keyCode, scanCode)) {
            SelfieCamera.toggle();
            return true;
        }
        if (MCHandyClient.DECLINE.matches(keyCode, scanCode)) {
            ClientCall.declineOrHangUp();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static boolean inCircle(double mx, double my, int cx, int cy, int r) {
        double dx = mx - cx, dy = my - cy;
        return dx * dx + dy * dy <= r * r;
    }

    private static void circle(GuiGraphics g, int cx, int cy, int r, int color) {
        PhoneUi.circle(g, cx, cy, r, color);
    }

    /** Rechteck mit grob abgerundeten Ecken (treppenfoermig, reicht fuer Pixel-Look). */
    private static void roundedRect(GuiGraphics g, int x0, int y0, int x1, int y1, int r, int color) {
        PhoneUi.roundedRect(g, x0, y0, x1, y1, r, color);
    }
}
