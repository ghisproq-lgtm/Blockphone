# Blockphone

A smartphone for Minecraft **1.21.1** (NeoForge or Fabric): live video calls, messages, camera, map, location sharing, photo feed and games. Other mods can add their own apps.

<p align="center">
  <img src="docs/images/call_in_hand.png" alt="A video call on the phone in your hand" width="400">
</p>

<p align="center">
  <img src="docs/images/video_call.png" alt="Video call" width="200">
  <img src="docs/images/group_call.png" alt="Group call" width="200">
  <img src="docs/images/maps.png" alt="Maps" width="200">
</p>

## During a call

Tap the home bar to open another app such as Radar. Tap the green timer to return to the call. Turn on **Settings → Mini call** for a floating video. Drag it while the phone is open. You can keep talking with the phone in your inventory and press P to reopen it.

## What it does

| App | |
| --- | --- |
| Video Call | Video calls with up to 6 players. The picture is rendered live from your Minecraft world |
| Messages | Text and photos, also to players who are offline |
| Camera, Photos | Front and back camera, zoom, timer, gallery |
| Maps | Map of your surroundings, markers, optional sync with Xaero's maps |
| Radar | Share your location live or for a limited time. Sneaking hides you from Radar, Maps and the locator bar. The timer keeps running. |
| Blockfeed | Post photos, likes, comments, profiles, shared by everyone on the server |
| Games | Three small games with a server leaderboard |
| Totem | Put a Totem of Undying into your phone: it saves you while the phone is in your off hand |

Also: a tripod for the phone, do not disturb, blocking players.

## Install

1. Put the jar into `mods/`, the **same version on the server and for every player**.
2. Optional: Simple Voice Chat for sound during calls.
3. Craft the phone, take it from the "Blockphone" creative tab or use `/give @s blockphone:phone`. Open it with **P**.
   Recipe: dye top middle; iron ingot, glass pane, iron ingot in the middle row; redstone bottom middle. The dye sets the color of the case.

| Key | What it does |
| --- | --- |
| **P** | open and close the phone |
| **Y** | answer a call (with Xaero's Minimap: **J**) |
| **N** | decline or hang up |
| **C** | switch camera |

## Settings

| File | Value | Meaning |
| --- | --- | --- |
| `serverconfig/blockphone-server.toml` (in the world) | `keepPhoneOnDeath` | players keep their phone when they die |
| | `locatorBar` | Also show players in the same dimension. Sneaking hides players even while sharing. |
| | `blockfeed` | Blockfeed on or off |
| | `totemInPhone` | totem in the phone on or off |
| `config/blockphone-client.toml` | `quality`, `fps`, `jpegQuality` | quality of the video picture |
| | `sendVideo` | send your own camera picture |

## Is it safe?

You can check it yourself:

- **The full source code is here.** Releases are built by GitHub from this code and come with a SHA-256 checksum.
- **The camera only films the Minecraft world.** The mod never uses your webcam.
- **The mod does not access your microphone.** Voice comes from Simple Voice Chat, if you installed it.
- **No connections of its own.** Everything goes through the Minecraft server you are playing on. The game itself loads the skins of offline players from Mojang.
- **No other programs are started.** The button "Open folder" only shows your photo folder.
- **Files:** settings and chats in `config/blockphone/`, photos in `screenshots/handy/`, shared data in the world folder on the server.

Please download the mod only from the links on this page. If someone sends you the jar in a chat, do not run it.

Show the checksum of your file on Windows:

```powershell
Get-FileHash blockphone-<version>.jar
```

## For developers

- Make your own app: [ADDONS.md](ADDONS.md) and [addon-template](addon-template)
- How it works inside: [docs/ARCHITEKTUR.md](docs/ARCHITEKTUR.md) (German)
- Gradle uses JDK 25 and targets Java 21 for Minecraft 1.21.1. Build NeoForge using `gradlew --configure-on-demand :neoforge:1.21.1:build`. The JAR is in `build/libs/`.
- Build for Fabric using `gradlew --configure-on-demand :fabric:1.21.1:build`. The JAR is in `fabric/build/libs/`.
- Changes: [CHANGELOG.md](CHANGELOG.md)

## License

Copyright (c) 2026 ghisproq-lgtm. Blockphone is licensed under the **GNU Lesser General Public License v3.0** ([LICENSE](LICENSE), with the GPL text in [COPYING](COPYING)).

**Addons are welcome under any license.** An addon is a separate mod, and it may use the API, any other class of Blockphone, or mixins into it. Only changes to Blockphone's own code that you publish have to stay under the LGPL.

Not affiliated with Mojang, Microsoft or Apple.
