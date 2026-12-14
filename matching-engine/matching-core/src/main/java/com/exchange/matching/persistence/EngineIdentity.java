package com.exchange.matching.persistence;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Stable engine epoch id for tradeId uniqueness across process restarts that wipe
 * in-memory tradeSeq, while remaining deterministic for a given data directory.
 */
public final class EngineIdentity {

    private EngineIdentity() {}

    public static String loadOrCreate(Path dataDir) {
        try {
            Files.createDirectories(dataDir);
            Path file = dataDir.resolve("engine-id.txt");
            if (Files.exists(file)) {
                String id = Files.readString(file, StandardCharsets.UTF_8).trim();
                if (!id.isEmpty()) {
                    return id;
                }
            }
            String id = UUID.randomUUID().toString().replace("-", "");
            Files.writeString(file, id, StandardCharsets.UTF_8);
            return id;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
