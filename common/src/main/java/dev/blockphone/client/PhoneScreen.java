package dev.blockphone.client;

import dev.blockphone.net.Payloads.CallState;
//? if >=26.4 {
/*import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
*///?}
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import dev.blockphone.api.client.PhoneApp;
import dev.blockphone.api.client.PhoneAppScreen;
import dev.blockphone.api.client.PhoneUi;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import java.util.function.BooleanSupplier;
import java.util.UUID;
import java.util.Map;
import java.util.List;

/** Rahmen, Navigation, App-Lebenszyklus und gemeinsame Eingaben fuer alle Handyseiten. */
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
    static final int COLOR_FACETIME = 0xFF34C759;
    private static final int COLOR_LIST_BG = 0xFFF2F2F7;
    static final int COLOR_TEXT_DARK = 0xFF000000;
    static final int COLOR_TEXT_GREY = 0xFF8E8E93;
    static final int COLOR_WHITE = 0xFFFFFFFF;
    static final int COLOR_RED = 0xFFFF3B30;

    static final int ROW_H = 18;
    private static final int BUTTON_R = 12;

    enum Page { LOCK, HOME, CONTACTS, MESSAGES, CHAT, GALLERY, PHOTO, PICK, APP }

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

    private final PhoneContacts contacts = new PhoneContacts(this);
    private final PhoneChat chat = new PhoneChat(this);
    private final PhoneGallery gallery = new PhoneGallery(this);
    private EditBox input;

    private Page page = Page.LOCK;
    private int left, top;

    public PhoneScreen() {
        super(Component.translatable("screen.blockphone.phone"));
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
//? if >=26.4 {
/*        g.pose().translate(-sx0(), -sy0());
*///?} else {
        g.pose().translate(-sx0(), -sy0(), 0);
//?}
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
            if (page == Page.CHAT) Messages.markRead(chat.partner());
        } else {
            dropParked();
        }
        float sc = uiScale();
        left = Math.round((width / sc - PHONE_W) / 2);
        top = Math.round((height / sc - PHONE_H) / 2);
        input = new EditBox(font, sx0() + 24, sy1() - 19, sx1() - sx0() - 50, 10, Component.translatable("screen.blockphone.type_message"));
        input.setBordered(false);
        input.setTextColor(COLOR_TEXT_DARK);
        input.setMaxLength(dev.blockphone.net.Payloads.MAX_MESSAGE);
        input.setHint(Component.translatable("screen.blockphone.type_message"));
        input.setValue(chat.draft());
        input.setResponder(chat::remember);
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
        return page == Page.CHAT && !inCallView() && id.equals(chat.partner());
    }

    void openChat(UUID id, String name) {
        chat.open(id, name);
        if (input != null) input.setValue(chat.draft());
        go(Page.CHAT);
    }

    // @dev
    /** Nur fuer das Testfenster: Seite direkt oeffnen. */
    void debugShow(String what, UUID id, String name, String typed) {
        switch (what) {
            case "messages" -> go(Page.MESSAGES);
            case "chat" -> { openChat(id, name); input.setValue(typed); }
            case "send" -> { openChat(id, name); input.setValue(typed); chat.sendDraft(input); }
            case "gallery" -> go(Page.GALLERY);
            case "tap_note" -> clickScaled(sx0() + 20, sy0() + 100, 0);  // echte Klicks: erste Mitteilung
            case "tap_lock" -> clickScaled(cx(), sy1() - 40, 0);         // freie Stelle auf dem Sperrbildschirm
            case "photo" -> { if (!Photos.list().isEmpty()) { gallery.openPhoto(Photos.list().get(0), Page.GALLERY); } }
            case "chat_menu" -> { openChat(id, name); chat.openMenu(); }
            case "pick" -> { openChat(id, name); pickPhotoFor(id, name); }
            case "tap_plus" -> clickScaled(sx0() + 11, sy1() - 15, 0);
            case "tap_cancel" -> clickScaled(sx0() + 10, sy0() + 20, 0);
            default -> go(Page.HOME);
        }
    }

    // @end-dev
    void go(Page p) {
        if (p != Page.APP) closeApp();
        if (p != Page.GALLERY) gallery.cancelPick();
        page = p;
        updateInput();
    }

    // ------------------------------------------------------------ Apps

    void showContacts() { go(Page.CONTACTS); }

    void showMessages() { go(Page.MESSAGES); }

    void showGallery() { gallery.showGallery(); }
    void pickPhotoFor(UUID id, String name) { gallery.pickPhotoFor(id, name); }
    void sendPickedPhoto(java.io.File file) { gallery.sendPickedPhoto(file); }
    void openPhoto(java.io.File file, Page from) { gallery.openPhoto(file, from); }
    net.minecraft.client.gui.Font fontForPage() { return font; }

    // @dev
    /** Fuer Testfenster: die offene App (oder null). */
    PhoneAppScreen openApp() {
        return page == Page.APP ? app : null;
    }
    // @end-dev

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
            LOGGER.error("Blockphone: error while closing an app", e);
        }
    }

    /** Eine App wirft einen Fehler: App schliessen statt das ganze Spiel abstuerzen lassen. */
    private void appCrashed(PhoneApp info, Throwable e) {
        String name = info != null ? info.name().getString() : "?";
        LOGGER.error("Blockphone: app {} crashed", info != null ? info.id() : "?", e);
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
                Component.translatable("toast.blockphone.app_crashed", name), Component.literal(String.valueOf(e.getMessage())));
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
    int sx0() { return left + BEZEL; }
    int sy0() { return top + BEZEL; }
    int sx1() { return left + PHONE_W - BEZEL; }
    int sy1() { return top + PHONE_H - BEZEL; }
    int cx() { return left + PHONE_W / 2; }

    private static final int APP_SIZE = 28;

    int listY() { return sy0() + 48; }
    private int buttonY() { return sy1() - 40; }

    private boolean inCallView() {
        return ClientCall.state() != CallState.NONE && !ClientCall.minimized();
    }

