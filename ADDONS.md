# Eigene Apps fürs MC-Handy (Add-ons)

Andere Mods können eigene Apps auf das Handy bringen. Die App erscheint auf dem Startbildschirm
neben FaceTime, Nachrichten, Kamera und Fotos, mit eigenem Symbol, eigener Seite und auf Wunsch
mit Mitteilungen (kleines Fenster oben, Zahl am Symbol, Sperrbildschirm des Handys).

Inhalt: [Schnellstart](#schnellstart-mit-der-vorlage) · [Aufbau einer App](#eine-app-besteht-aus-drei-teilen) ·
[Alle Klassen](#was-es-alles-gibt) · [Lebenslauf](#wann-wird-was-aufgerufen) · [Speichern](#daten-speichern) ·
[Einstellungen](#schalter-in-der-einstellungen-app) · [Scrollen und Unterseiten](#rezepte) ·
[Server](#app-mit-server) · [Karte](#punkte-auf-der-karte-maps-app) · [Fehlersuche](#fehlersuche) · [Kurzfassung](#kurzfassung)

Die eingebauten Apps laufen selbst über dieselbe Schnittstelle.

## Schnellstart mit der Vorlage

Im Ordner [`addon-template`](addon-template) liegt ein fertiges Add-on mit einer Notizen-App.

1. Den Ordner `addon-template` an eine beliebige Stelle kopieren und umbenennen.
2. Das Handy bereitstellen, eine der beiden Möglichkeiten:
   - im Handy-Projekt `gradlew publishToMavenLocal` ausführen, oder
   - `mchandy-<version>.jar` (aus `build/libs` des Handy-Projekts) in den Ordner `libs/` der Vorlage legen.
3. In `gradle.properties` `mod_id`, `mod_name` und `mod_group_id` ändern
   (und den Java-Paketnamen, die `MOD_ID` in der Hauptklasse und den Ordner unter `assets/` passend umbenennen).
4. `gradlew runClient` startet ein Testspiel mit Handy und Add-on. Handy aus dem Kreativ-Inventar nehmen, `P` drücken.
5. `gradlew build` baut die fertige Datei nach `build/libs/`.

Zum Spielen kommen **beide** Dateien in den `mods`-Ordner: das Handy (`mchandy-….jar`) und das Add-on.
Wenn die App auch etwas auf dem Server macht (z. B. Mitteilungen schickt), gehört das Add-on auch auf den Server.

## Eine App besteht aus drei Teilen

**1. Anmelden** (nur auf dem Client):

```java
@EventBusSubscriber(modid = "meinaddon", value = Dist.CLIENT)
public final class MeinAddonClient {
    @SubscribeEvent
    public static void registerApps(RegisterPhoneAppsEvent event) {
        event.register(PhoneApp.builder("meinaddon", "rechner")
                .name(Component.translatable("app.meinaddon.rechner"))
                .icon(PhoneIcon.item(Items.REDSTONE, PhoneUi.ORANGE))
                .screen(RechnerApp::new)
                .build());
    }
}
```

**2. Die Seite der App:**

```java
public class RechnerApp extends PhoneAppScreen {
    private int zahl;

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.drawString(font, "Zahl: " + zahl, x + 8, y + 8, PhoneUi.TEXT, false);
        boolean hover = inside(mouseX, mouseY, x + 8, y + 24, 60, 16);
        PhoneUi.button(g, x + 8, y + 24, 60, 16, "+1", PhoneUi.BLUE, hover);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (inside(mouseX, mouseY, x + 8, y + 24, 60, 16)) {
            zahl++;
            return true;
        }
        return false;
    }
}
```

**3. Der Name** in `assets/meinaddon/lang/de_de.json` (und `en_us.json`):

```json
{ "app.meinaddon.rechner": "Rechner" }
```

## Was es alles gibt

| Klasse | Wofür |
| --- | --- |
| `PhoneApp.builder(id)` | Beschreibt eine App: `name`, `icon`, `screen` (eigene Seite) oder `action` (etwas anderes tun), `badge` (Zahl am Symbol), `visible` (nur manchmal zeigen), `order` (Platz) |
| `PhoneAppScreen` | Grundlage für die Seite. Zeichnen in `render`, Eingaben in `mouseClicked`, `mouseScrolled`, `keyPressed`, `charTyped`. Textfelder und Knöpfe aus Minecraft mit `addWidget` in `init()`. |
| `PhoneIcon` | Symbole: `item(Items.X, farbe)`, `letters("N", farbe)`, `texture(bild, 32)` oder selbst zeichnen |
| `PhoneUi` | Farben (`BLUE`, `GREEN`, `TEXT`, `LIST_BG` …) und Helfer (`button`, `row`, `toggle`, `roundedRect`, `circle`, `text`, `fit`, `snapScale`) im Stil des Handys |
| `PhoneApps` | `open(id)` öffnet das Handy mit einer App, `notify(id, titel, text)` zeigt eine Mitteilung, `isOpen(id)` |
| `GameClock` | Minecraft-Uhrzeit wie auf dem Handy: `hhmm()` („07:30“), `now()` (Tageszeit in Ticks), `dayAndTime(t)` („Tag 3, 07:30“), `shortStamp(t)`. Bitte für jede angezeigte Uhrzeit nehmen, nicht die echte Uhrzeit. |
| `PhoneStorage` | Daten speichern, für alle Welten (`global`) oder pro Welt (`perWorld`), ohne Dateien anzufassen. Ab 0.2.0 |
| `PhoneAppSettings` | Eigene Schalter in der Einstellungen-App: `addToggle(...)`. Ab 0.2.0 |
| `PhoneServerApi` | Auf dem Server: `notify(spieler, id, titel, text)` schickt eine Mitteilung ans Handy, `hasPhone(spieler)` |
| `RegisterPhoneAppsEvent` | Hier werden Apps angemeldet (einmal beim Spielstart) |
| `MapMarkers`, `MapMarker` | Eigene Punkte auf die Karte der Maps-App legen, Karte an einer Stelle öffnen (siehe unten) |

Alle Klassen liegen in `dev.mchandy.api.client` (Client) und `dev.mchandy.api` (Server). Andere Pakete des
Handys sind intern und können sich ändern.

## Gut zu wissen

- **Koordinaten:** `x`, `y`, `width`, `height` ist die Fläche der App in Pixeln des Handys. Mauskoordinaten
  kommen schon passend an, auch wenn das Handy auf kleinen Bildschirmen verkleinert wird.
- **Kopfzeile:** Das Handy zeichnet oben „< Zurück“ und den Titel (`title()`). `showHeader()` auf `false`
  gibt der App den ganzen Bildschirm. `back()` überschreiben, wenn die App eigene Unterseiten hat.
- **Textfelder:** in `init()` mit `addWidget(new EditBox(...))` anlegen. `init()` läuft nach jeder Änderung
  der Fenstergröße erneut, eingegebenen Text also vorher in einem Feld merken (siehe Notizen-App).
  Solange ein Textfeld aktiv ist, lösen die Handy-Tasten (P, Y, N, C) nichts aus.
- **Scrollen:** Listen mit `enableScissor(g, …)` / `disableScissor(g)` abschneiden, nicht mit `g.enableScissor`.
- **Schärfe:** Das Handy wird so gezeichnet, dass jeder Handy-Pixel ganze Bildpunkte groß ist (Einstellung `sharpScreen`).
  Apps müssen dafür nichts tun. Wer Text oder Items selbst vergrößert/verkleinert (`g.pose().scale`), rundet die Größe
  mit `PhoneUi.snapScale(0.5f)`, sonst werden die Pixel ungleich breit.
- **Hintergrund:** `backgroundColor()`; bei dunkler Farbe wird die Uhrzeit oben automatisch weiß.
- **Fehler:** Wirft eine App einen Fehler, schließt das Handy nur diese App und zeigt einen Hinweis,
  statt dass Minecraft abstürzt. Der Fehler steht im Log. Das gilt auch, wenn das Add-on für eine andere
  Handy-Version gebaut wurde (ab 0.2.0).
- **Anrufe:** Kommt ein Anruf, zeigt das Handy die Anrufansicht über der App. Danach geht es in der App weiter.
- **Mitteilungen:** Andere Spieler sehen auf dem Sperrbildschirm deines Handys nur den Namen der App, nicht Titel oder Text.
- **Nur Client:** `PhoneApp`, `PhoneAppScreen` usw. nur aus Client-Code benutzen (Klassen mit `Dist.CLIENT`).

## Wann wird was aufgerufen?

| Wann | Methode |
| --- | --- |
| App wird angetippt | der Konstruktor (jedes Mal ein neues Objekt), dann `init()` |
| Fenstergröße ändert sich | nochmal `init()`, vorher sind alle Widgets weg |
| jedes Bild | `backgroundColor()`, `render(...)`, dann die Widgets, dann die Kopfzeile darüber |
| 20-mal pro Sekunde | `tick()` |
| Klick, Mausrad, Taste | `mouseClicked` …; `true` = erledigt |
| „< Zurück“ oder Esc | `back()`; `true` = ich bin selbst eine Seite zurückgegangen |
| Startbildschirm, andere App, Handy zu | `removed()` |
| Klick **neben** das Handy | `removed()`, aber die Seite bleibt auf dem Handy in der Hand: `render` und `tick` laufen weiter, beim nächsten Öffnen kommt `init()` auf **demselben** Objekt |

Was beim nächsten Öffnen noch da sein soll, gehört in den Speicher oder in ein `static`-Feld.

## Daten speichern

```java
private static final PhoneStorage DATEN = PhoneStorage.global(MeinAddon.APP_ID);      // gilt überall
private static final PhoneStorage WELT  = PhoneStorage.perWorld(MeinAddon.APP_ID);    // eigene Daten pro Welt/Server

record Aufgabe(String text, boolean fertig) {}

int punkte = DATEN.getInt("punkte", 0);                                  // 0 = Standardwert
DATEN.set("punkte", punkte + 1);
Aufgabe[] liste = WELT.get("aufgaben", Aufgabe[].class, new Aufgabe[0]); // Records gehen auch
WELT.set("aufgaben", List.of(new Aufgabe("Holz holen", false)));
WELT.remove("aufgaben");
```

- Lesen: `getString`, `getInt`, `getDouble`, `getBool`, `getStrings`, `get(schlüssel, Klasse, standard)`, `has`.
- Passt ein Wert nicht zum Typ, kommt der Standardwert. Es gibt keinen Absturz.
- Geschrieben wird gesammelt etwa einmal pro Sekunde und beim Beenden. Man darf `set` also oft aufrufen.
- Die Dateien liegen in `config/mchandy/apps/<modid>/`. Ist eine kaputt, wird sie als `….kaputt` aufgehoben.
- Alles liegt beim Spieler und ist dort änderbar. Geld oder Bestenlisten gehören auf den Server.

## Schalter in der Einstellungen-App

```java
public static final PhoneAppSettings.Toggle TOENE = PhoneAppSettings.addToggle(
        ResourceLocation.fromNamespaceAndPath("meinaddon", "toene"),
        Component.translatable("settings.meinaddon.toene"),
        Component.translatable("settings.meinaddon.toene_hint"),   // graue Erklärung darunter, darf null sein
        true);                                                     // Standard: an

if (TOENE.get()) { ... }
```

Als `static`-Feld in der Klasse mit `RegisterPhoneAppsEvent`, dann ist der Schalter rechtzeitig da. Den Wert merkt sich das Handy.
Liegt der Wert schon in deiner eigenen Config, nimm die zweite Fassung mit `BooleanSupplier` und `Consumer<Boolean>`.

## Rezepte

**Liste zum Scrollen**

```java
private static final int ZEILE = 18;
private int scroll;

@Override
public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    enableScissor(g, x, y, right(), bottom());
    int zy = y - scroll;
    for (String s : eintraege) {
        PhoneUi.row(g, x, zy, right(), ZEILE, inside(mouseX, mouseY, x, zy, width, ZEILE));
        g.drawString(font, PhoneUi.fit(s, width - 12), x + 6, zy + 5, PhoneUi.TEXT, false);
        zy += ZEILE;
    }
    disableScissor(g);
}

@Override
public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
    scroll = Mth.clamp(scroll - (int) (scrollY * 12), 0, Math.max(0, eintraege.size() * ZEILE - height));
    return true;
}

// im Klick: int i = (int) ((mouseY - y + scroll) / ZEILE);
```

**Unterseiten**

```java
private String offen;   // null = Liste

@Override
public boolean back() {
    if (offen == null) return false;   // Handy geht zum Startbildschirm
    offen = null;
    return true;
}

@Override
public Component title() {
    return offen == null ? super.title() : Component.literal(offen);
}
```

**Mitteilung mit Zahl am Symbol:** `PhoneApps.notify(APP_ID, "Titel", "Text")`. Die Zahl verschwindet, wenn die App geöffnet wird.

**App nur auf bestimmten Servern zeigen:** `.visible(() -> MeinClient.serverKannDas())`.

## App mit Server

Alles, was mehrere Spieler gemeinsam sehen oder was nicht geschummelt werden darf, läuft über den Server.

- **Nur Bescheid sagen:** `PhoneServerApi.notify(spieler, APP_ID, "Bank", "Du hast 50 Smaragde bekommen")`. Dafür brauchst du keine eigenen Pakete.
- **Daten hin und her:** eigene NeoForge-Pakete (`RegisterPayloadHandlersEvent`) in deinem Add-on:

```java
public record Einzahlen(int menge) implements CustomPacketPayload {
    public static final Type<Einzahlen> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("meinaddon", "einzahlen"));
    public static final StreamCodec<FriendlyByteBuf, Einzahlen> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeVarInt(p.menge), buf -> new Einzahlen(buf.readVarInt()));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}

// Mod-Bus
static void pakete(RegisterPayloadHandlersEvent event) {
    event.registrar("1").playToServer(Einzahlen.TYPE, Einzahlen.CODEC, (p, ctx) -> {
        ServerPlayer spieler = (ServerPlayer) ctx.player();
        if (!PhoneServerApi.hasPhone(spieler) || p.menge() <= 0) return;   // immer prüfen!
        // ... buchen, dann Antwort schicken
    });
}

// in der App: PacketDistributor.sendToServer(new Einzahlen(10));
```

## Punkte auf der Karte (Maps-App)

Die Maps-App ist fest im Handy. Andere Teile des Handys und Zusatzmods können eigene Punkte
auf die Karte legen, zum Beispiel geteilte Standorte von Freunden, Basen oder Bahnhöfe.

```java
// einmal beim Start (Client), z. B. in FMLClientSetupEvent oder RegisterPhoneAppsEvent
MapMarkers.register(ResourceLocation.fromNamespaceAndPath("meinaddon", "freunde"), out -> {
    for (Freund f : MeineDaten.freunde()) {
        out.accept(MapMarker.player(f.uuid(), Component.literal(f.name()), f.x(), f.z())
                .in(f.dimension()));      // nur in dieser Dimension zeigen (weglassen = überall)
    }
    out.accept(MapMarker.point(120, -40, Component.literal("Basis"), PhoneUi.ORANGE));
});

// Karte öffnen und eine Stelle in die Mitte setzen (z. B. Knopf "Auf Karte zeigen")
MapMarkers.showOnMap(x, z);
```

- `MapMarker.point(x, z, name, farbe)`: farbiger Punkt. `MapMarker.player(uuid, name, x, z)`: Skin-Kopf.
  Dazu `.in(dimension)`, `.withIcon(PhoneIcon)` (eigenes kleines Symbol, etwa 10 Pixel) und `.withColor(farbe)`.
- Der Provider wird bei jedem Bild gefragt, solange die Karte offen ist: nur fertige Listen ausgeben,
  nichts Langsames (kein Netzwerk, keine Dateien). Die Daten selbst hält man woanders aktuell.
- Zeigt man mit der Maus auf einen Punkt, steht sein Name da. Antippen zeigt Koordinaten, Entfernung
  und „Merken“ (als eigene Markierung speichern). Punkte außerhalb des Ausschnitts stehen am Rand.
- `MapMarkers.unregister(id)` nimmt die Punkte wieder weg. Gleiche ID nochmal registrieren ersetzt den Provider.
- Die ID der App ist `MapMarkers.APP_ID` (`mchandy:maps`).

## Fehlersuche

| Problem | Ursache |
| --- | --- |
| App fehlt auf dem Handy | `RegisterPhoneAppsEvent` nicht angekommen: `@EventBusSubscriber(modid = …, value = Dist.CLIENT)` und `static` prüfen. Im Log steht „App … angemeldet“ |
| Spiel startet nicht: „ist schon angemeldet“ | zwei Apps mit derselben ID |
| Server stürzt beim Start ab | Client-Klasse in gemeinsamem Code benutzt. `PhoneApp…` nur in Klassen mit `Dist.CLIENT` |
| Unter dem Symbol steht `app.meinaddon.xy` | Übersetzung fehlt in `lang/de_de.json` oder `en_us.json` |
| „App … ist abgestürzt“ | genauer Fehler im Log (`latest.log`) |
| Text im Textfeld ist nach Größenänderung weg | in `init()` den alten Text übernehmen, siehe Notizen-App |
| `dev.mchandy:mchandy` nicht gefunden | im Handy-Projekt `gradlew publishToMavenLocal` oder die Jar in `libs/` legen |

## Kurzfassung

```
Pakete       dev.mchandy.api.client (nur Client), dev.mchandy.api (Server). Alles andere ist intern.
Anmelden     RegisterPhoneAppsEvent (Mod-Bus, Dist.CLIENT) -> event.register(PhoneApp.builder(ns, pfad).name().icon().screen(X::new).build())
Seite        class X extends PhoneAppScreen; render() ist Pflicht; Fläche x, y, width, height, right(), bottom(); etwa 138 Pixel breit
Eingabe      mouseClicked/mouseScrolled/keyPressed/charTyped, true = erledigt; Koordinaten sind schon Handy-Pixel
Widgets      nur in init() mit addWidget(); init() läuft mehrfach
Abschneiden  enableScissor(g, ...) der Basisklasse, nie g.enableScissor
Farben       PhoneUi-Konstanten; Text g.drawString(font, ..., false) ohne Schatten; lange Texte PhoneUi.fit
Speichern    PhoneStorage.global(id) / perWorld(id)
Schalter     PhoneAppSettings.addToggle(id, name, hinweis, standard)
Uhrzeit      GameClock, nicht die echte Uhr
Vom Server   PhoneServerApi.notify(spieler, appId, titel, text); sonst eigene Pakete, alles auf dem Server prüfen
Vorlage      addon-template (kopieren, mod_id und Paketnamen ändern), bauen mit gradlew build
Prüfen       gradlew runClient, Handy aus dem Kreativ-Inventar, Taste P
```
