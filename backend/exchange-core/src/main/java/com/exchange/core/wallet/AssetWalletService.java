package com.exchange.core.wallet;

import com.exchange.core.account.VipFeeService;
import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.BalanceView;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Binance Spot asset wallet queries: tradeFee + assetDetail + getUserAsset (LOCAL).
 */
@Service
public class AssetWalletService {

    /** LOCAL simulated BNB→BTC rate for valuation (not live market). */
    static final BigDecimal LOCAL_BNB_BTC_RATE = new BigDecimal("0.002");

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;
    private final VipFeeService vipFeeService;
    private final CapitalConfigService capitalConfigService;

    public AssetWalletService(
            JdbcTemplate jdbc,
            LedgerService ledgerService,
            VipFeeService vipFeeService,
            CapitalConfigService capitalConfigService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
        this.vipFeeService = vipFeeService;
        this.capitalConfigService = capitalConfigService;
    }

    /** Binance Spot {@code GET /sapi/v1/asset/tradeFee} (account VIP-adjusted). */
    public List<Map<String, Object>> tradeFee(UUID userId, String symbol) {
        int vip = vipFeeService.vipLevel(userId);
        StringBuilder sql = new StringBuilder(
                """
                SELECT symbol, maker_fee_bps, taker_fee_bps
                FROM symbols
                WHERE status = 'TRADING'
                """);
        List<Object> args = new ArrayList<>();
        if (symbol != null && !symbol.isBlank()) {
            sql.append(" AND symbol = ?");
            args.add(symbol.trim().toUpperCase());
        }
        sql.append(" ORDER BY symbol");
        List<Map<String, Object>> rows = jdbc.query(
                sql.toString(),
                (rs, i) -> {
                    int maker = VipFeeService.applyDiscount(rs.getInt("maker_fee_bps"), vip);
                    int taker = VipFeeService.applyDiscount(rs.getInt("taker_fee_bps"), vip);
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("symbol", rs.getString("symbol"));
                    m.put("makerCommission", bpsToRate(maker));
                    m.put("takerCommission", bpsToRate(taker));
                    return m;
                },
                args.toArray());
        if (symbol != null && !symbol.isBlank() && rows.isEmpty()) {
            throw new BusinessException(
                    "SYMBOL_NOT_FOUND", "Unknown symbol: " + symbol.trim().toUpperCase(), HttpStatus.BAD_REQUEST);
        }
        return rows;
    }

