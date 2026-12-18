# Template: phone addon

A small addon with a **notes app** for the phone (Minecraft 1.21.1, NeoForge). Copy it and change whatever you like.

## Getting started

1. Make Blockphone available, in one of two ways:
   - run `gradlew publishToMavenLocal` in the Blockphone project, or
   - put `blockphone-<version>.jar` into the `libs/` folder.
2. `gradlew runClient` starts a test game. Take the phone from the creative inventory (tools), press `P` and tap "Notes".
3. Type `/notizen ping` in the game: the phone gets a notification from the server.
4. `gradlew build` creates `build/libs/handynotizen-1.0.0.jar`.

## The files

The names are German: "Notizen" means notes, "Handy" means phone.

| File | Content |
| --- | --- |
| `client/NotizenClient.java` | registers the app (name, icon, page) and a switch in the settings |
| `client/NotizenApp.java` | the page of the app: list, text field, saving with `PhoneStorage` |
| `HandyNotizen.java` | main class and the command `/notizen ping` (notification from the server) |
| `assets/handynotizen/lang/*.json` | texts in English and German |
| `gradle.properties` | name, ID and version of the addon |

## Make it your own

1. Change `mod_id`, `mod_name` and `mod_group_id` in `gradle.properties`.
2. Rename the Java package (`com.example.handynotizen`), `MOD_ID` in the main class and the folder
   `assets/handynotizen` to match.
3. Change `NotizenApp` or write a new class that extends `PhoneAppScreen`.

Everything the API can do is described in [ADDONS.md](../ADDONS.md).

To play you need both files in the `mods` folder: the phone and the addon.
