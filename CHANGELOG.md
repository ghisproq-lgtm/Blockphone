# Changelog

Newest first. The server and all players need the same version.

## 0.5.1 (Minecraft 1.21.1, 26.4 and 26.4.1, protocol 11)

### Added

- **Minecraft 26.4 support** on Fabric, alongside 1.21.1 and 26.4.1.
- **Aim your phone arm** during video calls: Hold Left Alt and move the mouse, just like in the camera app. You can now change this key in Minecraft's Controls menu.
- **Chat drafts** are kept separately for each contact until you log out.

### Changed

- **Better FPS in calls:** The world is no longer drawn a second time while your camera is off, or while it rings with the phone put away.
- **Iris shaders** now work with the phone camera on 26.4 and newer.
- **Your own character** now shows up in front-camera video calls, without a name tag. On Fabric 1.21.1 it was missing in selfies too.
- **Older worlds:** Blockfeed, leaderboards, Radar and tripods from 1.21.1 are carried over to 26.4 and newer.

### Fixed

- Fabric 26.4 and 26.4.1 now include the Fabric API modules required at startup.
- **Sodium:** The world no longer flickers while the phone camera is running (26.4 and newer).
- **Arm position:** Your arm no longer stays in the selfie pose after a call or the camera app.
- **Video calls** no longer freeze when a single camera frame fails. Video stops right away when a player dies.
- **Messages and photos** sent in quick succession now all arrive.
- **Photos** no longer end up in the wrong world's chat when you switch servers.
- **Phone shortcuts** no longer trigger while you type during an incoming call.
- **Tripods and Radar (Fabric):** After logging in, your phone on the tripod is recognized again, and friends no longer see you as offline.
- **Radar:** "Show on map" only appears when your friend is in the same dimension.
- **Tripods:** Your character now also shows up when you stand in front of the back camera (Fabric and NeoForge 26.4.1).
- **Gravestone mods (Fabric):** Your phone is no longer lost when you die.
- **Missed calls** show who called again. The name was missing if the other player hung up first.
- **Black horizon (1.21.1):** Video calls no longer show a black strip along the horizon.
- **Security:** A crafted camera image can no longer crash other players.

### Important

- Update the server and all players to **0.5.1** together.
- Use **Java 21** for Minecraft 1.21.1 and **Java 25** for 26.4 and 26.4.1.
- **Known limit:** Photos still waiting to be sent are lost if you leave the server right away.

## 0.5.0 (Minecraft 1.21.1 and 26.4.1, protocol 11)

**Before updating** – Upgrade the server and clients together to 0.5.0. Choose the file matching your loader and Minecraft version. Use Java 21 for 1.21.1 and Java 25 for 26.4.1.

### Camera and video calls

- On Minecraft 26.4.1, hold Left Alt and move the mouse to swing your selfie arm from the shoulder. The phone follows your hand. Controls on 1.21.1 stay the same.
- On Fabric 26.4.1, selfies show your character without a name tag. Moving blocks appear in the camera again. Fixed a crash when leaving a video call.
- With Simple Voice Chat installed, speakerphone lets people within ten blocks of the phone or tripod join the conversation. Video calls still work without the voice mod.
- Losing your last phone takes you out of the call. Exiting the camera resets your arm pose even if you just lost the phone.

### Location and privacy

- Blocking someone ends location sharing both ways. Their marker disappears from Radar, Maps and the Blockphone locator bar. After unblocking, you both choose whether to share again.
- Each world now keeps its own block list and imports existing global entries on first use. The phone displays confirmed blocks and tells you when the list is full.

### Controls and compatibility

- Fabric and NeoForge now support Minecraft 26.4.1. Fixed phone clicks and dragging, clipping at small interface sizes and duplicate tripod drops.
- The phone reads Blockfeed and totem availability from the server. Fabric add-ons can register apps through a new entrypoint. The previous entrypoint still works.

## 0.4.8-dev (Minecraft 26.4.1 and 1.21.1, protocol 10)
- On 26.4.1, hold Left Alt to pivot your selfie arm at the shoulder. The phone follows the arc without idle bobbing. Existing 1.21.1 camera controls are unchanged.
- Fabric 26.4.1 now shows your avatar in selfies without its name tag and renders moving blocks again. Fixed a crash when leaving a video call.
- On 26.4.1, fixed camera state timing on NeoForge and clipping in small phone views. Breaking a mounted tripod now drops only one tripod.

## 0.4.7-dev (Minecraft 26.4.1 and 1.21.1, protocol 10)
- Fixed left, right and middle mouse input on the lock screen, in apps and while dragging on 26.4.1. Fixed phone and tripod rendering.
- Hold Left Alt and move the mouse to adjust the camera angle in camera mode and video calls.
- Turn on speakerphone during a call to let players within ten blocks of the phone or tripod hear and join the conversation through Simple Voice Chat.

## 0.4.6-dev (Minecraft 26.4.1 and 1.21.1)
- The 26.4.1 port now builds for Fabric and NeoForge. The 1.21.1 builds remain available.
- Recipes and recipe advancements use the new 26.4.1 data format. NeoForge uses the current HUD, model, input and tripod APIs.
- The Fabric 1.21.1 client launches. In-game verification of the 26.4.1 port is not complete.

## 0.4.5-dev
- Development branch for Minecraft 26.4.1. The port does not compile yet. Use 0.4.4 for Minecraft 1.21.1.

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
