package com.exchange.matching.engine;

import com.exchange.matching.persistence.EngineIdentity;
import com.exchange.matching.persistence.FileMatchingPersistence;
import com.exchange.matching.persistence.JournalEntry;
import com.exchange.matching.persistence.MatchingPersistence;
import com.exchange.matching.persistence.SnapshotState;
import com.exchange.matching.persistence.StpMode;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Matching engine with optional durable journal + snapshot recovery (ARCH-013).
 */
public class MatchingEngine {

    private static final Logger log = LoggerFactory.getLogger(MatchingEngine.class);

    private final Map<String, SymbolMatcher> matchers = new ConcurrentHashMap<>();
    private final MatchingPersistence persistence;
    private final StpMode stpMode;
    private final int snapshotEvery;
    private final boolean durable;
    private final String engineEpoch;

    public MatchingEngine() {
        this(null, StpMode.EXPIRE_TAKER, 10);
    }

    public MatchingEngine(Path dataDir, StpMode stpMode, int snapshotEvery) {
        this.stpMode = stpMode == null ? StpMode.EXPIRE_TAKER : stpMode;
        this.snapshotEvery = Math.max(1, snapshotEvery);
        if (dataDir != null) {
            this.persistence = new FileMatchingPersistence(dataDir);
            this.durable = true;
            this.engineEpoch = EngineIdentity.loadOrCreate(dataDir);
            recoverAll();
        } else {
            this.persistence = null;
            this.durable = false;
            this.engineEpoch = UUID.randomUUID().toString().replace("-", "");
        }
    }

    public boolean durable() {
        return durable;
    }

    public MatchResult placeLimit(
            String symbol, long orderId, UUID accountId, Side side, BigDecimal price, BigDecimal qty) {
        return placeLimit(symbol, orderId, accountId, side, price, qty, TimeInForce.GTC);
    }

    public MatchResult placeLimit(
            String symbol,
            long orderId,
            UUID accountId,
            Side side,
            BigDecimal price,
            BigDecimal qty,
            TimeInForce tif) {
        return placeLimit(symbol, orderId, accountId, side, price, qty, tif, null);
    }

    public MatchResult placeLimit(
            String symbol,
            long orderId,
            UUID accountId,
            Side side,
            BigDecimal price,
            BigDecimal qty,
            TimeInForce tif,
            StpMode orderStpMode) {
        return placeLimit(symbol, orderId, accountId, side, price, qty, tif, orderStpMode, null);
    }

    public MatchResult placeLimit(
            String symbol,
            long orderId,
            UUID accountId,
            Side side,
            BigDecimal price,
            BigDecimal qty,
            TimeInForce tif,
            StpMode orderStpMode,
            BigDecimal icebergQty) {
        TimeInForce timeInForce = tif == null ? TimeInForce.GTC : tif;
        String sym = symbol.toUpperCase();
        SymbolMatcher matcher = matcher(sym);
        synchronized (matcher) {
            if (durable) {
                long nextCmd = matcher.commandSeq() + 1;
                persistence.append(JournalEntry.place(
                        sym, nextCmd, orderId, accountId, side.name(), price, qty, timeInForce.name(), icebergQty));
                persistence.flush();
            }
            MatchResult result = matcher.placeLimit(
                    orderId, accountId, side, price, qty, timeInForce, orderStpMode, icebergQty);
            maybeSnapshot(matcher);
            return result;
        }
    }

    public MatchResult placeMarket(String symbol, long orderId, UUID accountId, Side side, BigDecimal qty) {
        return placeMarket(symbol, orderId, accountId, side, qty, null);
    }

    public MatchResult placeMarket(
            String symbol, long orderId, UUID accountId, Side side, BigDecimal qty, StpMode orderStpMode) {
        String sym = symbol.toUpperCase();
        SymbolMatcher matcher = matcher(sym);
        synchronized (matcher) {
            if (durable) {
                long nextCmd = matcher.commandSeq() + 1;
                persistence.append(JournalEntry.placeMarket(sym, nextCmd, orderId, accountId, side.name(), qty));
                persistence.flush();
            }
            MatchResult result = matcher.placeMarket(orderId, accountId, side, qty, orderStpMode);
            maybeSnapshot(matcher);
            return result;
        }
    }

    public MatchResult placeMarketByQuote(
            String symbol, long orderId, UUID accountId, Side side, BigDecimal quoteBudget) {
        return placeMarketByQuote(symbol, orderId, accountId, side, quoteBudget, null, null);
    }

    public MatchResult placeMarketByQuote(
            String symbol,
            long orderId,
            UUID accountId,
            Side side,
            BigDecimal quoteBudget,
            BigDecimal maxBaseQty) {
        return placeMarketByQuote(symbol, orderId, accountId, side, quoteBudget, maxBaseQty, null);
    }

    public MatchResult placeMarketByQuote(
            String symbol,
            long orderId,
            UUID accountId,
            Side side,
            BigDecimal quoteBudget,
            BigDecimal maxBaseQty,
            StpMode orderStpMode) {
        String sym = symbol.toUpperCase();
        SymbolMatcher matcher = matcher(sym);
        synchronized (matcher) {
            if (durable) {
                long nextCmd = matcher.commandSeq() + 1;
                persistence.append(
                        JournalEntry.placeMarketQuote(sym, nextCmd, orderId, accountId, side.name(), quoteBudget));
                persistence.flush();
            }
            MatchResult result = matcher.placeMarketByQuote(
                    orderId, accountId, side, quoteBudget, maxBaseQty, orderStpMode);
            maybeSnapshot(matcher);
            return result;
        }
    }