    /**
     * Binance Spot {@code GET /sapi/v1/asset/assetDetail}.
     * Response is a map keyed by asset code.
     */
    public Map<String, Object> assetDetail(String asset) {
        StringBuilder sql = new StringBuilder(
                """
                SELECT code, name, status
                FROM assets
                WHERE status = 'ENABLED'
                """);
        List<Object> args = new ArrayList<>();
        if (asset != null && !asset.isBlank()) {
            sql.append(" AND code = ?");
            args.add(asset.trim().toUpperCase());
        }
        sql.append(" ORDER BY code");
        List<Map<String, Object>> rows = jdbc.query(
                sql.toString(),
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("code", rs.getString("code"));
                    m.put("name", rs.getString("name"));
                    return m;
                },
                args.toArray());
        if (asset != null && !asset.isBlank() && rows.isEmpty()) {
            throw new BusinessException(
                    "ASSET_NOT_FOUND", "Unknown asset: " + asset.trim().toUpperCase(), HttpStatus.BAD_REQUEST);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            String code = (String) row.get("code");
            CapitalConfigService.NetworkLimits lim = capitalConfigService.networkLimits(code);
            // Binance: false only when ALL networks disabled; LOCAL has single LOCAL network.
            boolean depositStatus = lim.depositEnable() && !lim.busy();
            boolean withdrawStatus = lim.withdrawEnable() && !lim.busy();
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("minWithdrawAmount", plain(lim.withdrawMin()));
            detail.put("depositStatus", depositStatus);
            // Binance assetDetail withdrawFee is numeric; LOCAL from capital_network_limits.
            detail.put("withdrawFee", lim.withdrawFee());
            detail.put("withdrawStatus", withdrawStatus);
            if (!depositStatus) {
                detail.put("depositTip", depositTip(lim));
            }
            out.put(code, detail);
        }
        return out;
    }

    /** Binance {@code depositTip}: reason when depositStatus is false. */
    static String depositTip(CapitalConfigService.NetworkLimits lim) {
        if (lim.specialTips() != null && !lim.specialTips().isBlank()) {
            return lim.specialTips();
        }
        if (lim.busy()) {
            return "Network busy";
        }
        return "Deposit suspended";
    }

    /**
     * Binance Spot {@code POST /sapi/v3/asset/getUserAsset}.
     * Returns non-zero balances by default; optional {@code asset} filter; optional BTC valuation.
     */
    public List<Map<String, Object>> getUserAsset(UUID accountId, String asset, boolean needBtcValuation) {
        String filter = asset == null || asset.isBlank() ? null : asset.trim().toUpperCase();
        if (filter != null) {
            Integer ok = jdbc.query(
                    "SELECT 1 FROM assets WHERE code = ? AND status = 'ENABLED'",
                    rs -> rs.next() ? 1 : null,
                    filter);
            if (ok == null) {
                throw new BusinessException("ASSET_NOT_FOUND", "Unknown asset: " + filter, HttpStatus.BAD_REQUEST);
            }
        }

        Map<String, BigDecimal> btcRates = needBtcValuation ? loadBtcRates() : Map.of();
        Map<String, BigDecimal> withdrawingByCoin = capitalConfigService.pendingWithdrawingByCoin(accountId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (BalanceView b : ledgerService.listBalances(accountId)) {
            String code = b.assetCode();
            if (filter != null && !filter.equals(code)) {
                continue;
            }
            BigDecimal free = nz(b.available());
            BigDecimal locked = nz(b.frozen());
            BigDecimal withdrawing = withdrawingByCoin.getOrDefault(code, BigDecimal.ZERO);
            if (filter == null
                    && free.signum() == 0
                    && locked.signum() == 0
                    && withdrawing.signum() == 0) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("asset", code);
            row.put("free", plain(free));
            row.put("locked", plain(locked));
            row.put("freeze", "0");
            row.put("withdrawing", plain(withdrawing));
            row.put("ipoable", "0");
            if (needBtcValuation) {
                BigDecimal rate = btcRates.getOrDefault(code, BigDecimal.ZERO);
                BigDecimal valuation = free.add(locked).multiply(rate).setScale(8, RoundingMode.HALF_UP);
                row.put("btcValuation", plain(valuation));
            }
            out.add(row);
        }
        // Explicit asset filter with zero balance still returns a zero row (Binance-compatible).
        if (filter != null && out.isEmpty()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("asset", filter);
            row.put("free", "0");
            row.put("locked", "0");
            row.put("freeze", "0");
            row.put("withdrawing", plain(withdrawingByCoin.getOrDefault(filter, BigDecimal.ZERO)));
            row.put("ipoable", "0");
            if (needBtcValuation) {
                row.put("btcValuation", "0");
            }
            out.add(row);
        }
        return out;
    }

    /**
     * LOCAL BTC valuation rates for getUserAsset / accountSnapshot (dust_asset_rates + BTC=1 + BNB).
     */
    public Map<String, BigDecimal> btcValuationRates() {
        return loadBtcRates();
    }

    private Map<String, BigDecimal> loadBtcRates() {
        Map<String, BigDecimal> rates = new HashMap<>();
        rates.put("BTC", BigDecimal.ONE);
        rates.put("BNB", LOCAL_BNB_BTC_RATE);
        jdbc.query(
                "SELECT asset_code, to_btc_rate FROM dust_asset_rates",
                rs -> {
                    while (rs.next()) {
                        rates.put(rs.getString("asset_code"), rs.getBigDecimal("to_btc_rate"));
                    }
                    return null;
                });
        return rates;
    }

    static String bpsToRate(int bps) {
        return BigDecimal.valueOf(bps)
                .divide(BigDecimal.valueOf(10_000), 8, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
