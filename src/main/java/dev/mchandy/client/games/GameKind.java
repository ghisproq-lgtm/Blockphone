package dev.mchandy.client.games;

/** Die drei Spiele. Die Nummer (ordinal) ist auch die Nummer im Netzwerk und auf dem Server. */
public enum GameKind {
    FALLING("falling", "Blocksturz", "Reihen", "Blöcke drehen und stapeln, volle Reihen verschwinden."),
    SNAKE("snake", "Ssschlange", "Äpfel", "Der Creeper-Kopf frisst Äpfel und wird länger. Nicht anstoßen!"),
    PUZZLE("puzzle", "Baufeld", "Formen", "Formen aufs 8x8-Feld ziehen, volle Reihen und Spalten verschwinden.");

    /** Name in der Datei mit den eigenen Rekorden. */
    public final String key;
    public final String title;
    /** Was {@link Game#count()} zaehlt (fuer Anzeigen). */
    public final String countName;
    public final String blurb;

    GameKind(String key, String title, String countName, String blurb) {
        this.key = key;
        this.title = title;
        this.countName = countName;
        this.blurb = blurb;
    }

    public byte id() {
        return (byte) ordinal();
    }

    public static GameKind byId(int id) {
        GameKind[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }

    Game create() {
        return switch (this) {
            case FALLING -> new FallingBlocks();
            case SNAKE -> new SnakeGame();
            case PUZZLE -> new BlockPuzzle();
        };
    }
}
