# Wie das MC-Handy funktioniert

Für alle, die am Code arbeiten. Alle Pfade ohne Anfang meinen `src/main/java/dev/mchandy/`.
Eine eigene App bauen geht ohne dieses Wissen, siehe [ADDONS.md](../ADDONS.md).

## 1. Das Wichtigste in Kürze

- **Der Server entscheidet, der Client zeigt an.** Wer wen anruft, wer blockiert ist, wer welchen Standort sieht: alles prüft der Server. Der Client schickt nur Wünsche.
- **Das Handy ist ein normales Item** ohne eigene Daten. Nachrichten, Einstellungen und Markierungen gehören dem Spieler, nicht dem Item.
- **Eingebaute Apps benutzen dieselbe Schnittstelle wie Add-ons** (`api/client`).
- **Keine Mixins.** Alles läuft über Ereignisse von NeoForge und eine Enum-Erweiterung (`META-INF/enumextensions.json`) für die Armhaltung.
- **Optionale Mods** (Simple Voice Chat, Xaero) stehen in eigenen Klassen, die nur geladen werden, wenn die Mod da ist.

## 2. Aufbau

```
MCHandy              Einstieg: Item, Konfiguration, Netzwerk, Server-Ereignisse
PhoneItem            das Item (Rechtsklick öffnet)
MCHandyConfig        Client- und Server-Einstellungen
api/                 ÖFFENTLICH: darf von Add-ons benutzt werden, nicht ohne Grund ändern
  PhoneServerApi       Mitteilungen vom Server, hasPhone
  client/              PhoneApp, PhoneAppScreen, PhoneUi, PhoneStorage, MapMarkers ...
net/                 Pakete (Payloads = Anrufe/Nachrichten/Fotos, dazu eine Datei pro Funktion)
server/              Logik auf dem Server (ein Manager pro Funktion)
client/              alles Sichtbare
  games/ maps/ radar/  die großen Apps mit eigenem Ordner
tripod/              das Stativ (Block, Block-Objekt, Server-Verwaltung)
voice/               Ton über Simple Voice Chat
```

### Welche Klasse macht was?

| Bereich | Klassen |
| --- | --- |
| Start auf dem Client | `client/MCHandyClient` (Tasten, Renderer, HUD, alle Client-Ereignisse) |
| Handy als Menü | `client/PhoneScreen` (Startbildschirm, Kontakte, Chat, Galerie, trägt die Apps) |
| Sperrbildschirm und Statusleiste | `client/LockScreen` (für Menü **und** Handy in der Hand) |
| Handy in der Hand | `client/HandScreens` (Bildschirm als fertiges Bild), `client/PhoneItemRenderer` (3D-Modell), `client/PhoneView` (was zu sehen ist) |
| Schärfe | `client/PhoneHd` (jeder Handy-Pixel = ganze Bildpunkte) |
| Apps verwalten | `client/PhoneAppsImpl` (Liste, öffnen, Mitteilungen), `client/BuiltinApps` (eingebaute anmelden) |
| Anruf | `server/CallManager`, `client/ClientCall` (Zustand), `client/CallView` (Ansicht), `client/CallBanner` |
| Kamerabild | `client/SelfieCamera` (zweites Weltbild, JPEG, senden), `client/VideoCache` (empfangen), `client/AvatarCache` (Ersatzbild) |
| Foto-Modus | `client/CameraMode`, `client/Photos` |
| Arm | `client/ArmPoses`, `client/ArmPoseEnum`, `client/FirstPersonArm` |
| Nachrichten | `server/MessageManager`, `client/Messages`, `client/ChatExtras` |
| Privatsphäre | `server/PrivacyManager`, `client/PrivacyClient` |
| Radar | `server/RadarManager`, `client/radar/SharedLocations`, `client/radar/RadarApp`, `client/radar/LocatorBar`, `server/LocatorBarManager` |
| Karte | `client/maps/MapTiles` (Kacheln), `MapsApp`, `Waypoints`, `XaeroSync`, `XaeroAccess` |
| Blockfeed | `server/FeedManager`, `client/feed/FeedClient` (Daten, Bilder), `client/feed/FeedApp` (Seiten) |
| Spiele | `client/games/*`, `server/GamesManager` |
| Einstellungen | `client/SettingsApp` (App), `client/PhoneSettings` (Einträge, Werte) |
| Spieler-Köpfe | `client/PlayerHeads` (Skin, auch offline) |
| Speicher für Apps | `api/client/PhoneStorage`, `client/PhoneStorageImpl` |
| Tod | `server/KeepPhoneOnDeath` |

