package dev.mchandy.api.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Die Seite einer App auf dem Handy-Bildschirm. Eigene Apps erben davon und zeichnen in
 * {@link #render}. Das Handy kuemmert sich um Rahmen, Uhrzeit, Kopfzeile mit Zurueck-Knopf,
 * Verkleinerung auf kleinen Bildschirmen und eingehende Anrufe.
 *
 * <p>Gezeichnet wird in der Flaeche {@code x, y, width, height} (Pixel des Handys).
 * Alle Mauskoordinaten kommen schon in denselben Pixeln an.
 *
 * <pre>{@code
 * public class HalloApp extends PhoneAppScreen {
 *     @Override
 *     public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
 *         g.drawString(font, "Hallo!", x + 6, y + 6, PhoneUi.TEXT, false);
 *     }
 * }
 * }</pre>
 */
public abstract class PhoneAppScreen {
    protected final Minecraft minecraft = Minecraft.getInstance();
    protected final Font font = minecraft.font;

    /** Linke obere Ecke und Groesse der Flaeche, in der die App zeichnen darf. */
    protected int x, y, width, height;

    private Host host;
    private PhoneApp app;
    private final List<AbstractWidget> widgets = new ArrayList<>();

    // ------------------------------------------------------------ zum Ueberschreiben

    /**
     * Wird beim Oeffnen und nach jeder Aenderung der Fenstergroesse aufgerufen.
     * Hier Textfelder und Knoepfe mit {@link #addWidget} anlegen (vorherige sind dann schon weg,
     * also eingegebenen Text vorher in einem Feld merken).
     */
    protected void init() {}

    /** 20 mal pro Sekunde, solange die App offen ist. */
    public void tick() {}

    /** Zeichnet die App. Der Hintergrund ({@link #backgroundColor()}) ist schon gemalt. */
    public abstract void render(GuiGraphics g, int mouseX, int mouseY, float partialTick);

    /** true = Klick erledigt. button 0 = links, 1 = rechts. */
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return false;
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return false;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return false;
    }

    /** scrollY &gt; 0 = Mausrad nach oben. */
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        return false;
    }

    /** Taste gedrueckt (GLFW-Tastencode). true = erledigt. */
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return false;
    }

    public boolean charTyped(char c, int modifiers) {
        return false;
    }

    /**
     * Zurueck-Knopf oben links oder Esc. Standard: zum Startbildschirm.
     * Fuer Unterseiten ueberschreiben und true liefern, wenn die App selbst zurueckgegangen ist.
     */
    public boolean back() {
        return false;
    }

    /**
     * Die App wird geschlossen (Startbildschirm, andere App oder Handy zu). Zum Speichern.
     * Klickt man neben das Handy, wird sie auch aufgerufen, die Seite bleibt aber auf dem Handy in der
     * Hand sichtbar (render und tick laufen weiter) und {@link #init()} kommt beim naechsten Oeffnen.
     */
    public void removed() {}

    /** Hintergrundfarbe. Bei dunklen Farben wird die Uhrzeit oben weiss. */
    public int backgroundColor() {
        return PhoneUi.WHITE;
    }

    /** false = keine Kopfzeile, die App bekommt den ganzen Bildschirm unter der Uhrzeit. */
    public boolean showHeader() {
        return true;
    }

    /** Titel in der Kopfzeile, normal der Name der App. */
    public Component title() {
        return app != null ? app.name() : Component.empty();
    }

    // ------------------------------------------------------------ Helfer

    /** Textfeld, Knopf usw. hinzufuegen (Vanilla-Widgets mit Handy-Koordinaten). */
    protected final <T extends AbstractWidget> T addWidget(T widget) {
        widgets.add(widget);
        if (host != null) host.addWidget(widget);
        return widget;
    }

    protected final void removeWidget(AbstractWidget widget) {
        widgets.remove(widget);
        if (host != null) host.removeWidget(widget);
    }

    /** Tastatur auf dieses Widget lenken (oder null). */
    protected final void setFocused(@Nullable GuiEventListener widget) {
        if (host != null) host.focus(widget);
    }

    /** Zurueck zum Startbildschirm. */
    protected final void goHome() {
        if (host != null) host.goHome();
    }

    /** Handy ganz schliessen. */
    protected final void closePhone() {
        if (host != null) host.closePhone();
    }

    /** Andere App oeffnen. */
    protected final void openApp(ResourceLocation id) {
        if (host != null) host.openApp(id);
    }

    /**
     * Nur innerhalb dieses Rechtecks zeichnen (fuer Listen, die man scrollen kann).
     * Immer diese Methode statt {@code g.enableScissor} benutzen, sonst stimmt es auf kleinen Bildschirmen nicht.
     */
    protected final void enableScissor(GuiGraphics g, int x0, int y0, int x1, int y1) {
        if (host != null) host.scissor(g, x0, y0, x1, y1);
    }

    protected final void disableScissor(GuiGraphics g) {
        g.disableScissor();
    }

    protected final boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return PhoneUi.inside(mouseX, mouseY, x, y, w, h);
    }

    protected final int right() {
        return x + width;
    }

    protected final int bottom() {
        return y + height;
    }

    public final PhoneApp app() {
        return app;
    }

    // ------------------------------------------------------------ intern (Handy)

    /** Verbindung zum Handy-Bildschirm. Nur intern. */
    @ApiStatus.Internal
    public interface Host {
        void goHome();

        void closePhone();

        void openApp(ResourceLocation id);

        void addWidget(AbstractWidget widget);

        void removeWidget(AbstractWidget widget);

        void focus(@Nullable GuiEventListener widget);

        void scissor(GuiGraphics g, int x0, int y0, int x1, int y1);
    }

    @ApiStatus.Internal
    public final void setup(Host host, PhoneApp app, int x, int y, int width, int height) {
        this.host = host;
        this.app = app;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        widgets.clear();
        init();
    }

    @ApiStatus.Internal
    public final List<AbstractWidget> widgets() {
        return Collections.unmodifiableList(widgets);
    }
}
