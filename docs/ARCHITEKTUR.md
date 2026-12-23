# Wie das Blockphone funktioniert

Für alle, die am Code arbeiten. Die Java-Pfade unten beziehen sich auf `common/src/main/java/dev/blockphone/`, sofern kein anderes Modul angegeben ist.
Eine eigene App bauen geht ohne dieses Wissen, siehe [ADDONS.md](../ADDONS.md).

## 1. Das Wichtigste in Kürze

- **Der Server entscheidet, der Client zeigt an.** Wer wen anruft, wer blockiert ist, wer welchen Standort sieht: alles prüft der Server. Der Client schickt nur Wünsche.
- **Das Handy ist ein normales Item.** Nachrichten, Einstellungen und Markierungen gehören dem Spieler, nicht dem Item. Am Item hängen nur: die Gehäusefarbe (Datenkomponente `blockphone:color`, `PhoneColor`, reine Optik) und ein eingesetztes Totem (Datenkomponente `blockphone:totem`, `PhoneTotem`). Beides geht mit dem Item mit.
- **Eingebaute Apps benutzen dieselbe Schnittstelle wie Add-ons** (`api/client`).
- **Loader**. NeoForge nutzt Ereignisse und die Enum-Erweiterung für die Armhaltung. Fabric nutzt eigene Mixins für Renderzeitpunkt, Kameraeingabe, HUD, Spielerhaltung und den Inventarverlust beim Tod.
- **Optionale Mods** (Simple Voice Chat, Xaero) stehen in eigenen Klassen, die nur geladen werden, wenn die Mod da ist.

## 2. Aufbau

- `common/src/main/` enthält Handy, Apps, Serverlogik, Paketdefinitionen, Modelle, Rezepte und Übersetzungen. Die beiden Klassen `client/PhoneEvents` und `server/PhoneEvents` bündeln die gemeinsamen Ereignisse.
- `neoforge/` enthält die NeoForge-Einstiegspunkte, Konfiguration, Registrierung und die bisherigen Testläufe.
- `fabric/` enthält die Fabric-Einstiegspunkte, Registrierung, Mixins und Konfiguration in `config/blockphone.properties`.
- Beide Module kompilieren die gemeinsamen Quellen mit Mojang-Namen. Die loaderabhängigen Klassen `Platform`, `ClientPlatform`, `net/PacketDistributor` und `net/PayloadRegistrar` verbinden sie mit dem jeweiligen Loader.
- `ClientCall` merkt sich die Minimierung pro Anruf. `PhoneScreen` verarbeitet Home und Rückkehr über die Statuszeile. `MiniCall` zeichnet das Video und speichert die relative Position beim Loslassen. Im Spiel übernimmt `CallBanner` die Anzeige.

```
Blockphone              Einstieg: Item, Konfiguration, Netzwerk, Server-Ereignisse
PhoneItem            das Item (Rechtsklick öffnet)
PhoneColor           Gehäusefarbe als Datenkomponente blockphone:color (aus dem Rezept)
BlockphoneConfig        Client- und Server-Einstellungen
api/                 ÖFFENTLICH: darf von Add-ons benutzt werden, nicht ohne Grund ändern
  PhoneServerApi       Mitteilungen vom Server, hasPhone
  client/              PhoneApp, PhoneAppScreen, PhoneUi, PhoneStorage, MapMarkers ...
net/                 Pakete (Payloads = Anrufe/Nachrichten/Fotos, dazu eine Datei pro Funktion)
server/              Serverlogik, mit Unterpaketen fuer Anrufe und Radar
  call/              Anrufzustand, Teilnehmer und verpasste Anrufe
    voice/           Optionale Anbindung an Simple Voice Chat
  radar/             Standortfreigaben und Locator Bar
client/              alles Sichtbare
  games/ maps/ radar/  die großen Apps mit eigenem Ordner
tripod/              das Stativ (Block, Block-Objekt, Server-Verwaltung); zwei Bloecke hoch, der obere (half=upper) ist unsichtbar und leitet Klicks nach unten weiter
```

### Welche Klasse macht was?

