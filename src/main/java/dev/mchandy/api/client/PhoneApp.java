package dev.mchandy.api.client;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Eine App auf dem Handy. Wird mit {@link #builder(ResourceLocation)} gebaut und
 * in {@link RegisterPhoneAppsEvent} angemeldet.
 *
 * <pre>{@code
 * PhoneApp.builder(ResourceLocation.fromNamespaceAndPath("meinaddon", "notizen"))
 *         .name(Component.translatable("app.meinaddon.notizen"))
 *         .icon(PhoneIcon.item(Items.WRITABLE_BOOK, PhoneUi.YELLOW))
 *         .screen(NotizenApp::new)
 *         .build();
 * }</pre>
 */
public final class PhoneApp {
    private final ResourceLocation id;
    private final Component name;
    private final PhoneIcon icon;
    private final int color;
    @Nullable private final Supplier<? extends PhoneAppScreen> screen;
    @Nullable private final Runnable action;
    private final IntSupplier badge;
    private final BooleanSupplier visible;
    private final int order;

    private PhoneApp(Builder b) {
        this.id = b.id;
        this.name = b.name != null ? b.name : Component.translatable("app." + b.id.getNamespace() + "." + b.id.getPath());
        Component n = this.name;
        // ohne Symbol: erster Buchstabe des Namens (erst beim Zeichnen, dann ist die Sprache geladen)
        this.icon = b.icon != null ? b.icon : (g, x, y, size, hovered) -> {
            String s = n.getString();
            PhoneIcon.letters(s.isEmpty() ? "?" : s.substring(0, 1).toUpperCase(), PhoneUi.GREY).draw(g, x, y, size, hovered);
        };
        this.color = b.color != null ? b.color : this.icon.color();
        this.screen = b.screen;
        this.action = b.action;
        this.badge = b.badge;
        this.visible = b.visible;
        this.order = b.order;
    }

    public static Builder builder(ResourceLocation id) {
        return new Builder(id);
    }

    public static Builder builder(String namespace, String path) {
        return new Builder(ResourceLocation.fromNamespaceAndPath(namespace, path));
    }

    public ResourceLocation id() { return id; }

    public Component name() { return name; }

    public PhoneIcon icon() { return icon; }

    /** Hauptfarbe (Mitteilungen auf dem Sperrbildschirm). */
    public int color() { return color; }

    /** Neue Seite der App oder null, wenn die App nur eine Aktion ausfuehrt. */
    @Nullable
    public PhoneAppScreen createScreen() {
        return screen == null ? null : screen.get();
    }

    @Nullable
    public Runnable action() { return action; }

    /** Zahl im roten Punkt am Symbol (0 = kein Punkt). */
    public int badge() {
        try {
            return Math.max(0, badge.getAsInt());
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    /** false = App wird gerade nicht auf dem Startbildschirm gezeigt. */
    public boolean isVisible() {
        try {
            return visible.getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Reihenfolge auf dem Startbildschirm: kleiner = weiter vorne. */
    public int order() { return order; }

    public static final class Builder {
        private final ResourceLocation id;
        private Component name;
        private PhoneIcon icon;
        private Integer color;
        private Supplier<? extends PhoneAppScreen> screen;
        private Runnable action;
        private IntSupplier badge = () -> 0;
        private BooleanSupplier visible = () -> true;
        private int order = 100;

        private Builder(ResourceLocation id) {
            this.id = Objects.requireNonNull(id, "id");
        }

        /** Name unter dem Symbol. Ohne Angabe: Uebersetzung "app.<modid>.<name>". */
        public Builder name(Component name) {
            this.name = name;
            return this;
        }

        public Builder icon(PhoneIcon icon) {
            this.icon = icon;
            return this;
        }

        /** Hauptfarbe; ohne Angabe die Farbe des Symbols. */
        public Builder color(int color) {
            this.color = color;
            return this;
        }

        /** Die Seite der App. Wird bei jedem Oeffnen neu erzeugt, z. B. {@code .screen(MeineApp::new)}. */
        public Builder screen(Supplier<? extends PhoneAppScreen> screen) {
            this.screen = screen;
            return this;
        }

        /** Statt einer Seite etwas anderes tun (z. B. eigenen Bildschirm oeffnen). */
        public Builder action(Runnable action) {
            this.action = action;
            return this;
        }

        /** Zahl im roten Punkt, z. B. ungelesene Dinge. Mitteilungen ueber {@link PhoneApps#notify} zaehlen von selbst. */
        public Builder badge(IntSupplier badge) {
            this.badge = Objects.requireNonNull(badge);
            return this;
        }

        /** App nur zeigen, wenn die Bedingung gilt (z. B. nur auf bestimmten Servern). */
        public Builder visible(BooleanSupplier visible) {
            this.visible = Objects.requireNonNull(visible);
            return this;
        }

        /** Platz auf dem Startbildschirm: eingebaute Apps haben 0 bis 30, Standard ist 100. */
        public Builder order(int order) {
            this.order = order;
            return this;
        }

        public PhoneApp build() {
            if (screen == null && action == null) {
                throw new IllegalStateException("Handy-App " + id + " braucht screen(...) oder action(...)");
            }
            return new PhoneApp(this);
        }
    }
}
