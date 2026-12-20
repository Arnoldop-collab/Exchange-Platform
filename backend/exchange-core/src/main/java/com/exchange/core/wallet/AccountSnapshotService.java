package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.BalanceView;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Binance Spot {@code GET /sapi/v1/accountSnapshot} (LOCAL: current SPOT balances as one snapshot).
 *
 * <p>Historical daily snapshots are not persisted yet — returns the live balance set once.
 * {@code totalAssetOfBtc} uses LOCAL dust_asset_rates (same source as getUserAsset btcValuation).
 */
@Service
public class AccountSnapshotService {

    private final LedgerService ledgerService;
    private final AssetWalletService assetWalletService;

    public AccountSnapshotService(LedgerService ledgerService, AssetWalletService assetWalletService) {
        this.ledgerService = ledgerService;
        this.assetWalletService = assetWalletService;
    }

    public Map<String, Object> snapshot(UUID accountId, String type, Long startTime, Long endTime, Integer limit) {
        String t = type == null ? "" : type.trim().toUpperCase();
        if (!"SPOT".equals(t)) {
            throw new BusinessException(
                    "UNSUPPORTED_SNAPSHOT_TYPE",
                    "LOCAL only supports type=SPOT",
                    HttpStatus.BAD_REQUEST);
        }
        if (startTime != null && endTime != null) {
            if (startTime > endTime) {
                throw new BusinessException("INVALID_TIME", "startTime must be <= endTime", HttpStatus.BAD_REQUEST);
            }
            if (endTime - startTime > 30L * 24 * 60 * 60 * 1000) {
                throw new BusinessException(
                        "INVALID_TIME_RANGE", "snapshot range must be <= 30 days", HttpStatus.BAD_REQUEST);
            }
        }
        int lim = limit == null ? 7 : Math.max(7, Math.min(limit, 30));
        Map<String, BigDecimal> btcRates = assetWalletService.btcValuationRates();
        // LOCAL: only one live snapshot is available regardless of limit.
        List<Map<String, Object>> balances = new ArrayList<>();
        BigDecimal totalBtc = BigDecimal.ZERO;
        for (BalanceView b : ledgerService.listBalances(accountId)) {
            BigDecimal free = nz(b.available());
            BigDecimal locked = nz(b.frozen());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("asset", b.assetCode());
            row.put("free", plain(free));
            row.put("locked", plain(locked));
            balances.add(row);
            BigDecimal rate = btcRates.getOrDefault(b.assetCode(), BigDecimal.ZERO);
            totalBtc = totalBtc.add(free.add(locked).multiply(rate));
        }
        totalBtc = totalBtc.setScale(8, RoundingMode.HALF_UP);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("balances", balances);
        data.put("totalAssetOfBtc", plain(totalBtc));
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("data", data);
        vo.put("type", "spot");
        vo.put("updateTime", System.currentTimeMillis());
        List<Map<String, Object>> vos = new ArrayList<>(1);
        vos.add(vo);
        // honor limit by truncation (still at most 1)
        if (lim < 1) {
            vos = List.of();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("code", 200);
        out.put("msg", "");
        out.put("snapshotVos", vos);
        return out;
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String plain(BigDecimal v) {
        if (v == null) {
            return "0";
        }
        return v.stripTrailingZeros().toPlainString();
    }
}
