package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Binance Spot asset wallet queries: tradeFee + assetDetail (LOCAL).
 */
@Service
public class AssetWalletService {

    private final JdbcTemplate jdbc;

    public AssetWalletService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Binance Spot {@code GET /sapi/v1/asset/tradeFee}. */
    public List<Map<String, Object>> tradeFee(String symbol) {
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
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("symbol", rs.getString("symbol"));
                    m.put("makerCommission", bpsToRate(rs.getInt("maker_fee_bps")));
                    m.put("takerCommission", bpsToRate(rs.getInt("taker_fee_bps")));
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
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("minWithdrawAmount", "0");
            detail.put("depositStatus", true);
            detail.put("withdrawFee", 0);
            // Mainnet withdraw disabled by platform policy; LOCAL sim withdraw is separate.
            detail.put("withdrawStatus", false);
            detail.put("depositTip", "");
            out.put(code, detail);
        }
        return out;
    }

    static String bpsToRate(int bps) {
        return BigDecimal.valueOf(bps)
                .divide(BigDecimal.valueOf(10_000), 8, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }
}