## 3. Der Handy-Bildschirm

Es gibt **zwei** Bildschirme, die immer dasselbe zeigen sollen:

1. **Menü** (`PhoneScreen`, Taste P): 150 × 309 Handy-Pixel mit Rahmen, der Bildschirm darin 138 × 297. Runde Ecken.
2. **3D-Handy in der Hand** (`HandScreens`): Textur auf dem Modell. Eckig, weil das Modell eckig ist.

So bleiben sie gleich:

| Situation | Was passiert |
| --- | --- |
| Menü offen | `HandScreens.mirror` kopiert den Bildschirmbereich des Menüs direkt aus dem fertigen Bild, vor den runden Ecken |
| Klick neben das Handy | `PhoneScreen.park()`: Menü zu, das Objekt bleibt in `parked`. Es läuft weiter (`tickParked`) und wird in die Textur gezeichnet (`renderParked`). Nächstes Öffnen nimmt dasselbe Objekt |
| Menü zu, gesperrt | `HandScreens.drawMenu` zeichnet mit `LockScreen` bzw. `CallView`, also denselben Teilen wie das Menü |
| Handy anderer Spieler | Der Server schickt `PhoneDisplay` (Zustand, Anrufpartner, Mitteilungen ohne Text). Die offene App sehen andere nicht |

Neu gezeichnet wird die Textur 4-mal pro Sekunde, im Anruf oder bei offener Seite 20-mal. Höchstens 8 Handys bekommen eine eigene Textur, weitere zeichnet `PhoneItemRenderer` direkt.

**Seiten im Menü** (`PhoneScreen.Page`): `LOCK`, `HOME`, `CONTACTS`, `MESSAGES`, `CHAT`, `GALLERY`, `PHOTO`, `PICK` und `APP`. `APP` ist die Hülle für jede `PhoneAppScreen`. Läuft ein Anruf, liegt die Anrufansicht darüber.

**Einheiten:** Apps rechnen in Handy-Pixeln. `PhoneScreen` verkleinert bei kleinen Fenstern und rechnet die Maus zurück. Wer Text selbst skaliert, nimmt `PhoneUi.snapScale`.

**Fehler in Apps:** Jeder Aufruf in eine App ist abgesichert (`safe`, `appCrashed`). Auch `LinkageError` wird gefangen, also Add-ons, die für eine andere Handy-Version gebaut wurden.

## 4. Anrufe

```
Client A                    Server (CallManager)                 Client B
CallRequest(B)  ─────────►  Handy da? blockiert? besetzt? voll?
                ◄─────────  CallStateMsg RINGING_OUT / RINGING_IN ─────►
                                                    ◄─────────  CallAnswer(ja)
                ◄─────────  CallStateMsg ACTIVE ───────────────►
VideoUp (Teile) ─────────►  prüft Absender und Größe, setzt zusammen
                            VideoDown ─────────────────────────►
HangUp          ─────────►  CallStateMsg ENDED ────────────────►
```

- **Ein Anruf** hat bis zu 6 Teilnehmer (`MAX_MEMBERS`), manche im Gespräch, manche klingeln noch. Er endet, wenn weniger als zwei übrig sind und bei niemandem mehr klingelt.
- **Gruppe:** Wer schon telefoniert und wieder `CallRequest` schickt, holt die Person dazu.
- Klingeln endet nach 30 Sekunden.
- **Bild:** `SelfieCamera` zeichnet die Welt ein zweites Mal aus Sicht des Handys, verkleinert, macht ein JPEG und schickt es in Teilen zu 28.000 Byte (höchstens 160.000 pro Bild, normal 10 Bilder pro Sekunde). Das Bild geht an alle im Anruf und an Spieler, die höchstens 96 Blöcke neben einem Teilnehmer stehen, denn die können es auf dessen Handy sehen.
- **Ton:** `voice/PhoneVoicePlugin` fragt `CallManager.activePeers` und leitet den Ton weiter. Wer sich ohnehin hört (Nähe, gleiche Gruppe), bekommt nichts doppelt. Diese Abfrage kommt aus einem **anderen Thread**, darum sind `ACTIVE_PEERS` und `MUTED` threadsicher.

