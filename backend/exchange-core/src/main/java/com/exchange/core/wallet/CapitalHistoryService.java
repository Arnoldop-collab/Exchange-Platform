package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Binance Spot capital deposit/withdraw history projected from LOCAL ledger sims.
 */
@Service
public class CapitalHistoryService {

    private static final long MAX_RANGE_MS = 90L * 24 * 60 * 60 * 1000;
    /** Binance: when {@code withdrawOrderId} is set, query window ≤ 7 days. */
    private static final long WITHDRAW_ORDER_ID_RANGE_MS = 7L * 24 * 60 * 60 * 1000;
    private static final DateTimeFormatter APPLY_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);

    private final JdbcTemplate jdbc;
    private final CapitalConfigService capitalConfigService;

    public CapitalHistoryService(JdbcTemplate jdbc, CapitalConfigService capitalConfigService) {
        this.jdbc = jdbc;
        this.capitalConfigService = capitalConfigService;
    }

    /**
     * Binance Spot {@code GET /sapi/v1/capital/deposit/hisrec}.
     *
     * @param includeSource when true, include {@code sourceAddress} (LOCAL synthetic)
     * @param txId optional exact match on ledger idempotency key / projected txId
     */
    public List<Map<String, Object>> depositHistory(
            UUID accountId,
            String coin,
            Integer status,
            Long startTime,
            Long endTime,
            int offset,
            int limit,
            boolean includeSource,
            String txId) {
        TimeWindow w = window(startTime, endTime);
        int lim = clampLimit(limit);
        int off = Math.max(0, offset);
        if (status != null) {
            assertDepositStatus(status);
        }
        List<Map<String, Object>> merged = new ArrayList<>();
        // Credited arrivals + legacy DEPOSIT_SIM (status 1). Skip ledger rows already linked from arrivals.
        if (status == null || status == 1) {
            merged.addAll(ledgerDepositRows(accountId, coin, w, includeSource, txId));
            merged.addAll(arrivalRows(accountId, coin, 1, w, includeSource, txId));
        }
        // Binance hisrec arrival statuses: 0 pending, 2 rejected, 6 credited-locked, 7 wrong, 8 waiting.
        int[] arrivalStatuses = {0, 2, 6, 7, 8};
        if (status == null) {
            for (int st : arrivalStatuses) {
                merged.addAll(arrivalRows(accountId, coin, st, w, includeSource, txId));
            }
        } else if (status != 1) {
            merged.addAll(arrivalRows(accountId, coin, status, w, includeSource, txId));
        }
        merged.sort((a, b) -> Long.compare((Long) b.get("insertTime"), (Long) a.get("insertTime")));
        if (off >= merged.size()) {
            return List.of();
        }
        int to = Math.min(merged.size(), off + lim);
        return merged.subList(off, to);
    }

    private List<Map<String, Object>> ledgerDepositRows(
            UUID accountId, String coin, TimeWindow w, boolean includeSource, String txId) {
        StringBuilder sql = new StringBuilder(
                """
                SELECT lt.id, lt.idempotency_key, lt.created_at, le.asset_code, le.credit AS amount,
                       da.address AS deposit_address, da.address_tag AS deposit_tag
                FROM ledger_transactions lt
                JOIN ledger_entries le ON le.tx_id = lt.id AND le.credit > 0
                JOIN ledger_accounts la ON la.id = le.ledger_account_id
                LEFT JOIN capital_deposit_addresses da
                  ON da.account_id = la.owner_account_id
                 AND da.asset_code = le.asset_code
                 AND da.network = 'LOCAL'
                WHERE lt.biz_type = 'DEPOSIT_SIM'
                  AND la.owner_account_id = ?
                  AND la.account_class = 'USER_AVAILABLE'
                  AND lt.created_at >= ? AND lt.created_at <= ?
                  AND NOT EXISTS (
                      SELECT 1 FROM capital_deposit_arrivals a
                      WHERE a.ledger_tx_id = lt.id
                  )
                """);
        List<Object> args = new ArrayList<>();
        args.add(accountId);
        args.add(w.start());
        args.add(w.end());
        if (coin != null && !coin.isBlank()) {
            sql.append(" AND le.asset_code = ?");
            args.add(coin.trim().toUpperCase());
        }
        if (txId != null && !txId.isBlank()) {
            sql.append(" AND lt.idempotency_key = ?");
            args.add(txId.trim());
        }
        sql.append(" ORDER BY lt.created_at DESC, lt.id DESC");
        return jdbc.query(
                sql.toString(),
                (rs, i) -> {
                    UUID ledgerTxId = (UUID) rs.getObject("id");
                    OffsetDateTime created = rs.getObject("created_at", OffsetDateTime.class);
                    long ms = created.toInstant().toEpochMilli();
                    BigDecimal amount = rs.getBigDecimal("amount");
                    String asset = rs.getString("asset_code");
                    String depAddr = rs.getString("deposit_address");
                    String depTag = rs.getString("deposit_tag");
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", stableId(ledgerTxId));
                    m.put("amount", plain(amount));
                    m.put("coin", asset);
                    m.put("network", "LOCAL");
                    m.put("status", 1);
                    m.put("address", depAddr == null ? "" : depAddr);
                    m.put("addressTag", depTag == null ? "" : depTag);
                    m.put("txId", rs.getString("idempotency_key"));
                    m.put("insertTime", ms);
                    m.put("completeTime", ms);
                    m.put("transferType", 0);
                    putConfirmFields(m, asset, 1);
                    m.put("walletType", 0);
                    // LOCAL: travel rule not required; funds ready.
                    m.put("travelRuleStatus", 0);
                    if (includeSource) {
                        m.put("sourceAddress", localSourceAddress(asset, ledgerTxId));
                    }
                    return m;
                },
                args.toArray());
    }

    private List<Map<String, Object>> arrivalRows(
            UUID accountId, String coin, int status, TimeWindow w, boolean includeSource, String txId) {
        StringBuilder sql = new StringBuilder(
                """
                SELECT id, coin, amount, network, address, address_tag, tx_id, status,
                       insert_time_ms, complete_time_ms, ledger_tx_id
                FROM capital_deposit_arrivals
                WHERE account_id = ?
                  AND status = ?
                  AND insert_time_ms >= ? AND insert_time_ms <= ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(accountId);
        args.add(status);
        args.add(w.start().toInstant().toEpochMilli());
        args.add(w.end().toInstant().toEpochMilli());
        if (coin != null && !coin.isBlank()) {
            sql.append(" AND coin = ?");
            args.add(coin.trim().toUpperCase());
        }
        if (txId != null && !txId.isBlank()) {
            sql.append(" AND tx_id = ?");
            args.add(txId.trim());
        }
        sql.append(" ORDER BY insert_time_ms DESC, id DESC");
        return jdbc.query(
                sql.toString(),
                (rs, i) -> {
                    long insertMs = rs.getLong("insert_time_ms");
                    Long completeMs = rs.getObject("complete_time_ms") == null
                            ? null
                            : rs.getLong("complete_time_ms");
                    String asset = rs.getString("coin");
                    UUID ledgerTxId = (UUID) rs.getObject("ledger_tx_id");
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", String.valueOf(rs.getLong("id")));
                    m.put("amount", plain(rs.getBigDecimal("amount")));
                    m.put("coin", asset);
                    m.put("network", rs.getString("network"));
                    m.put("status", (int) rs.getShort("status"));
                    m.put("address", rs.getString("address"));
                    m.put("addressTag", rs.getString("address_tag"));
                    m.put("txId", rs.getString("tx_id"));
                    m.put("insertTime", insertMs);
                    m.put("completeTime", completeMs == null ? insertMs : completeMs);
                    m.put("transferType", 0);
                    putConfirmFields(m, asset, status);
                    m.put("walletType", 0);
                    m.put("travelRuleStatus", 0);
                    if (includeSource) {
                        m.put(
                                "sourceAddress",
                                localSourceAddress(
                                        asset, ledgerTxId == null ? new UUID(0L, rs.getLong("id")) : ledgerTxId));
                    }
                    return m;
                },
                args.toArray());
    }

    /** Binance deposit status enum: 0/1/2/6/7/8. */
    private static void assertDepositStatus(int status) {
        if (status != 0
                && status != 1
                && status != 2
                && status != 6
                && status != 7
                && status != 8) {
            throw new BusinessException(
                    "INVALID_STATUS",
                    "deposit status must be 0/1/2/6/7/8",
                    HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Binance hisrec {@code confirmTimes} / {@code unlockConfirm} from capital network limits.
     * Success → {@code minConfirm/minConfirm}; pending/wrong → {@code 0/minConfirm}.
     */
    private void putConfirmFields(Map<String, Object> m, String asset, int status) {
        int min = capitalConfigService.minConfirm(asset);
        int unlock = capitalConfigService.unLockConfirm(asset);
        String times = status == 1 ? min + "/" + min : "0/" + min;
        m.put("confirmTimes", times);
        m.put("unlockConfirm", unlock);
    }

    /** Backward-compatible overload. */
    public List<Map<String, Object>> depositHistory(
            UUID accountId, String coin, Integer status, Long startTime, Long endTime, int offset, int limit) {
        return depositHistory(accountId, coin, status, startTime, endTime, offset, limit, false, null);
    }

    static String localSourceAddress(String asset, UUID txId) {
        String hex = txId.toString().replace("-", "");
        if (hex.length() > 16) {
            hex = hex.substring(0, 16);
        }
        return "LOCAL-SRC-" + asset + "-" + hex;
    }

    public List<Map<String, Object>> withdrawHistory(
            UUID accountId,
            String coin,
            String withdrawOrderId,
            Integer status,
            Long startTime,
            Long endTime,
            int offset,
            int limit) {
        return withdrawHistory(accountId, coin, withdrawOrderId, status, startTime, endTime, offset, limit, null);
    }

    /**
     * @param idList comma-separated Binance withdraw ids (uuid without dashes); max 45
     */
    public List<Map<String, Object>> withdrawHistory(
            UUID accountId,
            String coin,
            String withdrawOrderId,
            Integer status,
            Long startTime,
            Long endTime,
            int offset,
            int limit,
            String idList) {
        TimeWindow w = withdrawWindow(startTime, endTime, withdrawOrderId);
        int lim = clampLimit(limit);
        int off = Math.max(0, offset);
        if (status != null) {
            assertWithdrawStatus(status);
        }
        StringBuilder sql = new StringBuilder(
                """
                SELECT lt.id, lt.idempotency_key, lt.created_at, le.asset_code, le.debit AS amount,
                       wa.address AS apply_address, wa.network AS apply_network, wa.wallet_type AS apply_wallet,
                       wa.address_tag AS apply_tag,
                       COALESCE(wa.status, 6) AS apply_status,
                       COALESCE(wa.fast_withdraw, FALSE) AS apply_fast
                FROM ledger_transactions lt
                JOIN ledger_entries le ON le.tx_id = lt.id AND le.debit > 0
                JOIN ledger_accounts la ON la.id = le.ledger_account_id
                LEFT JOIN capital_withdraw_applies wa ON wa.ledger_tx_id = lt.id
                WHERE lt.biz_type = 'WITHDRAW_SIM'
                  AND la.account_class = 'USER_AVAILABLE'
                  AND la.owner_account_id IN (
                      SELECT a2.id FROM accounts a2
                      WHERE a2.user_id = (SELECT a1.user_id FROM accounts a1 WHERE a1.id = ?)
                        AND a2.mode = 'LOCAL' AND a2.status = 'ACTIVE'
                        AND a2.account_type IN ('SPOT', 'FUNDING')
                  )
                  AND lt.created_at >= ? AND lt.created_at <= ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(accountId);
        args.add(w.start());
        args.add(w.end());
        if (coin != null && !coin.isBlank()) {
            sql.append(" AND le.asset_code = ?");
            args.add(coin.trim().toUpperCase());
        }
        if (withdrawOrderId != null && !withdrawOrderId.isBlank()) {
            sql.append(" AND lt.idempotency_key = ?");
            args.add(withdrawOrderId.trim());
        }
        if (status != null) {
            sql.append(" AND COALESCE(wa.status, 6) = ?");
            args.add(status);
        }
        List<UUID> ids = parseIdList(idList);
        if (!ids.isEmpty()) {
            sql.append(" AND lt.id IN (");
            for (int i = 0; i < ids.size(); i++) {
                if (i > 0) {
                    sql.append(',');
                }
                sql.append('?');
                args.add(ids.get(i));
            }
            sql.append(')');
        }
        sql.append(" ORDER BY lt.created_at DESC, lt.id DESC LIMIT ? OFFSET ?");
        args.add(lim);
        args.add(off);
        return jdbc.query(
                sql.toString(),
                (rs, i) -> {
                    UUID txId = (UUID) rs.getObject("id");
                    OffsetDateTime created = rs.getObject("created_at", OffsetDateTime.class);
                    Instant inst = created.toInstant();
                    BigDecimal amount = rs.getBigDecimal("amount");
                    Map<String, Object> m = new LinkedHashMap<>();
                    String applyAddr = rs.getString("apply_address");
                    String applyNet = rs.getString("apply_network");
                    String applyTag = rs.getString("apply_tag");
                    Object applyWallet = rs.getObject("apply_wallet");
                    int st = rs.getInt("apply_status");
                    boolean fast = rs.getBoolean("apply_fast");
                    String asset = rs.getString("asset_code");
                    m.put("id", txId.toString().replace("-", ""));
                    m.put("amount", plain(amount));
                    // Off-chain/fast: fee 0; else project capital network withdrawFee.
                    m.put(
                            "transactionFee",
                            fast ? "0" : plain(capitalConfigService.withdrawFee(asset)));
                    m.put("coin", asset);
                    m.put("status", st);
                    m.put("address", applyAddr == null || applyAddr.isBlank() ? "LOCAL" : applyAddr);
                    m.put("addressTag", applyTag == null ? "" : applyTag);
                    // Binance 2024-06: internal/fast withdraws project txId as "Off-chain transfer"
                    m.put("txId", fast ? "Off-chain transfer" : rs.getString("idempotency_key"));
                    m.put("applyTime", APPLY_FMT.format(inst));
                    m.put("network", applyNet == null || applyNet.isBlank() ? "LOCAL" : applyNet);
                    m.put("transferType", fast ? 1 : 0);
                    m.put("withdrawOrderId", rs.getString("idempotency_key"));
                    m.put(
                            "info",
                            st == 3 ? "REJECTED" : (fast ? "FAST_WITHDRAW" : "LOCAL_SIM"));
                    m.put("confirmNo", capitalConfigService.minConfirm(asset));
                    m.put("walletType", applyWallet == null ? 0 : ((Number) applyWallet).intValue());
                    m.put("txKey", "");
                    // Binance: completeTime empty while in-progress (0/2/4/7).
                    m.put("completeTime", withdrawCompleteTime(st, inst));
                    return m;
                },
                args.toArray());
    }

    /** Binance withdraw status: 0/1/2/3/4/6/7. */
    private static void assertWithdrawStatus(int status) {
        if (status != 0
                && status != 1
                && status != 2
                && status != 3
                && status != 4
                && status != 6
                && status != 7) {
            throw new BusinessException(
                    "INVALID_STATUS",
                    "withdraw status must be 0/1/2/3/4/6/7",
                    HttpStatus.BAD_REQUEST);
        }
    }

    static String withdrawCompleteTime(int status, Instant applyInstant) {
        // In-progress: Email Sent / Awaiting Approval / Processing / Pending Top-Up
        if (status == 0 || status == 2 || status == 4 || status == 7) {
            return "";
        }
        return APPLY_FMT.format(applyInstant);
    }

    static List<UUID> parseIdList(String idList) {
        if (idList == null || idList.isBlank()) {
            return List.of();
        }
        String[] parts = idList.split(",");
        if (parts.length > 45) {
            throw new BusinessException(
                    "ID_LIST_TOO_LONG", "idList supports at most 45 ids", HttpStatus.BAD_REQUEST);
        }
        List<UUID> out = new ArrayList<>();
        for (String p : parts) {
            String id = p.trim().toLowerCase().replace("-", "");
            if (id.isEmpty()) {
                continue;
            }
            if (id.length() != 32) {
                throw new BusinessException("INVALID_ID", "invalid id in idList", HttpStatus.BAD_REQUEST);
            }
            String uuidStr = id.substring(0, 8)
                    + "-"
                    + id.substring(8, 12)
                    + "-"
                    + id.substring(12, 16)
                    + "-"
                    + id.substring(16, 20)
                    + "-"
                    + id.substring(20);
            try {
                out.add(UUID.fromString(uuidStr));
            } catch (IllegalArgumentException ex) {
                throw new BusinessException("INVALID_ID", "invalid id in idList", HttpStatus.BAD_REQUEST);
            }
        }
        return out;
    }

    private static TimeWindow window(Long startTime, Long endTime) {
        return window(startTime, endTime, MAX_RANGE_MS, "time range must be <= 90 days");
    }

    /**
     * Binance withdraw/history: {@code withdrawOrderId} implies ≤7d default/max window;
     * otherwise ≤90d.
     */
    private static TimeWindow withdrawWindow(Long startTime, Long endTime, String withdrawOrderId) {
        boolean byOrderId = withdrawOrderId != null && !withdrawOrderId.isBlank();
        long max = byOrderId ? WITHDRAW_ORDER_ID_RANGE_MS : MAX_RANGE_MS;
        String msg = byOrderId
                ? "time range must be <= 7 days when withdrawOrderId is set"
                : "time range must be <= 90 days";
        return window(startTime, endTime, max, msg);
    }

    private static TimeWindow window(Long startTime, Long endTime, long maxRangeMs, String rangeMessage) {
        long end = endTime == null ? System.currentTimeMillis() : endTime;
        long start = startTime == null ? end - maxRangeMs : startTime;
        if (start > end) {
            throw new BusinessException("INVALID_TIME", "startTime must be <= endTime", HttpStatus.BAD_REQUEST);
        }
        if (end - start > maxRangeMs) {
            throw new BusinessException("INVALID_TIME_RANGE", rangeMessage, HttpStatus.BAD_REQUEST);
        }
        return new TimeWindow(
                OffsetDateTime.ofInstant(Instant.ofEpochMilli(start), ZoneOffset.UTC),
                OffsetDateTime.ofInstant(Instant.ofEpochMilli(end), ZoneOffset.UTC));
    }

    private static int clampLimit(int limit) {
        if (limit <= 0) {
            return 500;
        }
        return Math.min(limit, 1000);
    }

    private static long stableId(UUID id) {
        long v = id.getMostSignificantBits() ^ id.getLeastSignificantBits();
        return v == Long.MIN_VALUE ? 0L : Math.abs(v);
    }

    private static String plain(BigDecimal v) {
        return v == null ? "0" : v.stripTrailingZeros().toPlainString();
    }

    private record TimeWindow(OffsetDateTime start, OffsetDateTime end) {}
}
