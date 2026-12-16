package com.exchange.core.market;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.matching.MatchingClient;
import com.exchange.core.outbox.InboxService;
import com.exchange.core.outbox.OutboxEventMessage;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MarketDataService {

    public static final String CONSUMER = "market-data";

    private final JdbcTemplate jdbc;
    private final InboxService inboxService;
    private final MatchingClient matchingClient;
    private final MarketWsHub wsHub;
    private final DepthDiffService depthDiffService;
    private final ApplicationEventPublisher events;

    public MarketDataService(
            JdbcTemplate jdbc,
            InboxService inboxService,
            MatchingClient matchingClient,
            MarketWsHub wsHub,
            DepthDiffService depthDiffService,
            ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.inboxService = inboxService;
        this.matchingClient = matchingClient;
        this.wsHub = wsHub;
        this.depthDiffService = depthDiffService;
        this.events = events;
    }

    @EventListener
    public void onBookChanged(BookChangedEvent event) {
        if (event == null || event.symbol() == null || event.symbol().isBlank()) {
            return;
        }
        publishDepth(event.symbol());
    }

    /** Push depth snapshot + incremental depthUpdate + bookTicker for subscribers. */
    public void publishDepth(String symbol) {
        String sym = symbol.toUpperCase();
        Map<String, Object> snap = depth(sym, 50);
        wsHub.broadcast("depth@" + sym, snap);
        wsHub.broadcast("depthUpdate@" + sym, depthDiffService.nextUpdate(sym, snap));
        publishBookTicker(sym, snap);
    }

    /** Best bid/ask ticker (Binance Spot bookTicker). */
    public Map<String, Object> bookTicker(String symbol) {
        Map<String, Object> book = matchingClient.book(symbol, 5);
        return BookTicker.fromBook(symbol, book);
    }

    /** Batch bookTicker for explicit symbols (unknown / empty books still returned). */
    public List<Map<String, Object>> bookTickers(List<String> symbols) {
        if (symbols == null || symbols.isEmpty()) {
            return List.of();
        }
        if (symbols.size() > 100) {
            throw new BusinessException(
                    "TOO_MANY_SYMBOLS", "symbols max 100", HttpStatus.BAD_REQUEST);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (String s : symbols) {
            if (s == null || s.isBlank()) {
                continue;
            }
            out.add(bookTicker(s.trim()));
        }
        return out;
    }

    /** All TRADING symbols' bookTicker (Binance omit-symbol form). */
    public List<Map<String, Object>> bookTickersAll() {
        List<String> symbols = jdbc.query(
                "SELECT symbol FROM symbols WHERE status = 'TRADING' ORDER BY symbol",
                (rs, i) -> rs.getString(1));
        return bookTickers(symbols);
    }

    private void publishBookTicker(String symbol, Map<String, Object> depthSnap) {
        Map<String, Object> rest = BookTicker.fromBook(symbol, depthSnap);
        wsHub.broadcast("bookTicker@" + symbol, BookTicker.toWsEvent(rest));
    }

    @EventListener
    @Transactional
    public void onOutbox(OutboxEventMessage message) {
        if (!"TRADE_SETTLED".equals(message.eventType())) {
            return;
        }
        // Apply first (idempotent projections), then claim inbox so retries survive mid-failure.
        applyTradeSettled(message.payload());
        if (!inboxService.claim(CONSUMER, message.eventId())) {
            return;
        }
        broadcastTrade(message.payload());
    }

    /** @return true if tape row was newly inserted */
    public boolean applyTradeSettled(Map<String, Object> payload) {
        String symbol = String.valueOf(payload.get("symbol")).toUpperCase();
        String tradeId = String.valueOf(payload.get("tradeId"));
        BigDecimal price = decimal(payload.get("price"));
        BigDecimal qty = decimal(payload.get("qty"));
        BigDecimal quoteQty = decimal(payload.get("quoteQty"));
        boolean isBuyerMaker = Boolean.TRUE.equals(payload.get("isBuyerMaker"))
                || "true".equalsIgnoreCase(String.valueOf(payload.get("isBuyerMaker")));
        long sequenceId = longVal(payload.get("sequenceId"));
        String source = payload.get("source") == null ? "LOCAL" : String.valueOf(payload.get("source"));
        Instant tradedAt = Instant.now();

        int inserted = jdbc.update(
                """
                INSERT INTO market_trade_tape (
                  trade_id, symbol, source, price, qty, quote_qty, is_buyer_maker, sequence_id, traded_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (trade_id) DO NOTHING
                """,
                tradeId,
                symbol,
                source,
                price,
                qty,
                quoteQty,
                isBuyerMaker,
                sequenceId,
                Timestamp.from(tradedAt));
        if (inserted == 1) {
            upsertTicker(symbol, source, price, qty, quoteQty);
            // Binance Spot–style multi-interval projection (LOCAL subset).
            for (String iv : KlineInterval.SUPPORTED) {
                upsertKline(symbol, source, iv, tradedAt, price, qty, quoteQty);
            }
            events.publishEvent(new LastPriceUpdatedEvent(symbol, price));
        }
        return inserted == 1;
    }

    private void broadcastTrade(Map<String, Object> payload) {
        String symbol = String.valueOf(payload.get("symbol")).toUpperCase();
        String tradeId = String.valueOf(payload.get("tradeId"));
        BigDecimal price = decimal(payload.get("price"));
        BigDecimal qty = decimal(payload.get("qty"));
        boolean isBuyerMaker = Boolean.TRUE.equals(payload.get("isBuyerMaker"))
                || "true".equalsIgnoreCase(String.valueOf(payload.get("isBuyerMaker")));
        String source = payload.get("source") == null ? "LOCAL" : String.valueOf(payload.get("source"));
        long eventTime = Instant.now().toEpochMilli();

        Map<String, Object> tradeMsg = new HashMap<>();
        tradeMsg.put("e", "trade");
        tradeMsg.put("s", symbol);
        tradeMsg.put("t", tradeId);
        tradeMsg.put("p", price);
        tradeMsg.put("q", qty);
        tradeMsg.put("m", isBuyerMaker);
        tradeMsg.put("T", eventTime);
        tradeMsg.put("source", source);
        wsHub.broadcast("trade@" + symbol, tradeMsg);
        broadcastAggTrade(symbol, tradeId, price, qty, isBuyerMaker, eventTime);
        wsHub.broadcast("ticker@" + symbol, ticker(symbol));
        // Trade mutates the book — emit snapshot + depthUpdate.
        publishDepth(symbol);
    }

    /**
     * Binance Spot {@code <symbol>@aggTrade}: LOCAL maps each tape print to one aggregate
     * (first/last trade id = tape PK) until engine-native aggregation exists.
     */
    private void broadcastAggTrade(
            String symbol,
            String tradeId,
            BigDecimal price,
            BigDecimal qty,
            boolean isBuyerMaker,
            long eventTime) {
        Long tapePk = jdbc.query(
                "SELECT id FROM market_trade_tape WHERE trade_id = ?",
                rs -> rs.next() ? rs.getLong(1) : null,
                tradeId);
        if (tapePk == null) {
            return;
        }
        Map<String, Object> agg = new HashMap<>();
        agg.put("e", "aggTrade");
        agg.put("s", symbol);
        agg.put("a", tapePk);
        agg.put("p", price.stripTrailingZeros().toPlainString());
        agg.put("q", qty.stripTrailingZeros().toPlainString());
        agg.put("f", tapePk);
        agg.put("l", tapePk);
        agg.put("T", eventTime);
        agg.put("m", isBuyerMaker);
        agg.put("source", "LOCAL");
        wsHub.broadcast("aggTrade@" + symbol, agg);
    }

    public Map<String, Object> ticker(String symbol) {
        String sym = symbol.toUpperCase();
        Map<String, Object> row = jdbc.query(
                "SELECT * FROM market_ticker WHERE symbol = ?",
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    return mapTickerRow(rs);
                },
                sym);
        if (row == null) {
            Map<String, Object> empty = new HashMap<>();
            empty.put("symbol", sym);
            empty.put("source", "LOCAL");
            empty.put("lastPrice", null);
            return empty;
        }
        return row;
    }

    /**
     * Binance Spot {@code GET /api/v3/ticker/24hr} without {@code symbol}: all known tickers.
     */
    public List<Map<String, Object>> tickers24hr() {
        return jdbc.query(
                "SELECT * FROM market_ticker ORDER BY symbol",
                (rs, i) -> mapTickerRow(rs));
    }

    /**
     * Binance Spot {@code symbols=["BTCUSDT","ETHUSDT"]} filter for 24hr ticker.
     * Unknown symbols are omitted (same as empty tape rows are not invented).
     */
    public List<Map<String, Object>> tickers24hr(List<String> symbols) {
        if (symbols == null || symbols.isEmpty()) {
            return List.of();
        }
        List<String> normalized = new ArrayList<>();
        for (String s : symbols) {
            if (s != null && !s.isBlank()) {
                normalized.add(s.trim().toUpperCase());
            }
        }
        if (normalized.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(normalized.size(), "?"));
        return jdbc.query(
                "SELECT * FROM market_ticker WHERE symbol IN (" + placeholders + ") ORDER BY symbol",
                (rs, i) -> mapTickerRow(rs),
                normalized.toArray());
    }

    /**
     * Binance Spot {@code GET /api/v3/ticker/tradingDay} for one symbol (tape-backed LOCAL day).
     */
    public Map<String, Object> tradingDayTicker(String symbol, String timeZone, String type) {
        ZoneOffset offset;
        try {
            offset = TradingDayTicker.parseTimeZone(timeZone);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("INVALID_TIMEZONE", e.getMessage(), HttpStatus.BAD_REQUEST);
        }
        TradingDayTicker.Window window = TradingDayTicker.dayWindow(Instant.now(), offset);
        String sym = symbol.toUpperCase();
        List<TradingDayTicker.Print> prints = loadTradingDayPrints(sym, window);
        try {
            return TradingDayTicker.fromTrades(sym, window, prints, type);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("INVALID_PARAM", e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Batch trading-day tickers; unknown / empty-tape symbols still return a zeroed day row
     * (Binance requires {@code symbol} or {@code symbols}).
     */
    public List<Map<String, Object>> tradingDayTickers(List<String> symbols, String timeZone, String type) {
        if (symbols == null || symbols.isEmpty()) {
            return List.of();
        }
        if (symbols.size() > 100) {
            throw new BusinessException(
                    "TOO_MANY_SYMBOLS", "symbols max 100", HttpStatus.BAD_REQUEST);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (String s : symbols) {
            if (s == null || s.isBlank()) {
                continue;
            }
            out.add(tradingDayTicker(s.trim(), timeZone, type));
        }
        return out;
    }

    /**
     * Binance Spot {@code GET /api/v3/ticker} rolling-window stats for one symbol.
     */
    public Map<String, Object> rollingWindowTicker(String symbol, String windowSize, String type) {
        Duration size;
        try {
            size = RollingWindowTicker.parseWindowSize(windowSize);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("INVALID_WINDOW_SIZE", e.getMessage(), HttpStatus.BAD_REQUEST);
        }
        TradingDayTicker.Window window = RollingWindowTicker.rollingWindow(Instant.now(), size);
        String sym = symbol.toUpperCase();
        List<TradingDayTicker.Print> prints = loadTapePrints(sym, window);
        try {
            Map<String, Object> body = TradingDayTicker.fromTrades(sym, window, prints, type);
            body.put("windowSize", RollingWindowTicker.normalizeWindowSizeLabel(windowSize));
            return body;
        } catch (IllegalArgumentException e) {
            throw new BusinessException("INVALID_PARAM", e.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    public List<Map<String, Object>> rollingWindowTickers(
            List<String> symbols, String windowSize, String type) {
        if (symbols == null || symbols.isEmpty()) {
            return List.of();
        }
        if (symbols.size() > 100) {
            throw new BusinessException(
                    "TOO_MANY_SYMBOLS", "symbols max 100", HttpStatus.BAD_REQUEST);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (String s : symbols) {
            if (s == null || s.isBlank()) {
                continue;
            }
            out.add(rollingWindowTicker(s.trim(), windowSize, type));
        }
        return out;
    }

    private List<TradingDayTicker.Print> loadTradingDayPrints(
            String symbol, TradingDayTicker.Window window) {
        return loadTapePrints(symbol, window);
    }

    private List<TradingDayTicker.Print> loadTapePrints(
            String symbol, TradingDayTicker.Window window) {
        Instant from = Instant.ofEpochMilli(window.openTimeMillis());
        Instant toExclusive = Instant.ofEpochMilli(window.closeTimeMillis() + 1);
        return jdbc.query(
                """
                SELECT id, price, qty, traded_at
                FROM market_trade_tape
                WHERE symbol = ? AND traded_at >= ? AND traded_at < ?
                ORDER BY traded_at ASC, id ASC
                """,
                (rs, i) -> new TradingDayTicker.Print(
                        rs.getLong("id"),
                        rs.getBigDecimal("price"),
                        rs.getBigDecimal("qty"),
                        rs.getTimestamp("traded_at").toInstant().toEpochMilli()),
                symbol,
                Timestamp.from(from),
                Timestamp.from(toExclusive));
    }

    private static Map<String, Object> mapTickerRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        Map<String, Object> m = new HashMap<>();
        m.put("symbol", rs.getString("symbol"));
        m.put("source", rs.getString("source"));
        m.put("lastPrice", rs.getBigDecimal("last_price"));
        m.put("bidPrice", rs.getBigDecimal("bid_price"));
        m.put("askPrice", rs.getBigDecimal("ask_price"));
        m.put("highPrice", rs.getBigDecimal("high_24h"));
        m.put("lowPrice", rs.getBigDecimal("low_24h"));
        m.put("volume", rs.getBigDecimal("volume_24h"));
        m.put("quoteVolume", rs.getBigDecimal("quote_volume_24h"));
        m.put("openPrice", rs.getBigDecimal("open_24h"));
        m.put("priceChange", rs.getBigDecimal("price_change"));
        m.put("priceChangePercent", rs.getBigDecimal("price_change_percent"));
        m.put("count", rs.getLong("trade_count_24h"));
        Timestamp updated = rs.getTimestamp("updated_at");
        m.put("closeTime", updated == null ? null : updated.toInstant().toEpochMilli());
        return m;
    }

    public Map<String, Object> depth(String symbol, int limit) {
        Map<String, Object> book = matchingClient.book(symbol, limit);
        Map<String, Object> out = new HashMap<>();
        out.put("lastUpdateId", book.get("lastUpdateId"));
        out.put("bids", book.getOrDefault("bids", List.of()));
        out.put("asks", book.getOrDefault("asks", List.of()));
        out.put("source", "LOCAL");
        out.put("symbol", symbol.toUpperCase());
        return out;
    }

    /**
     * Binance Spot {@code GET /api/v3/avgPrice}: volume-weighted average over the last {@code mins}
     * minutes of the LOCAL trade tape (default 5).
     */
    public Map<String, Object> avgPrice(String symbol, int mins) {
        String sym = symbol.toUpperCase();
        int window = Math.min(Math.max(mins, 1), 60);
        Instant since = Instant.now().minus(window, ChronoUnit.MINUTES);
        List<AvgPrice.TradePrint> prints = jdbc.query(
                """
                SELECT price, qty, traded_at
                FROM market_trade_tape
                WHERE symbol = ? AND traded_at >= ?
                ORDER BY traded_at ASC, id ASC
                """,
                (rs, i) -> new AvgPrice.TradePrint(
                        rs.getBigDecimal("price"),
                        rs.getBigDecimal("qty"),
                        rs.getTimestamp("traded_at").toInstant().toEpochMilli()),
                sym,
                Timestamp.from(since));
        long closeTime = prints.isEmpty()
                ? Instant.now().toEpochMilli()
                : prints.getLast().tradedAtMillis();
        Map<String, Object> body = AvgPrice.fromTrades(window, prints, closeTime);
        if (body.get("price") == null) {
            throw new BusinessException(
                    "NO_TRADES",
                    "No trades in the last " + window + " minutes for " + sym,
                    HttpStatus.BAD_REQUEST);
        }
        body.put("symbol", sym);
        body.put("source", "LOCAL");
        return body;
    }

    /** Binance Spot {@code GET /api/v3/ticker/price} for one symbol. */
    public Map<String, Object> symbolPrice(String symbol) {
        String sym = symbol.toUpperCase();
        Map<String, Object> ticker = ticker(sym);
        Object last = ticker.get("lastPrice");
        if (last == null) {
            throw new BusinessException("NO_PRICE", "No last price for " + sym, HttpStatus.BAD_REQUEST);
        }
        Map<String, Object> out = new HashMap<>();
        out.put("symbol", sym);
        out.put("price", last instanceof BigDecimal bd ? bd.stripTrailingZeros().toPlainString() : String.valueOf(last));
        out.put("source", "LOCAL");
        return out;
    }

    /** All symbols with a known last price (Binance array form when symbol omitted). */
    public List<Map<String, Object>> symbolPrices() {
        return jdbc.query(
                """
                SELECT symbol, last_price
                FROM market_ticker
                WHERE last_price IS NOT NULL AND last_price > 0
                ORDER BY symbol
                """,
                (rs, i) -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("symbol", rs.getString("symbol"));
                    BigDecimal px = rs.getBigDecimal("last_price");
                    m.put("price", px.stripTrailingZeros().toPlainString());
                    m.put("source", "LOCAL");
                    return m;
                });
    }

    public List<Map<String, Object>> recentTrades(String symbol, int limit) {
        int capped = Math.min(Math.max(limit, 1), 1000);
        return jdbc.query(
                """
                SELECT trade_id, symbol, source, price, qty, quote_qty, is_buyer_maker, traded_at
                FROM market_trade_tape
                WHERE symbol = ?
                ORDER BY traded_at DESC, id DESC
                LIMIT ?
                """,
                (rs, i) -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("id", rs.getString("trade_id"));
                    m.put("symbol", rs.getString("symbol"));
                    m.put("source", rs.getString("source"));
                    m.put("price", rs.getBigDecimal("price"));
                    m.put("qty", rs.getBigDecimal("qty"));
                    m.put("quoteQty", rs.getBigDecimal("quote_qty"));
                    m.put("isBuyerMaker", rs.getBoolean("is_buyer_maker"));
                    m.put("time", rs.getTimestamp("traded_at").toInstant().toEpochMilli());
                    return m;
                },
                symbol.toUpperCase(),
                capped);
    }

    /**
     * Binance Spot {@code GET /api/v3/historicalTrades}: tape rows with numeric {@code id}
     * (table PK) for {@code fromId} pagination.
     */
    public List<Map<String, Object>> historicalTrades(String symbol, int limit, Long fromId) {
        int capped = Math.min(Math.max(limit, 1), 1000);
        String sym = symbol.toUpperCase();
        if (fromId == null) {
            return jdbc.query(
                    """
                    SELECT id, price, qty, quote_qty, is_buyer_maker, traded_at
                    FROM market_trade_tape
                    WHERE symbol = ?
                    ORDER BY id DESC
                    LIMIT ?
                    """,
                    (rs, i) -> mapHistoricalTrade(rs),
                    sym,
                    capped);
        }
        return jdbc.query(
                """
                SELECT id, price, qty, quote_qty, is_buyer_maker, traded_at
                FROM market_trade_tape
                WHERE symbol = ? AND id >= ?
                ORDER BY id ASC
                LIMIT ?
                """,
                (rs, i) -> mapHistoricalTrade(rs),
                sym,
                fromId,
                capped);
    }

    /**
     * Binance Spot {@code GET /api/v3/aggTrades}: consecutive same-price / same-side merges.
     * Result is newest-first truncated to {@code limit} (Binance returns ascending within page;
     * we keep ascending after selecting the latest window).
     */
    public List<Map<String, Object>> aggTrades(
            String symbol, int limit, Long fromId, Long startTime, Long endTime) {
        int capped = Math.min(Math.max(limit, 1), 1000);
        String sym = symbol.toUpperCase();
        StringBuilder sql = new StringBuilder(
                """
                SELECT id, price, qty, is_buyer_maker, traded_at
                FROM market_trade_tape
                WHERE symbol = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(sym);
        if (fromId != null) {
            sql.append(" AND id >= ?");
            args.add(fromId);
        }
        if (startTime != null) {
            sql.append(" AND traded_at >= ?");
            args.add(Timestamp.from(Instant.ofEpochMilli(startTime)));
        }
        if (endTime != null) {
            sql.append(" AND traded_at <= ?");
            args.add(Timestamp.from(Instant.ofEpochMilli(endTime)));
        }
        sql.append(" ORDER BY id ASC");
        List<AggTrades.TapePrint> prints = jdbc.query(
                sql.toString(),
                (rs, i) -> new AggTrades.TapePrint(
                        rs.getLong("id"),
                        rs.getBigDecimal("price"),
                        rs.getBigDecimal("qty"),
                        rs.getTimestamp("traded_at").toInstant().toEpochMilli(),
                        rs.getBoolean("is_buyer_maker")),
                args.toArray());
        List<Map<String, Object>> all = AggTrades.aggregate(prints);
        if (all.size() <= capped) {
            return all;
        }
        return all.subList(all.size() - capped, all.size());
    }

    private static Map<String, Object> mapHistoricalTrade(java.sql.ResultSet rs)
            throws java.sql.SQLException {
        Map<String, Object> m = new HashMap<>();
        m.put("id", rs.getLong("id"));
        m.put("price", rs.getBigDecimal("price").stripTrailingZeros().toPlainString());
        m.put("qty", rs.getBigDecimal("qty").stripTrailingZeros().toPlainString());
        m.put("quoteQty", rs.getBigDecimal("quote_qty").stripTrailingZeros().toPlainString());
        m.put("time", rs.getTimestamp("traded_at").toInstant().toEpochMilli());
        m.put("isBuyerMaker", rs.getBoolean("is_buyer_maker"));
        m.put("isBestMatch", true);
        m.put("source", "LOCAL");
        return m;
    }

    public List<List<Object>> klines(String symbol, String interval, int limit) {
        int capped = Math.min(Math.max(limit, 1), 1000);
        String iv = KlineInterval.requireSupported(interval);
        List<Map<String, Object>> rows = jdbc.query(
                """
                SELECT open_time, open, high, low, close, volume, quote_volume, trade_count
                FROM market_klines
                WHERE symbol = ? AND interval = ?
                ORDER BY open_time DESC
                LIMIT ?
                """,
                (rs, i) -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("openTime", rs.getTimestamp("open_time").toInstant().toEpochMilli());
                    m.put("open", rs.getBigDecimal("open"));
                    m.put("high", rs.getBigDecimal("high"));
                    m.put("low", rs.getBigDecimal("low"));
                    m.put("close", rs.getBigDecimal("close"));
                    m.put("volume", rs.getBigDecimal("volume"));
                    m.put("quoteVolume", rs.getBigDecimal("quote_volume"));
                    m.put("trades", rs.getInt("trade_count"));
                    return m;
                },
                symbol.toUpperCase(),
                iv,
                capped);
        List<List<Object>> out = new ArrayList<>();
        for (int i = rows.size() - 1; i >= 0; i--) {
            Map<String, Object> r = rows.get(i);
            out.add(List.of(
                    r.get("openTime"),
                    r.get("open").toString(),
                    r.get("high").toString(),
                    r.get("low").toString(),
                    r.get("close").toString(),
                    r.get("volume").toString(),
                    r.get("quoteVolume").toString(),
                    r.get("trades")));
        }
        return out;
    }

    private void upsertTicker(
            String symbol, String source, BigDecimal price, BigDecimal qty, BigDecimal quoteQty) {
        jdbc.update(
                """
                INSERT INTO market_ticker (
                  symbol, source, last_price, high_24h, low_24h, volume_24h, quote_volume_24h,
                  open_24h, price_change, price_change_percent, trade_count_24h, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 1, NOW())
                ON CONFLICT (symbol) DO UPDATE SET
                  last_price = EXCLUDED.last_price,
                  high_24h = GREATEST(COALESCE(market_ticker.high_24h, EXCLUDED.last_price), EXCLUDED.last_price),
                  low_24h = LEAST(COALESCE(market_ticker.low_24h, EXCLUDED.last_price), EXCLUDED.last_price),
                  volume_24h = market_ticker.volume_24h + EXCLUDED.volume_24h,
                  quote_volume_24h = market_ticker.quote_volume_24h + EXCLUDED.quote_volume_24h,
                  open_24h = COALESCE(market_ticker.open_24h, EXCLUDED.open_24h),
                  price_change = EXCLUDED.last_price - COALESCE(market_ticker.open_24h, EXCLUDED.last_price),
                  price_change_percent = CASE
                    WHEN COALESCE(market_ticker.open_24h, 0) = 0 THEN 0
                    ELSE ROUND(((EXCLUDED.last_price - market_ticker.open_24h) / market_ticker.open_24h) * 100, 8)
                  END,
                  trade_count_24h = market_ticker.trade_count_24h + 1,
                  source = EXCLUDED.source,
                  updated_at = NOW()
                """,
                symbol,
                source,
                price,
                price,
                price,
                qty,
                quoteQty,
                price);
    }

    private void upsertKline(
            String symbol,
            String source,
            String interval,
            Instant tradedAt,
            BigDecimal price,
            BigDecimal qty,
            BigDecimal quoteQty) {
        Instant openTime = KlineInterval.bucketOpen(tradedAt, interval);
        jdbc.update(
                """
                INSERT INTO market_klines (
                  symbol, interval, open_time, source, open, high, low, close, volume, quote_volume, trade_count, closed
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, FALSE)
                ON CONFLICT (symbol, interval, open_time) DO UPDATE SET
                  high = GREATEST(market_klines.high, EXCLUDED.high),
                  low = LEAST(market_klines.low, EXCLUDED.low),
                  close = EXCLUDED.close,
                  volume = market_klines.volume + EXCLUDED.volume,
                  quote_volume = market_klines.quote_volume + EXCLUDED.quote_volume,
                  trade_count = market_klines.trade_count + 1
                """,
                symbol,
                interval,
                Timestamp.from(openTime),
                source,
                price,
                price,
                price,
                price,
                qty,
                quoteQty);
    }

    private static BigDecimal decimal(Object v) {
        if (v == null) {
            return BigDecimal.ZERO;
        }
        if (v instanceof BigDecimal bd) {
            return bd;
        }
        return new BigDecimal(String.valueOf(v));
    }

    private static long longVal(Object v) {
        if (v == null) {
            return 0L;
        }
        if (v instanceof Number n) {
            return n.longValue();
        }
        return Long.parseLong(String.valueOf(v));
    }
}