//? if >=26.4 {
/*    @Override
    public void extractRenderState(GuiGraphics g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float partialTick = g.partialTicks();
        // Screen hat den Hintergrund vor diesem Aufruf bereits extrahiert.
*///?} else {
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
//?}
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
        if (ClientCall.minimized()) mini.render(g);
    }

    private final MiniCall mini = new MiniCall();

    /** Schere in Handy-Koordinaten (die Schere selbst kennt die Verkleinerung nicht). */
    void scissor(GuiGraphics g, int x0, int y0, int x1, int y1) {
//? if >=26.4 {
/*        // Der Extractor wendet die aktuelle GUI-Transformation bereits selbst an.
        g.enableScissor(x0, y0, x1, y1);
*///?} else {
        float sc = uiScale();
        g.enableScissor((int) Math.floor(x0 * sc), (int) Math.floor(y0 * sc), (int) Math.ceil(x1 * sc), (int) Math.ceil(y1 * sc));
//?}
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
            contacts.renderContacts(g, mouseX, mouseY);
            darkText = true;
        } else if (page == Page.MESSAGES) {
            g.fill(sx0(), sy0(), sx1(), sy1(), COLOR_LIST_BG);
            chat.renderMessageList(g, mouseX, mouseY);
            darkText = true;
        } else if (page == Page.GALLERY) {
            g.fill(sx0(), sy0(), sx1(), sy1(), COLOR_WHITE);
            gallery.renderGallery(g, mouseX, mouseY);
            darkText = true;
        } else if (page == Page.PHOTO) {
            g.fill(sx0(), sy0(), sx1(), sy1(), 0xFF000000);
            gallery.renderPhoto(g, mouseX, mouseY);
            darkText = false;
        } else if (page == Page.PICK) {
            g.fill(sx0(), sy0(), sx1(), sy1(), COLOR_LIST_BG);
            gallery.renderPick(g, mouseX, mouseY);
            darkText = true;
        } else if (page == Page.APP && app != null) {
            darkText = renderApp(g, mouseX, mouseY, partialTick);
        } else if (page == Page.APP) {
            go(Page.HOME);
            g.fill(sx0(), sy0(), sx1(), sy1(), COLOR_SCREEN_TOP);
            darkText = false;
        } else {
            g.fill(sx0(), sy0(), sx1(), sy1(), COLOR_WHITE);
            chat.renderChat(g, mouseX, mouseY);
            darkText = true;
        }
        if (input.visible) {
            roundedRect(g, sx0() + 19, sy1() - 23, sx1() - 22, sy1() - 7, 6, 0xFFE5E5EA);
            input.render(g, mouseX, mouseY, partialTick);
        }
        if (page == Page.CHAT && !inCallView()) {
            chat.renderOverlay(g, mouseX, mouseY);
        }

        // Statuszeile, Insel, Strich unten
        LockScreen.frame(g, sx0(), sy0(), sx1(), sy1(), darkText ? COLOR_TEXT_DARK : COLOR_WHITE, true);
        if (ClientCall.minimized()) {
            PhoneUi.roundedRect(g, cx() - 19, sy0() + 2, cx() + 19, sy0() + 13, 3, 0xFF12733D);
            String timer = ClientCall.state() == CallState.ACTIVE ? PhoneView.forSelf().timer() : "...";
            g.drawString(font, timer, cx() - font.width(timer) / 2, sy0() + 4, COLOR_WHITE, false);
        }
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
            g.drawString(font, Component.translatable("screen.blockphone.back"), sx0() + 6, sy0() + 18,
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
//? if >=26.4 {
/*                g.nextStratum();
*///?} else {
                g.pose().translate(0, 0, 400);
//?}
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
//? if >=26.4 {
/*        g.pose().translate(centerX, PhoneHd.snap(y + (1 - sc) * 4));
*///?} else {
        g.pose().translate(centerX, PhoneHd.snap(y + (1 - sc) * 4), 0);
//?}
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
            String t = PhoneChat.stamp(last);
            g.drawString(font, t, x1 - 4 - font.width(t), y + 5, COLOR_TEXT_GREY, false);
            g.drawString(font, font.plainSubstrByWidth(last.text, x1 - x0 - 10), x0 + 4, y + 18, 0xFF3C3C43, false);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        float sc = uiScale();
        return scrollScaled(mouseX / sc, mouseY / sc, scrollX, scrollY);
    }