## 5. Nachrichten und Fotos

- Text: `SendMessage` (bis 256 Zeichen) → `MessageManager` → `IncomingMessage`.
- Foto: auf 540 × 960 verkleinert, als JPEG in `PhotoChunk`-Teilen hoch (höchstens 600.000 Byte), als Ganzes hinunter.
- Empfänger offline: Der Server hält bis zu 50 Nachrichten (davon 5 Fotos) **im Arbeitsspeicher**. Nach einem Neustart des Servers sind sie weg.
- Den Verlauf speichert nur der Client.
- Bremse gegen Spam: 250 ms zwischen Nachrichten, 2 s zwischen Fotos.

## 6. Radar und Locator Bar

- `RadarManager` merkt sich, wer mit wem bis wann teilt. Zeiten sind **echte Zeit** in Millisekunden nach der Uhr des Servers. `State.now` gleicht eine falsch gehende Uhr beim Client aus (`SharedLocations.now()`).
- Einmal pro Sekunde: Abgelaufenes weg, neue Orte nur bei Bewegung ab 1 Block und nur an Berechtigte.
- `LocatorBar` zeigt normal nur `SharedLocations.locations()`. Mit `locatorBar = true` schickt `LocatorBarManager` zweimal pro Sekunde alle Spieler der Dimension.

### Blockfeed

- Beiträge, Herzen und Kommentare stehen in `data/mchandy_feed.dat`, die Bilder im Welt-Ordner `mchandy_feed/` (`<id>.jpg`, `<id>_klein.jpg`). Höchstens 200 Beiträge, der älteste fällt raus.
- Posten: `FeedClient.upload` verkleinert (groß bis 540 × 960, klein bis 144 × 256), schickt beides hintereinander in Teilen. `FeedManager` prüft Größe, JPEG-Kopf, Bildfläche und Pause (10 Sekunden) und schreibt im Hintergrund.
- Anzeigen: `Ask` holt die Liste ohne Bilder. Bilder werden erst angefragt, wenn sie auf dem Bildschirm sind, und wieder freigegeben (12 große, 80 kleine bleiben).
- Blockieren gilt in beide Richtungen: Man sieht voneinander nichts. Löschen dürfen Autor und Operatoren, unter dem eigenen Beitrag auch fremde Kommentare.
- Es wird nicht an alle verteilt: Neues von anderen kommt beim Öffnen und alle 15 Sekunden, solange Liste oder Profil offen ist.

## 7. Netzwerk

Alles steht in `net/`. `ModNetwork.register` meldet die Pakete an; große Funktionen haben eine eigene Datei mit eigener `register`-Methode.

| Datei | Zum Server | Zum Client |
| --- | --- | --- |
| `Payloads` | `CallRequest`, `CallAnswer`, `HangUp`, `NotesSync`, `CameraUse`, `CallMedia`, `VideoUp`, `SendMessage`, `PhotoChunk` | `CallStateMsg`, `CallEvent`, `PartnerPose`, `PhoneDisplay`, `VideoDown`, `IncomingMessage`, `IncomingPhoto`, `AppNotify` |
| `PrivacyPayloads` | `SetDnd`, `SetBlocked` | `BlockList`, `MissedCall` |
| `RadarPayloads` | `Share`, `Stop`, `Answer`, `Refresh` | `State`, `Moved`, `Everyone` |
| `TripodPayloads` | – | `Status` |
| `GamesPayloads` | `Submit`, `Request` | `Board` |
| `FeedPayloads` | `Ask`, `AskPhoto`, `AskComments`, `Upload`, `Like`, `Write`, `Delete` | `Posts`, `Changed`, `Photo`, `Comments`, `Uploaded`, `News` |