    public MatchResult cancel(String symbol, long orderId) {
        String sym = symbol.toUpperCase();
        SymbolMatcher matcher = matcher(sym);
        synchronized (matcher) {
            if (durable) {
                long nextCmd = matcher.commandSeq() + 1;
                persistence.append(JournalEntry.cancel(sym, nextCmd, orderId));
                persistence.flush();
            }
            MatchResult result = matcher.cancel(orderId);
            maybeSnapshot(matcher);
            return result;
        }
    }

    public MatchResult amendReduceKeepPriority(String symbol, long orderId, BigDecimal newLeavesQty) {
        String sym = symbol.toUpperCase();
        SymbolMatcher matcher = matcher(sym);
        synchronized (matcher) {
            if (durable) {
                long nextCmd = matcher.commandSeq() + 1;
                persistence.append(JournalEntry.amendReduce(sym, nextCmd, orderId, newLeavesQty));
                persistence.flush();
            }
            MatchResult result = matcher.amendReduceKeepPriority(orderId, newLeavesQty);
            maybeSnapshot(matcher);
            return result;
        }
    }

    public SymbolMatcher matcher(String symbol) {
        String sym = symbol.toUpperCase();
        return matchers.computeIfAbsent(sym, s -> new SymbolMatcher(s, stpMode, engineEpoch));
    }

    public String engineEpoch() {
        return engineEpoch;
    }

    public Map<String, Object> persistenceStatus() {
        if (!durable) {
            return Map.of("durable", false, "engineEpoch", engineEpoch);
        }
        return Map.of(
                "durable", true,
                "engineEpoch", engineEpoch,
                "symbols", persistence.knownSymbols(),
                "snapshotEvery", snapshotEvery,
                "stpMode", stpMode.name());
    }

    private void maybeSnapshot(SymbolMatcher matcher) {
        if (!durable) {
            return;
        }
        if (matcher.commandSeq() % snapshotEvery == 0) {
            SnapshotState snapshot = matcher.exportSnapshot();
            persistence.writeSnapshot(snapshot);
        }
    }

    private void recoverAll() {
        for (String symbol : persistence.knownSymbols()) {
            recoverSymbol(symbol);
        }
    }

    private void recoverSymbol(String symbol) {
        String sym = symbol.toUpperCase();
        SymbolMatcher matcher = matcher(sym);
        synchronized (matcher) {
            long fromSeq = 0L;
            var snap = persistence.loadSnapshot(sym);
            if (snap.isPresent()) {
                matcher.restore(snap.get());
                fromSeq = snap.get().commandSeq();
                log.info("Restored snapshot for {} at commandSeq={}", sym, fromSeq);
            }
            var entries = persistence.readJournalAfter(sym, fromSeq);
            for (JournalEntry entry : entries) {
                applyJournalEntry(matcher, entry);
            }
            if (!entries.isEmpty()) {
                persistence.writeSnapshot(matcher.exportSnapshot());
                log.info("Replayed {} journal entries for {}", entries.size(), sym);
            }
        }
    }

    private void applyJournalEntry(SymbolMatcher matcher, JournalEntry entry) {
        // Replay must not double-increment via placeLimit's commandSeq relative to journal:
        // placeLimit/cancel always increment commandSeq. Journal already assigned commandSeq.
        // We call matcher methods which increment — after restore commandSeq==fromSeq, first
        // replayed entry has commandSeq fromSeq+1, so increment lands correctly if contiguous.
        if ("PLACE".equals(entry.type())) {
            matcher.placeLimit(
                    entry.orderId(),
                    entry.accountId(),
                    Side.valueOf(entry.side()),
                    entry.price(),
                    entry.quantity(),
                    TimeInForce.parse(entry.timeInForceOrGtc()),
                    null,
                    entry.icebergQty());
        } else if ("PLACE_MARKET".equals(entry.type())) {
            matcher.placeMarket(
                    entry.orderId(), entry.accountId(), Side.valueOf(entry.side()), entry.quantity());
        } else if ("PLACE_MARKET_QUOTE".equals(entry.type())) {
            matcher.placeMarketByQuote(
                    entry.orderId(), entry.accountId(), Side.valueOf(entry.side()), entry.quantity());
        } else if ("CANCEL".equals(entry.type())) {
            matcher.cancel(entry.orderId());
        } else if ("AMEND_REDUCE".equals(entry.type())) {
            matcher.amendReduceKeepPriority(entry.orderId(), entry.quantity());
        } else {
            throw new IllegalStateException("Unknown journal type: " + entry.type());
        }
        if (matcher.commandSeq() != entry.commandSeq()) {
            throw new IllegalStateException("Journal commandSeq mismatch for " + entry.symbol()
                    + " expected=" + entry.commandSeq() + " actual=" + matcher.commandSeq());
        }
    }
}
