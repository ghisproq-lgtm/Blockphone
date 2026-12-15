# Blockphone

A smartphone for Minecraft **1.21.1** (NeoForge): live video calls, messages, camera, map, location sharing, photo feed and games. Other mods can add their own apps.

<p align="center">
  <img src="docs/images/call_in_hand.png" alt="A video call on the phone in your hand" width="400">
</p>

<p align="center">
  <img src="docs/images/video_call.png" alt="Video call" width="200">
  <img src="docs/images/group_call.png" alt="Group call" width="200">
  <img src="docs/images/maps.png" alt="Maps" width="200">
</p>

## What it does

| App | |
| --- | --- |
| Video Call | Video calls with up to 6 players. The picture is rendered live from your Minecraft world |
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

| Key | What it does |
| --- | --- |
| **P** | open and close the phone |
| **Y** | answer a call (with Xaero's Minimap: **J**) |
| **N** | decline or hang up |
| **C** | switch camera |

## Settings

| File | Value | Meaning |
| --- | --- | --- |
| `serverconfig/mchandy-server.toml` (in the world) | `keepPhoneOnDeath` | players keep their phone when they die |
| | `locatorBar` | everyone always sees all players on the bar |
| | `blockfeed` | Blockfeed on or off |
| `config/mchandy-client.toml` | `quality`, `fps`, `jpegQuality` | quality of the video picture |
| | `sendVideo` | send your own camera picture |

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

- Make your own app: [ADDONS.md](ADDONS.md) and [addon-template](addon-template)
- How it works inside: [docs/ARCHITEKTUR.md](docs/ARCHITEKTUR.md) (German)
- Build it yourself: `gradlew build` (Java 21), the result is in `build/libs/`
- Changes: [CHANGELOG.md](CHANGELOG.md)

## License

Copyright (c) 2026 ghisproq-lgtm. Blockphone is licensed under the **GNU Lesser General Public License v3.0** ([LICENSE](LICENSE), with the GPL text in [COPYING](COPYING)).

**Addons are welcome under any license.** An addon is a separate mod, and it may use the API, any other class of Blockphone, or mixins into it. Only changes to Blockphone's own code that you publish have to stay under the LGPL.

Not affiliated with Mojang, Microsoft or Apple.