//? if >=26.4 {
/*    // Die Handy-API nutzt weiterhin die GLFW-Reihenfolge links, rechts, Mitte ab null.
    private static int phoneButton(MouseButtonEvent event) {
        if (event.isLeftMouse()) return 0;
        if (event.isRightMouse()) return 1;
        if (event.isMiddleMouse()) return 2;
        return event.button() - 1;
    }

    private static MouseButtonInfo gameButton(int button) {
        int code = switch (button) {
            case 0 -> com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
            case 1 -> com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT;
            case 2 -> com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE;
            default -> button + 1;
        };
        return new MouseButtonInfo(code, 0);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        return mouseDragged(event.x(), event.y(), phoneButton(event), deltaX, deltaY);
    }

*///?} else {
    @Override
//?}
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && mini.drag(mouseX, mouseY, width, height)) return true;
        float sc = uiScale();
        double mx = mouseX / sc, my = mouseY / sc, dx = dragX / sc, dy = dragY / sc;
        PhoneAppScreen a = app;
        if (a != null && page == Page.APP && !inCallView() && safe(() -> a.mouseDragged(mx, my, button, dx, dy))) return true;
//? if >=26.4 {
/*        return super.mouseDragged(new MouseButtonEvent(mx, my, gameButton(button)), dx, dy);
*///?} else {
        return super.mouseDragged(mx, my, button, dx, dy);
//?}
    }

//? if >=26.4 {
/*    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return mouseReleased(event.x(), event.y(), phoneButton(event));
    }

*///?} else {
    @Override
//?}
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && mini.release(width, height)) return true;
        float sc = uiScale();
        double mx = mouseX / sc, my = mouseY / sc;
        PhoneAppScreen a = app;
        if (a != null && page == Page.APP && !inCallView() && safe(() -> a.mouseReleased(mx, my, button))) return true;
