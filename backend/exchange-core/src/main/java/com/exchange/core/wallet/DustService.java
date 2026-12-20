package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.LedgerTxResult;
import com.exchange.core.ledger.Money;
import com.exchange.core.ledger.service.LedgerService;
import com.exchange.core.ledger.service.LedgerService.DustLeg;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot dust conversion (LOCAL): dust-btc preview, dust transfer, dribblet log.
 * Exchange rates are simulated LOCAL quotes — not live market prices.
 */
@Service
public class DustService {

    public static final String TARGET_ASSET = "BNB";
    /** Binance-documented dribblet commission fraction (2%). */
    public static final BigDecimal DRIBBLET_PERCENTAGE = new BigDecimal("0.02");

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;

    public DustService(JdbcTemplate jdbc, LedgerService ledgerService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
    }

    /**
     * Normalize Binance {@code accountType} for dust endpoints.
     * LOCAL: {@code SPOT} (default) / {@code FUNDING}; {@code MARGIN} deferred.
     */
    public static String normalizeAccountType(String accountType) {
        if (accountType == null || accountType.isBlank()) {
            return "SPOT";
        }
        String t = accountType.trim().toUpperCase();
        if ("SPOT".equals(t) || "MAIN".equals(t)) {
            return "SPOT";
        }
        if ("FUNDING".equals(t)) {
            return "FUNDING";
        }
        if ("MARGIN".equals(t)) {
            throw new BusinessException(
                    "UNSUPPORTED_ACCOUNT_TYPE",
                    "MARGIN dust deferred; use SPOT or FUNDING",
                    HttpStatus.BAD_REQUEST);
        }
        throw new BusinessException(
                "INVALID_ACCOUNT_TYPE",
                "accountType must be SPOT or FUNDING",
                HttpStatus.BAD_REQUEST);
    }

    /** Binance Spot {@code POST /sapi/v1/asset/dust-btc}. */
    public Map<String, Object> dustBtc(UUID accountId) {
        return dustBtc(accountId, "SPOT");
    }

    public Map<String, Object> dustBtc(UUID accountId, String accountType) {
        String type = normalizeAccountType(accountType);
        List<Convertible> convertibles = listConvertibles(accountId);
        BigDecimal totalBtc = BigDecimal.ZERO;
        BigDecimal totalBnb = BigDecimal.ZERO;
        List<Map<String, Object>> details = new ArrayList<>();
        for (Convertible c : convertibles) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("asset", c.asset());
            d.put("assetFullName", c.assetFullName());
            d.put("amountFree", plain(c.amountFree()));
            d.put("toBTC", plain(c.toBtc()));
            d.put("toBNB", plain(c.toBnb()));
            d.put("toBNBOffExchange", plain(c.toBnbOffExchange()));
            d.put("exchange", plain(c.exchangeFee()));
            details.add(d);
            totalBtc = totalBtc.add(c.toBtc());
            totalBnb = totalBnb.add(c.toBnb());
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("details", details);
        out.put("totalTransferBtc", plain(totalBtc));
        out.put("totalTransferBNB", plain(totalBnb));
        out.put("dribbletPercentage", DRIBBLET_PERCENTAGE.stripTrailingZeros().toPlainString());
        out.put("accountType", type);
        return out;
    }

    /**
     * Binance Spot {@code POST /sapi/v1/asset/dust}.
     * Idempotent when {@code idempotencyKey} is supplied.
     */
    @Transactional
    public Map<String, Object> dustTransfer(UUID accountId, List<String> assets, String idempotencyKey) {
        return dustTransfer(accountId, assets, idempotencyKey, "SPOT");
    }

