package com.exchange.matching.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

public class FileMatchingPersistence implements MatchingPersistence {

    private final Path root;
    private final ObjectMapper mapper;

    public FileMatchingPersistence(Path root) {
        this.root = root;
        this.mapper = new ObjectMapper().findAndRegisterModules();
        this.mapper.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path symbolDir(String symbol) {
        Path dir = root.resolve(symbol.toUpperCase());
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return dir;
    }

    private Path journalPath(String symbol) {
        return symbolDir(symbol).resolve("journal.jsonl");
    }

    private Path snapshotPath(String symbol) {
        return symbolDir(symbol).resolve("snapshot.json");
    }

    @Override
    public synchronized void append(JournalEntry entry) {
        Path path = journalPath(entry.symbol());
        try {
            String line = mapper.writeValueAsString(entry);
            try (BufferedWriter writer = Files.newBufferedWriter(
                    path,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE,
                    StandardOpenOption.APPEND)) {
                writer.write(line);
                writer.newLine();
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to append journal", e);
        }
    }

    @Override
    public synchronized void flush() {
        // FileChannel force per write would be stronger; for LOCAL we sync via reopen.
        // Production would use FileChannel.force(true) after each append batch.
    }

    @Override
    public synchronized void writeSnapshot(SnapshotState snapshot) {
        Path path = snapshotPath(snapshot.symbol());
        Path tmp = path.resolveSibling("snapshot.json.tmp");
        try {
            mapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), snapshot);
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            try {
                if (Files.exists(tmp)) {
                    Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException suppressed) {
                e.addSuppressed(suppressed);
            }
            throw new UncheckedIOException("Failed to write snapshot", e);
        }
    }

    @Override
    public synchronized Optional<SnapshotState> loadSnapshot(String symbol) {
        Path path = snapshotPath(symbol);
        if (!Files.exists(path)) {
            return Optional.empty();
        }
        try {
            return Optional.of(mapper.readValue(path.toFile(), SnapshotState.class));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to load snapshot for " + symbol, e);
        }
    }

    @Override
    public synchronized List<JournalEntry> readJournalAfter(String symbol, long commandSeqExclusive) {
        Path path = journalPath(symbol);
        if (!Files.exists(path)) {
            return List.of();
        }
        List<JournalEntry> out = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                JournalEntry entry = mapper.readValue(line, JournalEntry.class);
                if (entry.commandSeq() > commandSeqExclusive) {
                    out.add(entry);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read journal for " + symbol, e);
        }
        return out;
    }

    @Override
    public synchronized Set<String> knownSymbols() {
        Set<String> symbols = new HashSet<>();
        if (!Files.exists(root)) {
            return symbols;
        }
        try (Stream<Path> stream = Files.list(root)) {
            stream.filter(Files::isDirectory).forEach(p -> symbols.add(p.getFileName().toString()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return symbols;
    }
}