//? if >=26.4 {
/*        return super.mouseReleased(new MouseButtonEvent(mx, my, gameButton(button)));
*///?} else {
        return super.mouseReleased(mx, my, button);
//?}
    }

//? if >=26.4 {
/*    @Override
    public boolean charTyped(CharacterEvent event) {
        if (event.codepoint() > Character.MAX_VALUE) return super.charTyped(event);
        int codepoint = event.codepoint();
        return charTyped((char) codepoint, 0);
    }

*///?} else {
    @Override
//?}
    public boolean charTyped(char c, int modifiers) {
        if (inCallView()) return false;
        PhoneAppScreen a = app;
        if (a != null && page == Page.APP && safe(() -> a.charTyped(c, modifiers))) return true;
//? if >=26.4 {
/*        return super.charTyped(new CharacterEvent(c));
*///?} else {
        return super.charTyped(c, modifiers);
//?}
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
            gallery.scroll(scrollY);
            return true;
        }
        if (page == Page.CHAT && !inCallView()) {
            chat.scroll(scrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /** Bild in ein Feld zeichnen: cover = ausfuellen (Rand abschneiden), sonst ganz zeigen. */
    public static void blitFit(GuiGraphics g, Photos.Image img, int x, int y, int w, int h, boolean cover) {
        float iw = img.width(), ih = img.height();
        if (cover) {
            float s = Math.max(w / iw, h / ih);
            float uw = w / s, vh = h / s;
            float u0 = (iw - uw) / 2, v0 = (ih - vh) / 2;
            dev.blockphone.client.PhoneTextures.blit(g, img.id(), x, y, w, h, u0, v0, Math.round(uw), Math.round(vh), img.width(), img.height());
        } else {
            float s = Math.min(w / iw, h / ih);
            int dw = Math.round(iw * s), dh = Math.round(ih * s);
            dev.blockphone.client.PhoneTextures.blit(g, img.id(), x + (w - dw) / 2, y + (h - dh) / 2, dw, dh, 0f, 0f, img.width(), img.height(),
                    img.width(), img.height());
        }
    }

    @Override
    public void removed() {
        mini.cancel();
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
        if (tex.flipped()) dev.blockphone.client.PhoneTextures.blit(g, tex.id(), x, y, w, h, 0f, 1f, 1, -1, 1, 1);
        else dev.blockphone.client.PhoneTextures.blit(g, tex.id(), x, y, w, h, 0f, 0f, 1, 1, 1, 1);
    }

//? if >=26.4 {
/*    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return mouseClicked(event.x(), event.y(), phoneButton(event));
    }

*///?} else {
    @Override
//?}
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        float sc = uiScale();
        if (button == 0 && ClientCall.minimized() && mini.press(mouseX, mouseY)) return true;
        return clickScaled(mouseX / sc, mouseY / sc, button);
    }

    private boolean clickScaled(double mouseX, double mouseY, int button) {
        if (button == 0 && !inside(mouseX, mouseY, left, top, PHONE_W, PHONE_H)) {
            park();
            return true;
        }
        if (button == 0 && ClientCall.minimized() && inside(mouseX, mouseY, cx() - 21, sy0(), 42, 14)) {
            ClientCall.minimize(false);
            updateInput();
            return true;
        }
        if (button == 0 && inCallView() && ClientCall.state().isLive()
                && inside(mouseX, mouseY, cx() - 24, sy1() - 9, 48, 12)) {
            callView.closeSheet();
            ClientCall.minimize(true);
            if (page == Page.PHOTO || page == Page.PICK) gallery.release();
            go(Page.HOME);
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
        if (button == 0 && page != Page.HOME && inside(mouseX, mouseY, cx() - 24, sy1() - 9, 48, 12)) {
            if (page == Page.PHOTO || page == Page.PICK) gallery.release();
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
//? if >=26.4 {
/*            return app == a && super.mouseClicked(new MouseButtonEvent(mouseX, mouseY, gameButton(button)), false);
*///?} else {
            return app == a && super.mouseClicked(mouseX, mouseY, button);
//?}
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
            boolean handled = switch (page) {
                case CONTACTS -> contacts.click(mouseX, mouseY);
                case MESSAGES -> chat.clickList(mouseX, mouseY);
                case CHAT -> chat.clickChat(mouseX, mouseY, input);
                case GALLERY -> gallery.clickGallery(mouseX, mouseY);
                case PHOTO -> gallery.clickPhoto(mouseX, mouseY);
                case PICK -> gallery.clickPick(mouseX, mouseY);
                default -> false;
            };
            if (handled) return true;
        }
//? if >=26.4 {
/*        return super.mouseClicked(new MouseButtonEvent(mouseX, mouseY, gameButton(button)), false);
*///?} else {
        return super.mouseClicked(mouseX, mouseY, button);
//?}
    }

//? if >=26.4 {
/*    @Override
    public boolean keyPressed(KeyEvent event) {
        return keyPressed(event.key(), event.keycode(), event.modifiers());
    }

*///?} else {
    @Override
//?}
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
//? if >=26.4 {
/*                box.keyPressed(new KeyEvent(keyCode, scanCode, modifiers, false));
*///?} else {
                box.keyPressed(keyCode, scanCode, modifiers);
//?}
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
                chat.sendDraft(input);
                return true;
            }
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
                chat.back();
                return true;
            }
            // Tippen geht ins Textfeld, nicht an die Handy-Tasten (P, Y, N, C)