    @Transactional
    public Map<String, Object> dustTransfer(
            UUID accountId, List<String> assets, String idempotencyKey, String accountType) {
        String type = normalizeAccountType(accountType);
        if (assets == null || assets.isEmpty()) {
            throw new BusinessException("INVALID_DUST", "asset is required", HttpStatus.BAD_REQUEST);
        }
        Set<String> wanted = new LinkedHashSet<>();
        for (String a : assets) {
            if (a == null || a.isBlank()) {
                continue;
            }
            wanted.add(a.trim().toUpperCase());
        }
        if (wanted.isEmpty()) {
            throw new BusinessException("INVALID_DUST", "asset is required", HttpStatus.BAD_REQUEST);
        }
        if (wanted.contains(TARGET_ASSET)) {
            throw new BusinessException("INVALID_DUST", "Cannot convert BNB dust to BNB", HttpStatus.BAD_REQUEST);
        }

        String key = (idempotencyKey == null || idempotencyKey.isBlank())
                ? "dust:" + accountId + ":" + UUID.randomUUID()
                : "dust:" + accountId + ":" + idempotencyKey.trim();

        Map<String, Object> reused = loadByIdempotency(key);
        if (reused != null) {
            Map<String, Object> resp = toTransferResponse(reused, true);
            resp.put("accountType", type);
            return resp;
        }

        Map<String, Convertible> byAsset = new LinkedHashMap<>();
        for (Convertible c : listConvertibles(accountId)) {
            byAsset.put(c.asset(), c);
        }
        List<Convertible> selected = new ArrayList<>();
        for (String asset : wanted) {
            Convertible c = byAsset.get(asset);
            if (c == null) {
                throw new BusinessException(
                        "DUST_NOT_ELIGIBLE",
                        "Asset not eligible for dust conversion: " + asset,
                        HttpStatus.BAD_REQUEST);
            }
            selected.add(c);
        }

        List<DustLeg> legs = new ArrayList<>();
        BigDecimal totalTransfered = BigDecimal.ZERO;
        BigDecimal totalFee = BigDecimal.ZERO;
        long operateTime = System.currentTimeMillis();
        for (Convertible c : selected) {
            legs.add(new DustLeg(c.asset(), c.amountFree(), c.toBnbOffExchange(), c.exchangeFee()));
            totalTransfered = totalTransfered.add(c.toBnbOffExchange());
            totalFee = totalFee.add(c.exchangeFee());
        }

        LedgerTxResult tx = ledgerService.dustConvert(accountId, TARGET_ASSET, legs, key);
        if (tx.reused()) {
            Map<String, Object> existing = loadByIdempotency(key);
            if (existing != null) {
                Map<String, Object> resp = toTransferResponse(existing, true);
                resp.put("accountType", type);
                return resp;
            }
        }

        Long conversionId = jdbc.query(
                """
                INSERT INTO dust_conversions (
                    account_id, operate_time_ms, total_transfered_amount, total_service_charge_amount,
                    ledger_tx_id, idempotency_key)
                VALUES (?, ?, ?, ?, ?, ?)
                RETURNING id
                """,
                rs -> rs.next() ? rs.getLong(1) : null,
                accountId,
                operateTime,
                totalTransfered,
                totalFee,
                tx.txId(),
                key);
        if (conversionId == null) {
            throw new IllegalStateException("Failed to persist dust conversion");
        }
        for (Convertible c : selected) {
            jdbc.update(
                    """
                    INSERT INTO dust_conversion_details (
                        conversion_id, from_asset, amount, transfered_amount, service_charge_amount, operate_time_ms)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    conversionId,
                    c.asset(),
                    c.amountFree(),
                    c.toBnbOffExchange(),
                    c.exchangeFee(),
                    operateTime);
        }

        Map<String, Object> stored = loadByIdempotency(key);
        Map<String, Object> resp = toTransferResponse(stored, false);
        resp.put("accountType", type);
        return resp;
    }

    /**
     * Binance Spot {@code POST /sapi/v1/asset/dust-convert/query-convertible-assets}.
     * LOCAL: {@code targetAsset}=BNB|BTC; settles only to BNB on convert.
     */
    public Map<String, Object> queryConvertibleAssets(UUID accountId, String targetAsset, String accountType) {
        String type = normalizeAccountType(accountType);
        String target = normalizeDustConvertTarget(targetAsset);
        List<Convertible> convertibles = listConvertibles(accountId);
        BigDecimal totalQuota = BigDecimal.ZERO;
        BigDecimal totalTarget = BigDecimal.ZERO;
        List<Map<String, Object>> details = new ArrayList<>();
        for (Convertible c : convertibles) {
            BigDecimal toTarget = "BTC".equals(target) ? c.toBtc() : c.toBnb();
            BigDecimal fee = toTarget.multiply(DRIBBLET_PERCENTAGE).setScale(8, RoundingMode.HALF_UP);
            BigDecimal off = toTarget.subtract(fee).max(BigDecimal.ZERO.setScale(8));
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("asset", c.asset());
            d.put("assetFullName", c.assetFullName());
            d.put("amountFree", plain(c.amountFree()));
            d.put("exchange", plain(fee));
            d.put("toQuotaAssetAmount", plain(toTarget));
            d.put("toTargetAssetAmount", plain(toTarget));
            d.put("toTargetAssetOffExchange", plain(off));
            details.add(d);
            totalQuota = totalQuota.add(toTarget);
            totalTarget = totalTarget.add(toTarget);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("dribbletPercentage", DRIBBLET_PERCENTAGE.stripTrailingZeros().toPlainString());
        out.put("totalTransferQuotaAssetAmount", plain(totalQuota));
        out.put("totalTransferTargetAssetAmount", plain(totalTarget));
        out.put("dribbletBase", "10");
        out.put("details", details);
        out.put("accountType", type);
        out.put("targetAsset", target);
        return out;
    }

    /**
     * Binance Spot {@code POST /sapi/v1/asset/dust-convert/convert}.
     * LOCAL: only {@code targetAsset}=BNB (default); ledger settles to BNB like {@code /asset/dust}.
     */
    @Transactional
    public Map<String, Object> dustConvert(
            UUID accountId, String asset, String accountType, String clientId, String targetAsset) {
        String target = normalizeDustConvertTarget(targetAsset == null || targetAsset.isBlank() ? "BNB" : targetAsset);
        if (!"BNB".equals(target)) {
            throw new BusinessException(
                    "UNSUPPORTED_TARGET_ASSET",
                    "LOCAL dust-convert settle supports targetAsset=BNB only",
                    HttpStatus.BAD_REQUEST);
        }
        if (asset == null || asset.isBlank()) {
            throw new BusinessException("INVALID_DUST", "asset is required", HttpStatus.BAD_REQUEST);
        }
        // Binance may pass a single asset or comma-separated list.
        List<String> assets = new ArrayList<>();
        for (String part : asset.split(",")) {
            if (part != null && !part.isBlank()) {
                assets.add(part.trim().toUpperCase());
            }
        }
        String idem = (clientId == null || clientId.isBlank()) ? null : clientId.trim();
        return dustTransfer(accountId, assets, idem, accountType);
    }

    static String normalizeDustConvertTarget(String targetAsset) {
        if (targetAsset == null || targetAsset.isBlank()) {
            throw new BusinessException(
                    "TARGET_ASSET_REQUIRED", "targetAsset is required", HttpStatus.BAD_REQUEST);
        }
        String t = targetAsset.trim().toUpperCase();
        if ("BNB".equals(t) || "BTC".equals(t)) {
            return t;
        }
        throw new BusinessException(
                "UNSUPPORTED_TARGET_ASSET",
                "LOCAL dust-convert targetAsset must be BNB or BTC",
                HttpStatus.BAD_REQUEST);
    }

    /** Binance Spot {@code GET /sapi/v1/asset/dribblet}. */
    public Map<String, Object> dribblet(UUID accountId, Long startTime, Long endTime) {
        return dribblet(accountId, startTime, endTime, "SPOT");
    }

    public Map<String, Object> dribblet(UUID accountId, Long startTime, Long endTime, String accountType) {
        String type = normalizeAccountType(accountType);
        StringBuilder sql = new StringBuilder(
                """
                SELECT id, operate_time_ms, total_transfered_amount, total_service_charge_amount
                FROM dust_conversions
                WHERE account_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(accountId);
        if (startTime != null) {
            sql.append(" AND operate_time_ms >= ?");
            args.add(startTime);
        }
        if (endTime != null) {
            sql.append(" AND operate_time_ms <= ?");
            args.add(endTime);
        }
        sql.append(" ORDER BY operate_time_ms DESC LIMIT 100");

        List<Map<String, Object>> rows = jdbc.query(
                sql.toString(),
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("operateTime", rs.getLong("operate_time_ms"));
                    m.put("totalTransferedAmount", plain(rs.getBigDecimal("total_transfered_amount")));
                    m.put("totalServiceChargeAmount", plain(rs.getBigDecimal("total_service_charge_amount")));
                    return m;
                },
                args.toArray());

        List<Map<String, Object>> dribblets = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            long id = (Long) row.get("id");
            List<Map<String, Object>> details = jdbc.query(
                    """
                    SELECT id, from_asset, amount, transfered_amount, service_charge_amount, operate_time_ms
                    FROM dust_conversion_details
                    WHERE conversion_id = ?
                    ORDER BY id
                    """,
                    (rs, i) -> {
                        Map<String, Object> d = new LinkedHashMap<>();
                        d.put("transId", rs.getLong("id"));
                        d.put("serviceChargeAmount", plain(rs.getBigDecimal("service_charge_amount")));
                        d.put("amount", plain(rs.getBigDecimal("amount")));
                        d.put("operateTime", rs.getLong("operate_time_ms"));
                        d.put("transferedAmount", plain(rs.getBigDecimal("transfered_amount")));
                        d.put("fromAsset", rs.getString("from_asset"));
                        d.put("targetAsset", TARGET_ASSET);
                        return d;
                    },
                    id);
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("operateTime", row.get("operateTime"));
            entry.put("totalTransferedAmount", row.get("totalTransferedAmount"));
            entry.put("totalServiceChargeAmount", row.get("totalServiceChargeAmount"));
            entry.put("transId", id);
            entry.put("userAssetDribbletDetails", details);
            dribblets.add(entry);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", dribblets.size());
        out.put("userAssetDribblets", dribblets);
        out.put("accountType", type);
        return out;
    }

    private List<Convertible> listConvertibles(UUID accountId) {
        return jdbc.query(
                """
                SELECT a.code AS asset_code, a.name AS asset_name, a.precision_scale,
                       COALESCE(b.available, 0) AS available,
                       r.to_bnb_rate, r.to_btc_rate, r.max_dust_amount
                FROM dust_asset_rates r
                JOIN assets a ON a.code = r.asset_code AND a.status = 'ENABLED'
                LEFT JOIN account_balances b
                    ON b.account_id = ? AND b.asset_code = r.asset_code
                WHERE r.asset_code <> ?
                  AND COALESCE(b.available, 0) > 0
                  AND COALESCE(b.available, 0) <= r.max_dust_amount
                ORDER BY a.code
                """,
                (rs, i) -> {
                    String asset = rs.getString("asset_code");
                    String name = rs.getString("asset_name");
                    int scale = rs.getInt("precision_scale");
                    BigDecimal available = Money.normalize(rs.getBigDecimal("available"), scale);
                    BigDecimal toBnbRate = rs.getBigDecimal("to_bnb_rate");
                    BigDecimal toBtcRate = rs.getBigDecimal("to_btc_rate");
                    BigDecimal toBnb = available.multiply(toBnbRate).setScale(8, RoundingMode.HALF_UP);
                    BigDecimal toBtc = available.multiply(toBtcRate).setScale(8, RoundingMode.HALF_UP);
                    BigDecimal fee = toBnb.multiply(DRIBBLET_PERCENTAGE).setScale(8, RoundingMode.HALF_UP);
                    BigDecimal offExchange = toBnb.subtract(fee).max(BigDecimal.ZERO.setScale(8));
                    return new Convertible(asset, name, available, toBtc, toBnb, offExchange, fee);
                },
                accountId,
                TARGET_ASSET);
    }

    private Map<String, Object> loadByIdempotency(String key) {
        List<Map<String, Object>> rows = jdbc.query(
                """
                SELECT id, operate_time_ms, total_transfered_amount, total_service_charge_amount
                FROM dust_conversions
                WHERE idempotency_key = ?
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("operateTime", rs.getLong("operate_time_ms"));
                    m.put("totalTransferedAmount", rs.getBigDecimal("total_transfered_amount"));
                    m.put("totalServiceChargeAmount", rs.getBigDecimal("total_service_charge_amount"));
                    return m;
                },
                key);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> head = rows.get(0);
        long id = (Long) head.get("id");
        List<Map<String, Object>> details = jdbc.query(
                """
                SELECT from_asset, amount, transfered_amount, service_charge_amount, operate_time_ms, id
                FROM dust_conversion_details
                WHERE conversion_id = ?
                ORDER BY id
                """,
                (rs, i) -> {
                    Map<String, Object> d = new LinkedHashMap<>();
                    d.put("amount", plain(rs.getBigDecimal("amount")));
                    d.put("fromAsset", rs.getString("from_asset"));
                    d.put("operateTime", rs.getLong("operate_time_ms"));
                    d.put("serviceChargeAmount", plain(rs.getBigDecimal("service_charge_amount")));
                    d.put("tranId", rs.getLong("id"));
                    d.put("transferedAmount", plain(rs.getBigDecimal("transfered_amount")));
                    return d;
                },
                id);
        head.put("transferResult", details);
        return head;
    }

    private Map<String, Object> toTransferResponse(Map<String, Object> stored, boolean reused) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(
                "totalServiceCharge",
                plain((BigDecimal) stored.get("totalServiceChargeAmount")));
        out.put(
                "totalTransfered",
                plain((BigDecimal) stored.get("totalTransferedAmount")));
        out.put("transferResult", stored.get("transferResult"));
        out.put("reused", reused);
        return out;
    }

    private static String plain(BigDecimal v) {
        if (v == null) {
            return "0";
        }
        return v.stripTrailingZeros().toPlainString();
    }

    private record Convertible(
            String asset,
            String assetFullName,
            BigDecimal amountFree,
            BigDecimal toBtc,
            BigDecimal toBnb,
            BigDecimal toBnbOffExchange,
            BigDecimal exchangeFee) {}
}
