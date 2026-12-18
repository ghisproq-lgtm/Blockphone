package dev.blockphone.client.games;

/** Die drei Spiele. Die Nummer (ordinal) ist auch die Nummer im Netzwerk und auf dem Server. */
public enum GameKind {
    FALLING("falling"),
    SNAKE("snake"),
    PUZZLE("puzzle");

    /** Name in der Datei mit den eigenen Rekorden. */
    public final String key;

    GameKind(String key) {
        this.key = key;
    }

    /** Name des Spiels in der Sprache des Spielers (games.blockphone.<key>.title). */
    public String title() {
        return net.minecraft.client.resources.language.I18n.get("games.blockphone." + key + ".title");
    }

    /** Was {@link Game#count()} zaehlt (fuer Anzeigen). */
    public String countName() {
        return net.minecraft.client.resources.language.I18n.get("games.blockphone." + key + ".count");
    }

    public String blurb() {
        return net.minecraft.client.resources.language.I18n.get("games.blockphone." + key + ".blurb");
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
