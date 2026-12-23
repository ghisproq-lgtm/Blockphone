package dev.blockphone.server;

import net.minecraft.server.MinecraftServer;

/**
 * Minecraft 26.4 sucht gespeicherte Daten in einem neuen Ordner und nimmt beim Umstellen alter Welten nur die
 * eigenen Dateien mit. Ohne das hier waeren Blockfeed, Bestenlisten, Radar und Stative nach dem Wechsel leer.
 */
public final class WorldUpgrade {
    private WorldUpgrade() {}

//? if >=26.4 {
/*    private static final String[] FILES = {"blockphone_feed", "blockphone_games", "blockphone_radar", "blockphone_tripods"};
    private static java.nio.file.Path done;

    /^* Vor dem ersten Lesen aufrufen. Kopiert nur, was am neuen Ort noch fehlt; die alten Dateien bleiben liegen. ^/
    public static void run(MinecraftServer server) {
        java.nio.file.Path root = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize();
        if (root.equals(done)) return;
        done = root;
        java.nio.file.Path target = root.resolve("dimensions/minecraft/overworld/data/minecraft");
        for (String name : FILES) {
            java.nio.file.Path from = root.resolve("data").resolve(name + ".dat"), to = target.resolve(name + ".dat");
            if (!java.nio.file.Files.isRegularFile(from) || java.nio.file.Files.exists(to)) continue;
            try {
                java.nio.file.Files.createDirectories(target);
                java.nio.file.Files.copy(from, to);
                com.mojang.logging.LogUtils.getLogger().info("Blockphone: took over {} from the older world format", name);
            } catch (java.io.IOException e) {
                com.mojang.logging.LogUtils.getLogger().warn("Blockphone: could not take over {} from the older world format", name, e);
            }
        }
    }

    public static void reset() {
        done = null;
    }
*///?} else {
    public static void run(MinecraftServer server) {}

    public static void reset() {}
//?}
}
