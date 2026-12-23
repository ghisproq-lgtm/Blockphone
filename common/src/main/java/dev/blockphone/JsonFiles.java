package dev.blockphone;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.Set;

/** Gemeinsame JSON-Dateien von Client und Server. */
public final class JsonFiles {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<Path> PROTECTED = new HashSet<>();

    private JsonFiles() {}

    public static synchronized <T> T read(Path file, Type type) throws IOException {
        Path key = file.toAbsolutePath().normalize();
        try (var reader = Files.newBufferedReader(file)) {
            T value = GSON.fromJson(reader, type);
            if (value == null) throw new IOException("Empty JSON: " + file);
            PROTECTED.remove(key);
            return value;
        } catch (IOException | RuntimeException failure) {
            PROTECTED.add(key);
            try {
                backup(file);
                PROTECTED.remove(key);
            } catch (IOException | RuntimeException backupFailure) {
                failure.addSuppressed(backupFailure);
            }
            throw failure;
        }
    }

    private static void backup(Path file) throws IOException {
        if (!Files.isRegularFile(file)) throw new IOException("Cannot back up " + file);
        for (int i = 0; ; i++) {
            String suffix = i == 0 ? ".kaputt" : ".kaputt." + i;
            try {
                Files.copy(file, file.resolveSibling(file.getFileName() + suffix));
                return;
            } catch (FileAlreadyExistsException occupied) {
                // Aeltere Sicherungen behalten.
            }
        }
    }

    public static synchronized void write(Path file, Object value) throws IOException {
        Path target = file.toAbsolutePath().normalize();
        if (PROTECTED.contains(target)) throw new IOException("Missing backup for " + file);
        Files.createDirectories(target.getParent());
        Path tmp = Files.createTempFile(target.getParent(), "blockphone-", ".tmp");
        try {
            try (Writer writer = Files.newBufferedWriter(tmp)) {
                GSON.toJson(value, writer);
            }
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
