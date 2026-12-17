package com.exchange.core.wallet;

import com.exchange.core.common.api.BusinessException;
import com.exchange.core.ledger.LedgerModels.BalanceView;
import com.exchange.core.ledger.service.LedgerService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Binance Spot capital config + deposit address (LOCAL).
 */
@Service
public class CapitalConfigService {

    public static final String NETWORK_LOCAL = "LOCAL";

    private final JdbcTemplate jdbc;
    private final LedgerService ledgerService;

    public CapitalConfigService(JdbcTemplate jdbc, LedgerService ledgerService) {
        this.jdbc = jdbc;
        this.ledgerService = ledgerService;
    }

    /** Binance Spot {@code GET /sapi/v1/capital/config/getall}. */
    public List<Map<String, Object>> configGetAll(UUID accountId) {
        Map<String, BalanceView> bal = new LinkedHashMap<>();
        for (BalanceView b : ledgerService.listBalances(accountId)) {
            bal.put(b.assetCode(), b);
        }
        List<Map<String, Object>> assets = jdbc.query(
                """
                SELECT code, name, status
                FROM assets
                WHERE status = 'ENABLED'
                ORDER BY code
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("code", rs.getString("code"));
                    m.put("name", rs.getString("name"));
                    return m;
                });
        List<Map<String, Object>> out = new ArrayList<>(assets.size());
        for (Map<String, Object> a : assets) {
            String coin = (String) a.get("code");
            BalanceView b = bal.get(coin);
            BigDecimal free = b == null || b.available() == null ? BigDecimal.ZERO : b.available();
            BigDecimal locked = b == null || b.frozen() == null ? BigDecimal.ZERO : b.frozen();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("coin", coin);
            row.put("depositAllEnable", true);
            // Real mainnet withdraw remains disabled; LOCAL sim withdraw is separate API.
            row.put("withdrawAllEnable", false);
            row.put("name", a.get("name"));
            row.put("free", plain(free));
            row.put("locked", plain(locked));
            row.put("freeze", "0");
            row.put("withdrawing", "0");
            row.put("ipoing", "0");
            row.put("ipoable", "0");
            row.put("storage", "0");
            row.put("isLegalMoney", false);
            row.put("trading", true);
            row.put("networkList", List.of(localNetwork(coin)));
            out.add(row);
        }
        return out;
    }

    /**
     * Binance Spot {@code GET /sapi/v1/capital/deposit/address}.
     * Idempotent: same account/coin/network always returns the same LOCAL address.
     */
    @Transactional
    public Map<String, Object> depositAddress(UUID accountId, String coin, String network) {
        if (coin == null || coin.isBlank()) {
            throw new BusinessException("COIN_REQUIRED", "coin is required", HttpStatus.BAD_REQUEST);
        }
        String asset = coin.trim().toUpperCase();
        String net = (network == null || network.isBlank()) ? NETWORK_LOCAL : network.trim().toUpperCase();
        if (!NETWORK_LOCAL.equals(net)) {
            throw new BusinessException(
                    "UNSUPPORTED_NETWORK",
                    "Only LOCAL network is available (mainnet deposit disabled)",
                    HttpStatus.BAD_REQUEST);
        }
        Integer enabled = jdbc.query(
                "SELECT 1 FROM assets WHERE code = ? AND status = 'ENABLED'",
                rs -> rs.next() ? 1 : null,
                asset);
        if (enabled == null) {
            throw new BusinessException("ASSET_NOT_FOUND", "Unknown or disabled coin", HttpStatus.BAD_REQUEST);
        }
        Map<String, Object> existing = jdbc.query(
                """
                SELECT address, address_tag
                FROM capital_deposit_addresses
                WHERE account_id = ? AND asset_code = ? AND network = ?
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("address", rs.getString("address"));
                    m.put("tag", rs.getString("address_tag"));
                    return m;
                },
                accountId,
                asset,
                net);
        String address;
        String tag = "";
        if (existing != null) {
            address = (String) existing.get("address");
            tag = existing.get("tag") == null ? "" : (String) existing.get("tag");
        } else {
            address = synthesizeAddress(accountId, asset, net);
            try {
                jdbc.update(
                        """
                        INSERT INTO capital_deposit_addresses (account_id, asset_code, network, address, address_tag)
                        VALUES (?, ?, ?, ?, ?)
                        """,
                        accountId,
                        asset,
                        net,
                        address,
                        tag);
            } catch (DuplicateKeyException ex) {
                // concurrent insert — re-read
                return depositAddress(accountId, asset, net);
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("address", address);
        out.put("coin", asset);
        out.put("tag", tag);
        out.put("url", "");
        return out;
    }

    private static Map<String, Object> localNetwork(String coin) {
        Map<String, Object> n = new LinkedHashMap<>();
        n.put("network", NETWORK_LOCAL);
        n.put("coin", coin);
        n.put("withdrawIntegerMultiple", "0");
        n.put("isDefault", true);
        n.put("depositEnable", true);
        n.put("withdrawEnable", false);
        n.put("depositDesc", "");
        n.put("withdrawDesc", "Mainnet withdraw disabled; use LOCAL simulate withdraw API");
        n.put("specialTips", "LOCAL simulated network only");
        n.put("specialWithdrawTips", "");
        n.put("name", "Local Simulated Network");
        n.put("resetAddressStatus", false);
        n.put("addressRegex", "^LOCAL-[A-Z0-9]+-[a-f0-9]{16}$");
        n.put("memoRegex", "");
        n.put("withdrawFee", "0");
        n.put("withdrawMin", "0");
        n.put("withdrawMax", "9999999999");
        n.put("withdrawInternalMin", "0");
        n.put("depositDust", "0");
        n.put("minConfirm", 1);
        n.put("unLockConfirm", 0);
        n.put("sameAddress", false);
        n.put("withdrawTag", false);
        n.put("estimatedArrivalTime", 0);
        n.put("busy", false);
        n.put("contractAddressUrl", "");
        n.put("contractAddress", "");
        return n;
    }

    static String synthesizeAddress(UUID accountId, String asset, String network) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] dig = md.digest((accountId + ":" + asset + ":" + network).getBytes(StandardCharsets.UTF_8));
            String hex = HexFormat.of().formatHex(dig).substring(0, 16);
            return "LOCAL-" + asset + "-" + hex;
        } catch (Exception e) {
            throw new IllegalStateException("address synthesis failed", e);
        }
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }
}
