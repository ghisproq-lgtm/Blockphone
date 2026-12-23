# Make your own phone apps (addons)

Other mods can add their own apps to the phone. Your app shows up on the home screen next to the built-in
ones, with its own icon, its own pages and, if you like, notifications (a popup, a number on the icon and an
entry on the lock screen).

Contents: [Quick start](#quick-start-with-the-template) · [Parts of an app](#an-app-has-three-parts) ·
[All classes](#what-you-can-use) · [Lifecycle](#when-is-what-called) · [Saving data](#saving-data) ·
[Settings](#switches-in-the-settings-app) · [Recipes](#recipes) · [Server](#apps-that-need-the-server) ·
[Map](#markers-on-the-map) · [Troubleshooting](#troubleshooting) · [Cheat sheet](#cheat-sheet)

The built-in apps use the same API.

## Quick start with the template

The folder [`addon-template`](addon-template) is a finished addon with a notes app.

1. Copy the folder `addon-template` anywhere you like and rename it.
2. Make Blockphone available, in one of two ways:
   - run `gradlew publishToMavenLocal` in the Blockphone project, or
   - put `blockphone-<version>.jar` into the `libs/` folder of the template.
3. Change `mod_id`, `mod_name` and `mod_group_id` in `gradle.properties`
   (and rename the Java package, `MOD_ID` in the main class and the folder under `assets/` to match).
4. `gradlew runClient` starts a test game with the phone and your addon. Take the phone from the creative inventory and press `P`.
5. `gradlew build` creates the finished file in `build/libs/`.

To play you need **both** files in the `mods` folder: the phone (`blockphone-….jar`) and the addon.
If your app also does something on the server (such as sending notifications), the addon has to be on the server too.

## An app has three parts

**1. Registering it** (client only):

```java
@EventBusSubscriber(modid = "myaddon", value = Dist.CLIENT)
public final class MyAddonClient {
    @SubscribeEvent
    public static void registerApps(RegisterPhoneAppsEvent event) {
        event.register(PhoneApp.builder("myaddon", "counter")
                .name(Component.translatable("app.myaddon.counter"))
                .icon(PhoneIcon.item(Items.REDSTONE, PhoneUi.ORANGE))
                .screen(CounterApp::new)
                .build());
    }
}
```

**Fabric registration** (instead of the NeoForge event above): add a client entry in `fabric.mod.json`.

```json
{ "entrypoints": { "blockphone:register_apps": ["example.PhoneAppsClient"] } }
```

```java
package example;

import dev.blockphone.api.client.PhoneAppEntrypoint;
import dev.blockphone.api.client.RegisterPhoneAppsEvent;

public final class PhoneAppsClient implements PhoneAppEntrypoint {
    @Override
    public void registerApps(RegisterPhoneAppsEvent event) {
        // Register apps with event.register(...) as shown above.
    }
}
```

Blockphone invokes this callback on the client. The original `blockphone:apps` entrypoint still accepts `java.util.function.Consumer<RegisterPhoneAppsEvent>`. Use one entrypoint per registration, not both.

**2. The page of the app:**

```java
public class CounterApp extends PhoneAppScreen {
    private int number;

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.drawString(font, "Number: " + number, x + 8, y + 8, PhoneUi.TEXT, false);
        boolean hover = inside(mouseX, mouseY, x + 8, y + 24, 60, 16);
        PhoneUi.button(g, x + 8, y + 24, 60, 16, "+1", PhoneUi.BLUE, hover);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (inside(mouseX, mouseY, x + 8, y + 24, 60, 16)) {
            number++;
            return true;
        }
        return false;
    }
}
```

**3. The name** in `assets/myaddon/lang/en_us.json` (and any other language):

```json
{ "app.myaddon.counter": "Counter" }
```

## What you can use

| Class | What for |
| --- | --- |
| `PhoneApp.builder(id)` | Describes an app: `name`, `icon`, `screen` (its own page) or `action` (do something else), `badge` (number on the icon), `visible` (only show it sometimes), `order` (position) |
| `PhoneAppScreen` | Base class for the page. Draw in `render`, handle input in `mouseClicked`, `mouseScrolled`, `keyPressed`, `charTyped`. Add Minecraft text fields and buttons with `addWidget` in `init()` |
| `PhoneIcon` | Icons: `item(Items.X, color)`, `letters("N", color)`, `texture(image, 32)`, or draw it yourself |
| `PhoneUi` | Colors (`BLUE`, `GREEN`, `TEXT`, `LIST_BG` …) and helpers (`button`, `row`, `toggle`, `roundedRect`, `circle`, `text`, `fit`, `snapScale`) in the style of the phone |
| `PhoneApps` | `open(id)` opens the phone with an app, `notify(id, title, text)` shows a notification, `isOpen(id)` |
| `GameClock` | Minecraft time as shown on the phone: `hhmm()` ("07:30"), `now()` (time of day in ticks), `dayAndTime(t)` (day and time), `shortStamp(t)`. Please use it for every time you show instead of the real clock |
| `PhoneStorage` | Saves data for all worlds (`global`) or per world (`perWorld`), without touching files. Since 0.2.0 |
| `PhoneAppSettings` | Your own switches in the settings app: `addToggle(...)`. Since 0.2.0 |
| `PhoneServerApi` | On the server: `notify(player, id, title, text)` sends a notification to the phone, `hasPhone(player)` |
| `RegisterPhoneAppsEvent` | This is where apps are registered (once when the game starts) |
| `MapMarkers`, `MapMarker` | Put your own markers on the map, open the map at a position (see below) |

All classes are in `dev.blockphone.api.client` (client) and `dev.blockphone.api` (server). All other packages are
internal and may change.

## Good to know

- **Coordinates:** `x`, `y`, `width`, `height` are the area of your app in phone pixels. Mouse coordinates
  already match, even if the phone is scaled down on small screens.
- **Header:** The phone draws the back button and the title (`title()`) at the top. Return `false` from
  `showHeader()` to get the whole screen. Override `back()` if your app has sub pages.
- **Text fields:** Create them in `init()` with `addWidget(new EditBox(...))`. `init()` runs again whenever the
  window size changes, so keep the typed text in a field (see the notes app).
  While a text field is focused, the phone keys (P, Y, N, C) do nothing.
- **Scrolling:** Clip lists with `enableScissor(g, …)` / `disableScissor(g)`, not with `g.enableScissor`.
- **Sharpness:** The phone is drawn so that every phone pixel covers whole screen pixels (setting `sharpScreen`).
  You do not have to do anything. If you scale text or items yourself (`g.pose().scale`), round the scale
  with `PhoneUi.snapScale(0.5f)`, otherwise pixels get uneven.
- **Background:** `backgroundColor()`. With a dark color the clock at the top turns white automatically.
- **Errors:** If an app throws an error, the phone closes only that app and shows a message instead of crashing
  Minecraft. The error is in the log. This also works if the addon was built for a different
  phone version (since 0.2.0).
- **Calls:** When a call comes in, the phone shows it on top of your app. Afterwards your app continues.
- **Notifications:** On the lock screen of your phone, other players only see the name of the app, never the title or text.
- **Client only:** Use `PhoneApp`, `PhoneAppScreen` and so on only from client code (classes with `Dist.CLIENT`).

## When is what called?

| When | Method |
| --- | --- |
| The app is tapped | the constructor (a new object every time), then `init()` |
| The window size changes | `init()` again, all widgets are gone before that |
| Every frame | `backgroundColor()`, `render(...)`, then the widgets, then the header on top |
| 20 times per second | `tick()` |
| Click, mouse wheel, key | `mouseClicked` …; `true` = handled |
| Back button or Esc | `back()`; `true` = I went back one page myself |
| Home screen, another app, phone closed | `removed()` |
| Click **next to** the phone | `removed()`, but the page stays on the phone in your hand: `render` and `tick` keep running, and the next time it is opened `init()` is called on the **same** object |

Anything that should still be there next time belongs in the storage or in a `static` field.

## Saving data

```java
private static final PhoneStorage DATA  = PhoneStorage.global(MyAddon.APP_ID);      // the same everywhere
private static final PhoneStorage WORLD = PhoneStorage.perWorld(MyAddon.APP_ID);    // separate per world or server

record Task(String text, boolean done) {}

int points = DATA.getInt("points", 0);                          // 0 = default value
DATA.set("points", points + 1);
Task[] list = WORLD.get("tasks", Task[].class, new Task[0]);    // records work too
WORLD.set("tasks", List.of(new Task("Get wood", false)));
WORLD.remove("tasks");
```

- Reading: `getString`, `getInt`, `getDouble`, `getBool`, `getStrings`, `get(key, Class, default)`, `has`.
- If a value has the wrong type you get the default value. Nothing crashes.
- Files are written about once per second and when the game closes, so you can call `set` as often as you like.
- The files are in `config/blockphone/apps/<modid>/`. A broken file is kept as `….kaputt`.
- Everything is stored on the player's computer and can be edited there. Money or leaderboards belong on the server.

## Switches in the settings app

```java
public static final PhoneAppSettings.Toggle SOUNDS = PhoneAppSettings.addToggle(
        ResourceLocation.fromNamespaceAndPath("myaddon", "sounds"),
        Component.translatable("settings.myaddon.sounds"),
        Component.translatable("settings.myaddon.sounds_hint"),   // grey explanation below, may be null
        true);                                                    // default: on

if (SOUNDS.get()) { ... }
```

Make it a `static` field in the class that handles `RegisterPhoneAppsEvent`, so the switch exists in time. The phone remembers the value.
If the value already lives in your own config, use the second version with `BooleanSupplier` and `Consumer<Boolean>`.

## Recipes

**A list that scrolls**

```java
private static final int ROW = 18;
private int scroll;

@Override
public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    enableScissor(g, x, y, right(), bottom());
    int rowY = y - scroll;
    for (String s : entries) {
        PhoneUi.row(g, x, rowY, right(), ROW, inside(mouseX, mouseY, x, rowY, width, ROW));
        g.drawString(font, PhoneUi.fit(s, width - 12), x + 6, rowY + 5, PhoneUi.TEXT, false);
        rowY += ROW;
    }
    disableScissor(g);
}

@Override
public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
    scroll = Mth.clamp(scroll - (int) (scrollY * 12), 0, Math.max(0, entries.size() * ROW - height));
    return true;
}

// in the click handler: int i = (int) ((mouseY - y + scroll) / ROW);
```

**Sub pages**

```java
private String opened;   // null = list

@Override
public boolean back() {
    if (opened == null) return false;   // the phone goes to the home screen
    opened = null;
    return true;
}

@Override
public Component title() {
    return opened == null ? super.title() : Component.literal(opened);
}
```

**Notification with a number on the icon:** `PhoneApps.notify(APP_ID, "Title", "Text")`. The number disappears when the app is opened.

**Only show the app on some servers:** `.visible(() -> MyClient.serverSupportsIt())`.

## Apps that need the server

Everything that several players share, or that nobody should be able to cheat, has to run on the server.

- **Just tell the player something:** `PhoneServerApi.notify(player, APP_ID, "Bank", "You received 50 emeralds")`. You do not need your own packets for that. If the text is a key from your language file (for example `"bank.myaddon.received"`), the phone shows it in the player's language.
- **Send data back and forth:** use your own NeoForge packets (`RegisterPayloadHandlersEvent`) in your addon:

```java
public record Deposit(int amount) implements CustomPacketPayload {
    public static final Type<Deposit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("myaddon", "deposit"));
    public static final StreamCodec<FriendlyByteBuf, Deposit> CODEC = StreamCodec.of(
            (buf, p) -> buf.writeVarInt(p.amount), buf -> new Deposit(buf.readVarInt()));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}

// mod bus
static void registerPackets(RegisterPayloadHandlersEvent event) {
    event.registrar("1").playToServer(Deposit.TYPE, Deposit.CODEC, (p, ctx) -> {
        ServerPlayer player = (ServerPlayer) ctx.player();
        if (!PhoneServerApi.hasPhone(player) || p.amount() <= 0) return;   // always check!
        // ... do it, then send an answer
    });
}

// in the app: PacketDistributor.sendToServer(new Deposit(10));
```

## Markers on the map

The Maps app is part of the phone. Other mods can put their own markers on it, for example shared
locations, bases or train stations.

```java
// once at startup (client), for example in FMLClientSetupEvent or RegisterPhoneAppsEvent
MapMarkers.register(ResourceLocation.fromNamespaceAndPath("myaddon", "friends"), out -> {
    for (Friend f : MyData.friends()) {
        out.accept(MapMarker.player(f.uuid(), Component.literal(f.name()), f.x(), f.z())
                .in(f.dimension()));      // only show it in this dimension (leave out = everywhere)
    }
    out.accept(MapMarker.point(120, -40, Component.literal("Base"), PhoneUi.ORANGE));
});

// open the map and center it on a position (for example a "Show on map" button)
MapMarkers.showOnMap(x, z);
```

- `MapMarker.point(x, z, name, color)`: a colored dot. `MapMarker.player(uuid, name, x, z)`: a player head.
  You can add `.in(dimension)`, `.withIcon(PhoneIcon)` (your own small icon, about 10 pixels) and `.withColor(color)`.
- Your provider is called every frame while the map is open. Only hand out lists that are ready and do
  nothing slow (no network, no files). Update the data somewhere else.
- Hovering over a marker shows its name. Tapping it shows the coordinates and the distance, and lets the player
  save it as their own marker. Markers outside the visible area are shown at the edge.
- `MapMarkers.unregister(id)` removes the markers. Registering the same ID again replaces the provider.
- The ID of the app is `MapMarkers.APP_ID` (`blockphone:maps`).

## Troubleshooting

Log messages of the phone are in German, the important ones are listed here.

| Problem | Reason |
| --- | --- |
| The app is missing on the phone | `RegisterPhoneAppsEvent` never reached you: check `@EventBusSubscriber(modid = …, value = Dist.CLIENT)` and `static`. The log says "app … registered" when it worked |
| The game does not start: "is already registered" | two apps with the same ID |
| The server crashes at startup | client class used in shared code. Use `PhoneApp…` only in classes with `Dist.CLIENT` |
| The icon is labelled `app.myaddon.xy` | the translation is missing in `lang/en_us.json` |
| "app … crashed" | the exact error is in the log (`latest.log`) |
| Typed text is gone after resizing the window | restore the old text in `init()`, see the notes app |
| `dev.blockphone:blockphone` not found | run `gradlew publishToMavenLocal` in the Blockphone project or put the jar into `libs/` |

## Cheat sheet

```
Packages       dev.blockphone.api.client (client only), dev.blockphone.api (server). Everything else is internal.
Register       RegisterPhoneAppsEvent (mod bus, Dist.CLIENT) -> event.register(PhoneApp.builder(ns, path).name().icon().screen(X::new).build())
Page           class X extends PhoneAppScreen; render() is required; area x, y, width, height, right(), bottom(); about 138 pixels wide
Input          mouseClicked/mouseScrolled/keyPressed/charTyped, true = handled; coordinates are already phone pixels
Widgets        only in init() with addWidget(); init() runs more than once
Clipping       enableScissor(g, ...) of the base class, never g.enableScissor
Colors         PhoneUi constants; g.drawString(font, ..., false) without shadow; shorten long text with PhoneUi.fit
Saving         PhoneStorage.global(id) / perWorld(id)
Switches       PhoneAppSettings.addToggle(id, name, hint, default)
Time           GameClock, not the real clock
From server    PhoneServerApi.notify(player, appId, title, text); otherwise your own packets, check everything on the server
Template       addon-template (copy it, change mod_id and package names), build with gradlew build
Try it         gradlew runClient, phone from the creative inventory, key P
```
