# Änderungen

Neueste zuerst. Bei jedem Commit mit Änderungen geht die Version hoch.
„Netzwerk“ ist die Nummer aus `ModNetwork`: Server und Spieler brauchen dieselbe.

## 0.3.3 (15.12.2026, Netzwerk 8)
- Die Mod heißt vorläufig **Ghis Phone**. Die interne ID bleibt `mchandy`, Welten und Einstellungen passen weiter.

## 0.3.2 (15.12.2026, Netzwerk 8)
- Nur Projekt: Export für GitHub repariert. Am Spiel ändert sich nichts.

## 0.3.1 (15.12.2026, Netzwerk 8)
- Nur Entwicklung: Testlauf `runClientTestHand` zeigt das Handy von außen in der Hand. Am Spiel ändert sich nichts.

## 0.3.0 (15.12.2026, Netzwerk 8)
- **Blockfeed**, neue Grund-App: Fotos vom Handy mit Text posten, Herzen, Kommentare, Profile. Alle auf dem Server sehen dieselben Beiträge.
- Mitteilung, wenn jemand dein Foto mag oder kommentiert.
- Server-Einstellung `blockfeed = false` schaltet die App für alle ab.
- **Köpfe** von Spielern, die offline sind, zeigen jetzt ihren echten Skin (Blockfeed, Radar, Maps, Spiele, Nachrichten) statt Steve oder einer grauen Fläche.

## 0.2.0 (14.12.2026, Netzwerk 7)
- **Add-ons**: eigene Schalter in der Einstellungen-App (`PhoneAppSettings`), einfaches Speichern für alle Welten oder pro Welt (`PhoneStorage`), neue Helfer `PhoneUi.toggle`, `snap`, `snapScale`.
- **Add-ons**: Passt ein Add-on nicht zur Handy-Version, geht nur seine App zu statt das ganze Spiel.
- **Radar**: Standort teilen läuft nach echter Zeit statt Spielzeit. Laufendes Teilen aus alten Welten wird umgerechnet.
- Einstellungen-App scrollt genau bis zum Ende.
- Drei verbundene Testfenster zum Ausprobieren (`runPlay1` bis `runPlay3`).
- Dokumentation neu geordnet und ausgebaut.

## 0.1.0 (bis 14.12.2026, Netzwerk 1 bis 6)
- Alles davor: Anrufe, Gruppenanrufe, Nachrichten, Kamera, Fotos, Maps, Radar, Stativ, Spiele, Locator Bar, Add-on-Schnittstelle.