//? if >=26.4 {
/*            input.keyPressed(new KeyEvent(keyCode, scanCode, modifiers, false));
*///?} else {
            input.keyPressed(keyCode, scanCode, modifiers);
//?}
            return true;
        }
        // Die Anrufansicht blendet das Chatfeld aus und entfernt seinen Fokus.
        if (inCallView() && (page == Page.CHAT
                || (page == Page.APP && getFocused() instanceof EditBox box
                    && box.isFocused() && box.isVisible() && box.isActive()))
                && keyCode != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) return true;
        if (inCallView() && keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && callView.closeSheet()) return true;
//? if >=26.4 {
/*        if (BlockphoneClient.OPEN_PHONE.matches(new KeyEvent(keyCode, scanCode, modifiers, false))) {
*///?} else {
        if (BlockphoneClient.OPEN_PHONE.matches(keyCode, scanCode)) {
//?}
            onClose();
            return true;
        }
//? if >=26.4 {
/*        if (BlockphoneClient.ACCEPT.matches(new KeyEvent(keyCode, scanCode, modifiers, false))) {
*///?} else {
        if (BlockphoneClient.ACCEPT.matches(keyCode, scanCode)) {
//?}
            ClientCall.accept();
            return true;
        }
//? if >=26.4 {
/*        if (BlockphoneClient.SWITCH_CAMERA.matches(new KeyEvent(keyCode, scanCode, modifiers, false))) {
*///?} else {
        if (BlockphoneClient.SWITCH_CAMERA.matches(keyCode, scanCode)) {
//?}
            SelfieCamera.toggle();
            return true;
        }
//? if >=26.4 {
/*        if (BlockphoneClient.DECLINE.matches(new KeyEvent(keyCode, scanCode, modifiers, false))) {
*///?} else {
        if (BlockphoneClient.DECLINE.matches(keyCode, scanCode)) {
//?}
            ClientCall.declineOrHangUp();
            return true;
        }
//? if >=26.4 {
/*        return super.keyPressed(new KeyEvent(keyCode, scanCode, modifiers, false));
*///?} else {
        return super.keyPressed(keyCode, scanCode, modifiers);
//?}
    }

    static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    static boolean inCircle(double mx, double my, int cx, int cy, int r) {
        double dx = mx - cx, dy = my - cy;
        return dx * dx + dy * dy <= r * r;
    }

    static void circle(GuiGraphics g, int cx, int cy, int r, int color) {
        PhoneUi.circle(g, cx, cy, r, color);
    }

    /** Rechteck mit grob abgerundeten Ecken (treppenfoermig, reicht fuer Pixel-Look). */
    static void roundedRect(GuiGraphics g, int x0, int y0, int x1, int y1, int r, int color) {
        PhoneUi.roundedRect(g, x0, y0, x1, y1, r, color);
    }
}