Regeln:

1. Ändert sich der Aufbau eines Pakets, die Nummer in `ModNetwork` (`registrar("8")`) erhöhen und im [CHANGELOG](../CHANGELOG.md) eintragen.
2. Die Kanäle sind optional. Vor dem Senden an einen Spieler `player.connection.hasChannel(TYPE)` prüfen, sonst fliegt jemand ohne die Mod raus.
3. Längen beim Lesen begrenzen. Nie einer Zahl vom Client vertrauen.
4. Client-Klassen im Paket-Code nur **in Lambdas** nennen, sonst stürzt der Server beim Laden ab.

## 8. Wo wird was gespeichert?

| Ort | Inhalt | Klasse |
| --- | --- | --- |
| `config/mchandy/settings.json` | Schalter der Einstellungen-App | `PhoneSettings` |
| `config/mchandy/messages/<spieler>_<welt>.json` | Chats | `Messages` |
| `config/mchandy/maps/<spieler>_<welt>.json` | eigene Markierungen | `Waypoints` |
| `config/mchandy/games.json` | eigene Rekorde | `GameScores` |
| `config/mchandy/apps/<modid>/…` | Daten von Add-ons | `PhoneStorageImpl` |
| `screenshots/handy/` | Fotos | `Photos`, `CameraMode` |
| Server: `config/mchandy/blocked.json` | wer wen blockiert | `PrivacyManager` |
| Welt: `data/mchandy_radar.dat` | geteilte Standorte | `RadarManager` |
| Welt: `data/mchandy_games.dat` | Bestenlisten | `GamesManager` |
| Welt: `data/mchandy_tripods.dat` | wessen Handy auf welchem Stativ steht | `TripodManager` |

## 9. Rezepte

**Neue eingebaute App:** Klasse von `PhoneAppScreen` ableiten, in `BuiltinApps.register()` anmelden (`order` 40 bis 90), Namen in beide Dateien unter `assets/mchandy/lang/`. Symbol: `PhoneIcon.pixelArt` mit 14 × 14 Zeichen.

**Neue App mit Server:**
1. `net/XyPayloads.java` mit eigener `register(PayloadRegistrar)`, eine Zeile in `ModNetwork`.
2. `server/XyManager.java`: alles prüfen (Handy da? blockiert? zu oft?), in der Welt als `SavedData` speichern, statische Listen bei `ServerStoppedEvent` leeren.
3. Client-Klasse, die den letzten Stand hält und beim Ausloggen leert, dazu die App.
4. Vorbild: `GamesPayloads`, `GamesManager`, `games/GamesApp`.

**Neuer Schalter:** `PhoneSettings.addToggle` (im Handy) bzw. `PhoneAppSettings.addToggle` (im Add-on).

**Neue Server-Einstellung:** in `MCHandyConfig` im Bereich `phone`, in README und hier eintragen.

## 10. Stolpersteine

- **LAN-Tests mit erfundenen Namen:** Ohne `server.setUsesAuthentication(false)` vor `publishServer` wirft der Server die Spieler sofort raus.
- **Schere (Scissor):** In Apps `enableScissor(g, …)` der Basisklasse nehmen. `g.enableScissor` rechnet mit Fenster-Pixeln.
- **Name der Welt:** Nachrichten und Markierungen benutzen den *Anzeigenamen* der Welt. Zwei Einzelspieler-Welten mit gleichem Namen teilen sie sich. `PhoneStorage` benutzt den Ordnernamen und hat das Problem nicht.
- **`removed()` einer App kommt erst nach dem Ausloggen**, wenn man mit offenem Handy den Server verlässt.
- **Laufende Testfenster** benutzen `build/classes`. Während sie offen sind, nicht neu bauen.
- **Zwei Uhren:** Anzeige auf dem Handy = Minecraft-Uhrzeit (`GameClock`). Dauer beim Standort-Teilen und Zeitlimits = echte Zeit.
