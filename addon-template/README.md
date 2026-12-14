# Vorlage: Add-on fürs MC-Handy

Ein kleines Add-on mit einer **Notizen-App** fürs MC-Handy (Minecraft 1.21.1, NeoForge). Zum Kopieren und Umbauen.

## Loslegen

1. Das Handy bereitstellen, eine der beiden Möglichkeiten:
   - im Handy-Projekt `gradlew publishToMavenLocal` ausführen, oder
   - `mchandy-<version>.jar` in den Ordner `libs/` legen.
2. `gradlew runClient` startet ein Testspiel. Handy aus dem Kreativ-Inventar (Werkzeuge) nehmen, `P` drücken, „Notizen“ antippen.
3. Im Spiel `/notizen ping` eingeben: Das Handy bekommt eine Mitteilung vom Server.
4. `gradlew build` baut `build/libs/handynotizen-1.0.0.jar`.

## Die Dateien

| Datei | Inhalt |
| --- | --- |
| `client/NotizenClient.java` | meldet die App beim Handy an (Name, Symbol, Seite) und einen Schalter in den Einstellungen |
| `client/NotizenApp.java` | die Seite der App: Liste, Textfeld, Speichern mit `PhoneStorage` |
| `HandyNotizen.java` | Hauptklasse und der Befehl `/notizen ping` (Mitteilung vom Server) |
| `assets/handynotizen/lang/*.json` | Texte auf Deutsch und Englisch |
| `gradle.properties` | Name, ID und Version des Add-ons |

## Eigenes Add-on daraus machen

1. In `gradle.properties` `mod_id`, `mod_name` und `mod_group_id` ändern.
2. Den Java-Paketnamen (`com.example.handynotizen`), `MOD_ID` in der Hauptklasse und den Ordner
   `assets/handynotizen` passend umbenennen.
3. `NotizenApp` umbauen oder eine neue Klasse von `PhoneAppScreen` ableiten.

Alle Möglichkeiten der Schnittstelle stehen in `ADDONS.md` im Handy-Projekt.

Zum Spielen kommen beide Dateien in den `mods`-Ordner: das Handy und das Add-on.
