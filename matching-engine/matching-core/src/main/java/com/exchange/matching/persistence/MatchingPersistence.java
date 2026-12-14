package com.exchange.matching.persistence;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface MatchingPersistence {

    void append(JournalEntry entry);

    void flush();

    void writeSnapshot(SnapshotState snapshot);

    Optional<SnapshotState> loadSnapshot(String symbol);

    List<JournalEntry> readJournalAfter(String symbol, long commandSeqExclusive);

    Set<String> knownSymbols();
}