| Bereich | Klassen |
| --- | --- |
| Start auf dem Client | `client/BlockphoneClient` (Tasten, Renderer, HUD, alle Client-Ereignisse) |
| Handy als Menü | `client/PhoneScreen` (Rahmen, Navigation, Startbildschirm, Textfeld und App-Lebenszyklus) |
| Seiten im Menü | `client/PhoneContacts` (Anrufkontakte und Empfängerliste), `client/PhoneChat` (Nachrichten und Chat), `client/PhoneGallery` (Galerie, Foto und Versand). Jede Seite zeichnet sich selbst und verarbeitet ihre Klicks. |
| Sperrbildschirm und Statusleiste | `client/LockScreen` (für Menü **und** Handy in der Hand) |
| Handy in der Hand | `client/HandScreens` (Bildschirm als fertiges Bild), `client/PhoneItemRenderer` (3D-Modell), `client/PhoneView` (was zu sehen ist) |
| Handyfarbe | `PhoneColor` (Komponente), `client/PhoneTint` (3D-Gehäuse einfärben, helle Vorlage `item/phone_body_tint`), Inventar: Modell `item/phone_icon_tint` mit Ebene 1 = Rahmen, eingefärbt in `BlockphoneClient.registerItemColors`. Rezepte: `data/blockphone/recipe/phone_<farbe>.json` (16 Stück, eine Gruppe) |
| Schärfe | `client/PhoneHd` (jeder Handy-Pixel = ganze Bildpunkte) |
| Apps verwalten | `client/PhoneAppsImpl` (Liste, öffnen, Mitteilungen), `client/BuiltinApps` (eingebaute anmelden) |
| Anruf | `server/call/CallManager`, `client/ClientCall` (Zustand), `client/CallView` (Ansicht), `client/CallBanner` |
| Kamerabild | `client/SelfieCamera` (zweites Weltbild, JPEG, senden), `client/VideoCache` (empfangen), `client/AvatarCache` (Ersatzbild) |
| Foto-Modus | `client/CameraMode`, `client/Photos` |
| Arm | `client/ArmPoses`, `client/ArmPoseEnum`, `client/FirstPersonArm` |
| Nachrichten | `server/MessageManager`, `client/Messages`, `client/ChatExtras` |
| Privatsphäre | `server/PrivacyManager`, `client/PrivacyClient` |
| Radar | `server/radar/RadarManager`, `client/radar/SharedLocations`, `client/radar/RadarApp`, `client/radar/LocatorBar`, `server/radar/LocatorBarManager` |
| Karte | `client/maps/MapTiles` (Kacheln), `MapsApp`, `Waypoints`, `XaeroSync`, `XaeroAccess` |
| Blockfeed | `server/FeedManager`, `client/feed/FeedClient` (Daten, Bilder), `client/feed/FeedApp` (Seiten) |
| Spiele | `client/games/*`, `server/GamesManager` |
| Einstellungen | `client/SettingsApp` (App), `client/PhoneSettings` (Einträge, Werte), `client/ConfigScreen` (Knopf „Config“ in der Mod-Liste) |
| Töne | `client/PhoneTones` (Klingelton, Nachrichtenton, Lautstärke, Vorhören) |
| Spieler-Köpfe | `client/PlayerHeads` (Skin, auch offline) |
| Speicher für Apps | `api/client/PhoneStorage`, `client/PhoneStorageImpl` |
| Tod | `server/KeepPhoneOnDeath` |
| Totem im Handy | `PhoneTotem` (Datenkomponente, Helfer), `server/TotemManager` (einsetzen, Rettung über `LivingDeathEvent`), `client/TotemApp`, `client/TotemClient` (Tooltip) |
| Fortschritte | `server/PhoneAdvancements` (vergibt), Dateien in `data/blockphone/advancement/blockphone/` (`minecraft:impossible`, nur der Server löst aus) |
| Verpasste Anrufe (offline) | `server/call/MissedCalls`, `net/MissedCallPayloads`, Anzeige über `client/PhoneNotifications.missedCalls` |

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
- **Ton:** `server/call/voice/PhoneVoicePlugin` fragt `CallManager.activePeers` und leitet den Ton weiter. Wer sich ohnehin hört (Nähe, gleiche Gruppe), bekommt nichts doppelt. Diese Abfrage kommt aus einem **anderen Thread**, darum sind `ACTIVE_PEERS` und `MUTED` threadsicher.

## 5. Nachrichten und Fotos

- Text: `SendMessage` (bis 256 Zeichen) → `MessageManager` → `IncomingMessage`.
- Foto: auf 540 × 960 verkleinert, als JPEG in `PhotoChunk`-Teilen hoch (höchstens 600.000 Byte), als Ganzes hinunter.
- Empfänger offline: Der Server hält bis zu 50 Nachrichten (davon 5 Fotos) **im Arbeitsspeicher**. Nach einem Neustart des Servers sind sie weg.
- Den Verlauf speichert nur der Client.
- Bremse gegen Spam: Der Client schickt höchstens alle 400 ms eine Nachricht und alle 3 s ein Foto, der Rest wartet in der Schlange. Der Server erlaubt im Schnitt 250 ms und 2 s, mit kleinem Puffer für Netzwerk-Ruckler.

## 6. Radar und Locator Bar

- `RadarManager` merkt sich, wer mit wem bis wann teilt. Zeiten sind **echte Zeit** in Millisekunden nach der Uhr des Servers. `State.now` gleicht eine falsch gehende Uhr beim Client aus (`SharedLocations.now()`).
- Einmal pro Sekunde: Abgelaufenes weg, neue Orte nur bei Bewegung ab 1 Block und nur an Berechtigte.
- `LocationVisibility.sneaking` gilt für Radar, die nahen Spieler in Maps und die Locator Bar. Beim Schleichen löscht der Server den gespeicherten Ort und schickt den Empfängern eine neue Liste ohne diesen Spieler. Beim Aufstehen kommt der aktuelle Ort zurück. Die Freigabe läuft unverändert weiter, auch beim Ausloggen bleibt der versteckte Ort gelöscht.
- `LocatorBar` zeigt normal nur `SharedLocations.locations()`. Mit `locatorBar = true` schickt `LocatorBarManager` zweimal pro Sekunde zusätzlich sichtbare Spieler der Dimension.

