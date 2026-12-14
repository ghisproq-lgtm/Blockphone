# Ghis Phone

**The phone that feels like Minecraft.** Real pixels instead of smooth graphics, in-game time on the clock, a 3D phone in your hand, and a camera that shows your actual world.

A smartphone for Minecraft **1.21.1** (NeoForge): live video calls, messages, camera, map, location sharing, photo feed and games. Other mods can add their own apps.

**[Deutsch weiter unten](#deutsch)**

## What it does

| App | |
| --- | --- |
| FaceTime | Video calls with up to 6 players. The picture is rendered live from your Minecraft world |
| Messages | Text and photos, also to players who are offline |
| Camera, Photos | Front and back camera, zoom, timer, gallery |
| Maps | Map of your surroundings, markers, optional sync with Xaero's maps |
| Radar | Share your location with friends, live or for a limited time |
| Blockfeed | Post photos, likes, comments, profiles, shared by everyone on the server |
| Games | Three small games with a server leaderboard |

Also: a tripod for the phone, do not disturb, blocking players.

## Install

1. Put the jar into `mods/`, the **same version on the server and for every player**.
2. Optional: Simple Voice Chat for sound during calls.
3. Craft the phone or use `/give @s mchandy:phone`. Open it with **P**.

## Is it safe?

You can check it yourself:

- **The full source code is here.** Releases are built by GitHub from this code and come with a SHA-256 checksum.
- **The camera only films the Minecraft world.** The mod never uses your webcam.
- **The mod does not access your microphone.** Voice comes from Simple Voice Chat, if you installed it.
- **No connections of its own.** Everything goes through the Minecraft server you are playing on. The game itself loads the skins of offline players from Mojang.
- **No other programs are started.** The button "Open folder" only shows your photo folder.
- **Files:** settings and chats in `config/mchandy/`, photos in `screenshots/handy/`, shared data in the world folder on the server.

Please download the mod only from the links on this page. If someone sends you the jar in a chat, do not run it.

Show the checksum of your file on Windows:

```powershell
Get-FileHash mchandy-<version>.jar
```

## For developers

- Make your own app: [ADDONS.md](ADDONS.md) and [addon-template](addon-template) (German)
- How it works inside: [docs/ARCHITEKTUR.md](docs/ARCHITEKTUR.md) (German)
- Build it yourself: `gradlew build` (Java 21), the result is in `build/libs/`
- Changes: [CHANGELOG.md](CHANGELOG.md) (German)

## License

All rights reserved, see [LICENSE](LICENSE). Not affiliated with Mojang, Microsoft or Apple.

---

# Deutsch

**Das Handy, das sich nach Minecraft anfühlt.** Echte Pixel statt glatter Grafik, Minecraft-Uhrzeit, ein 3D-Handy in der Hand und eine Kamera, die deine echte Spielwelt zeigt.

Ein Handy für Minecraft **1.21.1** (NeoForge): Videoanrufe mit Live-Bild, Nachrichten, Kamera, Karte, Standort teilen, Fotos posten und Spiele. Andere Mods können eigene Apps dazubauen.

## Installieren

1. Die Jar in den Ordner `mods/` legen, **auf dem Server und bei allen Spielern dieselbe Version**.
2. Für Ton im Anruf zusätzlich Simple Voice Chat (optional).
3. Handy herstellen oder `/give @s mchandy:phone`. Öffnen mit **P**.

| Taste | Wirkung |
| --- | --- |
| **P** | Handy öffnen und schließen |
| **Y** | Anruf annehmen (mit Xaero's Minimap: **J**) |
| **N** | ablehnen oder auflegen |
| **C** | Kamera wechseln |

## Ist das sicher?

Du kannst es selbst nachprüfen:

- **Der ganze Code liegt hier.** GitHub baut die Downloads aus genau diesem Code, mit SHA-256-Prüfsumme.
- **Die Kamera filmt nur die Minecraft-Welt.** Deine Webcam wird nie benutzt.
- **Die Mod greift nicht auf dein Mikrofon zu.** Der Ton kommt von Simple Voice Chat, wenn du es installiert hast.
- **Keine eigenen Verbindungen.** Alles läuft über den Minecraft-Server, auf dem du spielst. Skins von Spielern, die offline sind, lädt das Spiel selbst bei Mojang.
- **Es werden keine anderen Programme gestartet.** „Ordner öffnen“ zeigt dir nur deinen Foto-Ordner.
- **Dateien:** Einstellungen und Chats in `config/mchandy/`, Fotos in `screenshots/handy/`, gemeinsame Daten im Welt-Ordner auf dem Server.

Lade die Mod nur über die Links auf dieser Seite. Schickt dir jemand die Jar in einem Chat, starte sie nicht.

## Einstellungen

| Datei | Wert | Bedeutung |
| --- | --- | --- |
| `serverconfig/mchandy-server.toml` (in der Welt) | `keepPhoneOnDeath` | Handy bleibt beim Tod |
| | `locatorBar` | alle sehen immer alle Spieler auf der Leiste |
| | `blockfeed` | Blockfeed an oder aus |
| `config/mchandy-client.toml` | `quality`, `fps`, `jpegQuality` | Qualität des Videobilds |
| | `sendVideo` | eigenes Kamerabild senden |
