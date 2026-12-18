# Changelog

Newest first. The server and all players need the same version.

## 0.4.4 (Minecraft 1.21.1)
- Fabric and NeoForge share apps, calls, messages, Radar and tripod logic. Stonecutter manages the version branches.
- Use the home bar to switch apps during a call and tap the green timer to return. Enable a draggable video overlay in Settings.
- Fixed Fabric's location sharing channel check. Both loaders include optional Simple Voice Chat integration.

## 0.4.3
- The mod ID is now `blockphone`. Java packages and Maven coordinates use `dev.blockphone`. Update and rebuild add-ons for the new names. Existing worlds and settings require manual migration.
- Shared sources for NeoForge and Fabric. The Fabric development build currently contains the phone item. Calls and Radar now have dedicated server packages.

## 0.4.2
- Sneaking hides you from Radar, Maps and the locator bar. Stand up to resume sharing if the original timer has not expired.
- Chat, contacts and the gallery now handle their own rendering and input. The add-on API is unchanged.

## 0.4.1
- The display faces the player holding the phone in third person. First-person rendering stays the same.

## 0.4.0
- **Phone colors:** new recipe (dye on top, iron ingot – glass pane – iron ingot, redstone at the bottom), 16 colors, shown in the inventory, in your hand and on the tripod.
- New **Blockphone** creative tab. Phone and tripod recipes now show up in the recipe book.
- **Tripod:** the head and the phone are clickable now, and mounting the phone shows which key opens it.
- **Totem in the phone:** put a Totem of Undying into the phone with the new Totem app. It saves you once, but only while the phone is in your off hand. A real totem in your hand is used first. Server option `totemInPhone`.
- **Sounds:** pick a ringtone and a message tone (6 each) with preview and volume in Settings → Sounds.
- **Config button** in the mod list.
- **Advancements:** new Blockphone tab with 9 advancements.
- Calls you missed while offline show up as a notification when you log in.
- Server and all players need this version (network 9).

## 0.3.10
- Blockphone is now open source under the **LGPL-3.0**. Addons may use any license.

## 0.3.9
- New name: **Blockphone**. The internal ID is still `mchandy`, so worlds and settings keep working.
- The call app is now called **Video Call**.

## 0.3.8
- The Radar and Games apps are now in English and German, depending on your game language.
- Log messages and the comments in the config files are in English.

## 0.3.4
- The key settings now show the new name too.

## 0.3.3
- The mod is now called **Ghis Phone**. The internal ID is still `mchandy`, so worlds and settings keep working.

## 0.3.0
- **Blockfeed**, a new app: post photos with a caption, likes, comments and profiles, shared by everyone on the server.
- You get a notification when someone likes or comments on your photo.
- Server setting `blockfeed = false` turns the app off for everyone.
- Players who are offline now show their real skin instead of Steve or a grey square.

## 0.2.0
- **Addons**: your own switches in the settings app (`PhoneAppSettings`), simple saving for all worlds or per world (`PhoneStorage`), new helpers `PhoneUi.toggle`, `snap` and `snapScale`.
- **Addons**: if an addon does not fit the phone version, only its app closes instead of the whole game.
- **Radar**: location sharing now uses real time instead of game time.

## 0.1.0
- First version: calls, group calls, messages, camera, photos, maps, radar, tripod, games, locator bar and the addon API.