### Blockfeed

- Beiträge, Herzen und Kommentare stehen in `data/blockphone_feed.dat`, die Bilder im Welt-Ordner `blockphone_feed/` (`<id>.jpg`, `<id>_klein.jpg`). Höchstens 200 Beiträge, der älteste fällt raus.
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
| `TotemPayloads` | `Use` | – |

Regeln:

1. Ändert sich der Aufbau eines Pakets, die Nummer in `ModNetwork` (`VERSION = "11"`) erhöhen und im [CHANGELOG](../CHANGELOG.md) eintragen.
2. Die Kanäle sind optional. Vor dem Senden an einen Spieler `player.connection.hasChannel(TYPE)` prüfen, sonst fliegt jemand ohne die Mod raus.
3. Längen beim Lesen begrenzen. Nie einer Zahl vom Client vertrauen.
4. Client-Klassen im Paket-Code nur **in Lambdas** nennen, sonst stürzt der Server beim Laden ab.

## 8. Wo wird was gespeichert?

| Ort | Inhalt | Klasse |
| --- | --- | --- |
| `config/blockphone/settings.json` | Schalter der Einstellungen-App, gewählte Töne und Lautstärke | `PhoneSettings`, `PhoneTones` |
| `config/blockphone/messages/<spieler>_<welt>.json` | Chats | `Messages` |
| `config/blockphone/maps/<spieler>_<welt>.json` | eigene Markierungen | `Waypoints` |
| `config/blockphone/games.json` | eigene Rekorde | `GameScores` |
| `config/blockphone/apps/<modid>/…` | Daten von Add-ons | `PhoneStorageImpl` |
| `screenshots/handy/` | Fotos | `Photos`, `CameraMode` |
| Server: `<Welt>/blockphone/blocked.json` | wer wen blockiert | `PrivacyManager` |
| Welt: `data/blockphone_radar.dat` | geteilte Standorte | `RadarManager` |
| Welt: `data/blockphone_games.dat` | Bestenlisten | `GamesManager` |
| Welt: `data/blockphone_tripods.dat` | wessen Handy auf welchem Stativ steht | `TripodManager` |
| Welt: `blockphone/missed_calls.json` | verpasste Anrufe offline Spieler | `MissedCalls` |

## 9. Rezepte

**Neue eingebaute App:** Klasse von `PhoneAppScreen` ableiten, in `BuiltinApps.register()` anmelden (`order` 40 bis 90), Namen in beide Dateien unter `assets/blockphone/lang/`. Symbol: `PhoneIcon.pixelArt` mit 14 × 14 Zeichen.

**Neue App mit Server:**
1. `net/XyPayloads.java` mit eigener `register(PayloadRegistrar)`, eine Zeile in `ModNetwork`.
2. `server/XyManager.java`: alles prüfen (Handy da? blockiert? zu oft?), in der Welt als `SavedData` speichern, statische Listen bei `ServerStoppedEvent` leeren.
3. Client-Klasse, die den letzten Stand hält und beim Ausloggen leert, dazu die App.
4. Vorbild: `GamesPayloads`, `GamesManager`, `games/GamesApp`.

**Neuer Schalter:** `PhoneSettings.addToggle` (im Handy) bzw. `PhoneAppSettings.addToggle` (im Add-on).

**Neue Server-Einstellung:** in `BlockphoneConfig` im Bereich `phone`, in README und hier eintragen. Für den Config-Bildschirm der Mod-Liste `blockphone.configuration.<name>` und `….tooltip` in beide Sprachdateien.

**Neue Melodie:** in `PhoneTones.RINGTONES` bzw. `MESSAGE_TONES` anhängen (nicht an erster Stelle, die erste ist der Standard), Name `settings.blockphone.tone.<id>` in beide Sprachdateien.

## 10. Stolpersteine

- **LAN-Tests mit erfundenen Namen:** Ohne `server.setUsesAuthentication(false)` vor `publishServer` wirft der Server die Spieler sofort raus.
- **Schere (Scissor):** In Apps `enableScissor(g, …)` der Basisklasse nehmen. `g.enableScissor` rechnet mit Fenster-Pixeln.
- **Name der Welt:** Nachrichten und Markierungen benutzen den *Anzeigenamen* der Welt. Zwei Einzelspieler-Welten mit gleichem Namen teilen sie sich. `PhoneStorage` benutzt den Ordnernamen und hat das Problem nicht.
- **`removed()` einer App kommt erst nach dem Ausloggen**, wenn man mit offenem Handy den Server verlässt.
- **Laufende Testfenster** benutzen `build/classes`. Während sie offen sind, nicht neu bauen.
- **Zwei Uhren:** Anzeige auf dem Handy = Minecraft-Uhrzeit (`GameClock`). Dauer beim Standort-Teilen und Zeitlimits = echte Zeit.
