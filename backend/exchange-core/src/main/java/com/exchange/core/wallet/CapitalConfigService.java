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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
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

    /** Binance networkList.addressRegex for LOCAL simulated addresses. */
    public static final String LOCAL_ADDRESS_REGEX = "^LOCAL-[A-Z0-9]+-[a-f0-9]{16}$";

    /** Binance networkList.memoRegex when withdrawTag is enabled. */
    public static final String LOCAL_MEMO_REGEX = "^[0-9A-Za-z\\-_]{1,120}$";

    private static final Pattern LOCAL_ADDRESS_PATTERN = Pattern.compile(LOCAL_ADDRESS_REGEX);
    private static final Pattern LOCAL_MEMO_PATTERN = Pattern.compile(LOCAL_MEMO_REGEX);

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
        Map<String, BigDecimal> withdrawingByCoin = pendingWithdrawingByCoin(accountId);
        Set<String> tradingAssets = tradingAssetCodes();
        List<Map<String, Object>> assets = jdbc.query(
                """
                SELECT code, name, status, is_legal_money
                FROM assets
                WHERE status = 'ENABLED'
                ORDER BY code
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("code", rs.getString("code"));
                    m.put("name", rs.getString("name"));
                    m.put("isLegalMoney", rs.getBoolean("is_legal_money"));
                    return m;
                });
        List<Map<String, Object>> out = new ArrayList<>(assets.size());
        for (Map<String, Object> a : assets) {
            String coin = (String) a.get("code");
            BalanceView b = bal.get(coin);
            BigDecimal free = b == null || b.available() == null ? BigDecimal.ZERO : b.available();
            BigDecimal locked = b == null || b.frozen() == null ? BigDecimal.ZERO : b.frozen();
            BigDecimal withdrawing = withdrawingByCoin.getOrDefault(coin, BigDecimal.ZERO);
            NetworkLimits lim = networkLimits(coin);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("coin", coin);
            // Coin-level flags follow LOCAL network (single network); busy suspends both.
            row.put("depositAllEnable", lim.depositEnable() && !lim.busy());
            row.put("withdrawAllEnable", lim.withdrawEnable() && !lim.busy());
            row.put("name", a.get("name"));
            row.put("free", plain(free));
            row.put("locked", plain(locked));
            row.put("freeze", "0");
            // Binance: amount in Pending Top-Up / in-flight withdraw (LOCAL: status=7).
            row.put("withdrawing", plain(withdrawing));
            row.put("ipoing", "0");
            row.put("ipoable", "0");
            row.put("storage", "0");
            row.put("isLegalMoney", Boolean.TRUE.equals(a.get("isLegalMoney")));
            // Binance: tradable on Spot when asset appears on a TRADING symbol (base or quote).
            row.put("trading", tradingAssets.contains(coin));
            row.put("networkList", List.of(localNetwork(coin, lim)));
            out.add(row);
        }
        return out;
    }

    /**
     * Assets that appear as base or quote on at least one {@code symbols.status=TRADING} market.
     * Used by getall {@code trading} projection.
     */
    Set<String> tradingAssetCodes() {
        List<String> rows = jdbc.query(
                """
                SELECT DISTINCT asset_code
                FROM (
                    SELECT base_asset AS asset_code FROM symbols WHERE status = 'TRADING'
                    UNION
                    SELECT quote_asset AS asset_code FROM symbols WHERE status = 'TRADING'
                ) t
                """,
                (rs, i) -> rs.getString("asset_code"));
        return new LinkedHashSet<>(rows);
    }

    /**
     * Sum of Pending Top-Up withdraw amounts (status 7) for a single account.
     * Used by {@code wallet/balance} assetBalances {@code withdrawing} (per wallet).
     */
    public Map<String, BigDecimal> pendingWithdrawingByAccount(UUID accountId) {
        List<Map<String, Object>> rows = jdbc.query(
                """
                SELECT wa.coin, COALESCE(SUM(wa.amount), 0) AS qty
                FROM capital_withdraw_applies wa
                WHERE wa.status = 7 AND wa.account_id = ?
                GROUP BY wa.coin
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("coin", rs.getString("coin"));
                    m.put("qty", rs.getBigDecimal("qty"));
                    return m;
                },
                accountId);
        return toWithdrawingMap(rows);
    }

    /**
     * Sum of Pending Top-Up withdraw amounts (status 7) for SPOT+FUNDING accounts of the same user.
     * Used by getall {@code withdrawing} projection.
     */
    public Map<String, BigDecimal> pendingWithdrawingByCoin(UUID spotAccountId) {
        List<Map<String, Object>> rows = jdbc.query(
                """
                SELECT wa.coin, COALESCE(SUM(wa.amount), 0) AS qty
                FROM capital_withdraw_applies wa
                WHERE wa.status = 7
                  AND wa.account_id IN (
                      SELECT a2.id FROM accounts a2
                      WHERE a2.user_id = (SELECT a1.user_id FROM accounts a1 WHERE a1.id = ?)
                        AND a2.mode = 'LOCAL' AND a2.status = 'ACTIVE'
                        AND a2.account_type IN ('SPOT', 'FUNDING')
                  )
                GROUP BY wa.coin
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("coin", rs.getString("coin"));
                    m.put("qty", rs.getBigDecimal("qty"));
                    return m;
                },
                spotAccountId);
        return toWithdrawingMap(rows);
    }

    private static Map<String, BigDecimal> toWithdrawingMap(List<Map<String, Object>> rows) {
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            BigDecimal qty = (BigDecimal) r.get("qty");
            out.put((String) r.get("coin"), qty == null ? BigDecimal.ZERO : qty);
        }
        return out;
    }

    /**
     * LOCAL Fast Withdraw / internal transfer minimum for {@code coin} on LOCAL network.
     * Missing row → default {@code 0} (no gate).
     */
    public BigDecimal withdrawInternalMin(String coin) {
        if (coin == null || coin.isBlank()) {
            return BigDecimal.ZERO;
        }
        return networkLimits(coin.trim().toUpperCase()).withdrawInternalMin();
    }

    /** LOCAL deposit dust threshold (amounts below are not credited on chain; LOCAL reference). */
    public BigDecimal depositDust(String coin) {
        if (coin == null || coin.isBlank()) {
            return BigDecimal.ZERO;
        }
        return networkLimits(coin.trim().toUpperCase()).depositDust();
    }

    /**
     * Reject amounts strictly below Binance {@code depositDust} for LOCAL credit paths.
     * Zero threshold disables the gate (unknown assets).
     */
    public void assertAboveDepositDust(String coin, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "amount must be positive", HttpStatus.BAD_REQUEST);
        }
        BigDecimal dust = depositDust(coin);
        if (dust.signum() > 0 && amount.compareTo(dust) < 0) {
            throw new BusinessException(
                    "DEPOSIT_DUST",
                    "Deposit amount below depositDust (" + plain(dust) + ")",
                    HttpStatus.BAD_REQUEST);
        }
    }

    /** Gate LOCAL credit paths when network is busy or deposit disabled. */
    public void assertDepositAllowed(String coin) {
        NetworkLimits lim = networkLimits(normalizeCoin(coin));
        if (lim.busy()) {
            throw new BusinessException(
                    "NETWORK_BUSY", "Network is busy; deposit suspended", HttpStatus.BAD_REQUEST);
        }
        if (!lim.depositEnable()) {
            throw new BusinessException(
                    "DEPOSIT_DISABLED", "Deposit disabled for this network", HttpStatus.BAD_REQUEST);
        }
    }

    /** Gate LOCAL withdraw paths when network is busy or withdraw disabled. */
    public void assertWithdrawAllowed(String coin) {
        NetworkLimits lim = networkLimits(normalizeCoin(coin));
        if (lim.busy()) {
            throw new BusinessException(
                    "NETWORK_BUSY", "Network is busy; withdraw suspended", HttpStatus.BAD_REQUEST);
        }
        if (!lim.withdrawEnable()) {
            throw new BusinessException(
                    "WITHDRAW_DISABLED", "Withdraw disabled for this network", HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Gate LOCAL withdraw amount against Binance networkList withdrawMin / withdrawMax /
     * withdrawIntegerMultiple.
     */
    public void assertWithdrawAmount(String coin, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "amount must be positive", HttpStatus.BAD_REQUEST);
        }
        String asset = normalizeCoin(coin);
        assertWithdrawAllowed(asset);
        NetworkLimits lim = networkLimits(asset);
        if (lim.withdrawMin().signum() > 0 && amount.compareTo(lim.withdrawMin()) < 0) {
            throw new BusinessException(
                    "BELOW_WITHDRAW_MIN",
                    "Withdraw amount below withdrawMin (" + plain(lim.withdrawMin()) + ")",
                    HttpStatus.BAD_REQUEST);
        }
        if (amount.compareTo(lim.withdrawMax()) > 0) {
            throw new BusinessException(
                    "ABOVE_WITHDRAW_MAX",
                    "Withdraw amount above withdrawMax (" + plain(lim.withdrawMax()) + ")",
                    HttpStatus.BAD_REQUEST);
        }
        BigDecimal step = lim.withdrawIntegerMultiple();
        if (step != null && step.signum() > 0) {
            BigDecimal rem = amount.remainder(step);
            if (rem.signum() != 0) {
                throw new BusinessException(
                        "WITHDRAW_STEP",
                        "Withdraw amount must be a multiple of withdrawIntegerMultiple ("
                                + plain(step)
                                + ")",
                        HttpStatus.BAD_REQUEST);
            }
        }
    }

    /**
     * Gate addressTag against Binance {@code withdrawTag}:
     * true → tag required; false → non-empty tag rejected ({@code TAG_NOT_SUPPORTED}).
     */
    public void assertAddressTag(String coin, String addressTag) {
        NetworkLimits lim = networkLimits(normalizeCoin(coin));
        boolean hasTag = addressTag != null && !addressTag.isBlank();
        if (lim.withdrawTag()) {
            if (!hasTag) {
                throw new BusinessException(
                        "TAG_REQUIRED", "addressTag/memo is required for this network", HttpStatus.BAD_REQUEST);
            }
        } else if (hasTag) {
            throw new BusinessException(
                    "TAG_NOT_SUPPORTED",
                    "addressTag not supported for this network; omit addressTag",
                    HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Gate withdraw destination against Binance {@code addressRegex} / {@code memoRegex}.
     * Blank address skips address check (ledger-only simulate may omit destination).
     */
    public void assertAddressFormat(String coin, String address, String addressTag) {
        NetworkLimits lim = networkLimits(normalizeCoin(coin));
        if (address != null && !address.isBlank()) {
            String addr = address.trim();
            if (!LOCAL_ADDRESS_PATTERN.matcher(addr).matches()) {
                throw new BusinessException(
                        "INVALID_ADDRESS",
                        "address does not match network addressRegex",
                        HttpStatus.BAD_REQUEST);
            }
        }
        if (lim.withdrawTag() && addressTag != null && !addressTag.isBlank()) {
            if (!LOCAL_MEMO_PATTERN.matcher(addressTag.trim()).matches()) {
                throw new BusinessException(
                        "INVALID_ADDRESS_TAG",
                        "addressTag does not match network memoRegex",
                        HttpStatus.BAD_REQUEST);
            }
        }
    }

    /**
     * LOCAL ops: update network enable/busy/withdrawTag flags for smoke and maintenance drills.
     */
    @Transactional
    public Map<String, Object> updateNetworkFlags(
            String coin,
            Boolean depositEnable,
            Boolean withdrawEnable,
            Boolean busy,
            Boolean withdrawTag) {
        String asset = normalizeCoin(coin);
        Integer exists = jdbc.query(
                "SELECT 1 FROM capital_network_limits WHERE asset_code = ? AND network = 'LOCAL'",
                rs -> rs.next() ? 1 : null,
                asset);
        if (exists == null) {
            throw new BusinessException("ASSET_NOT_FOUND", "No network limits for " + asset, HttpStatus.BAD_REQUEST);
        }
        NetworkLimits cur = networkLimits(asset);
        boolean dep = depositEnable == null ? cur.depositEnable() : depositEnable;
        boolean wd = withdrawEnable == null ? cur.withdrawEnable() : withdrawEnable;
        boolean isBusy = busy == null ? cur.busy() : busy;
        boolean tag = withdrawTag == null ? cur.withdrawTag() : withdrawTag;
        jdbc.update(
                """
                UPDATE capital_network_limits
                SET deposit_enable = ?, withdraw_enable = ?, busy = ?, withdraw_tag = ?, updated_at = NOW()
                WHERE asset_code = ? AND network = 'LOCAL'
                """,
                dep,
                wd,
                isBusy,
                tag,
                asset);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("coin", asset);
        out.put("network", NETWORK_LOCAL);
        out.put("depositEnable", dep);
        out.put("withdrawEnable", wd);
        out.put("busy", isBusy);
        out.put("withdrawTag", tag);
        out.put("sameAddress", tag);
        return out;
    }

    /**
     * LOCAL ops: update networkList {@code contractAddress} / {@code contractAddressUrl}.
     * Null fields leave existing values unchanged; blank string clears.
     */
    @Transactional
    public Map<String, Object> updateNetworkContract(
            String coin, String contractAddress, String contractAddressUrl) {
        String asset = normalizeCoin(coin);
        Integer exists = jdbc.query(
                "SELECT 1 FROM capital_network_limits WHERE asset_code = ? AND network = 'LOCAL'",
                rs -> rs.next() ? 1 : null,
                asset);
        if (exists == null) {
            throw new BusinessException("ASSET_NOT_FOUND", "No network limits for " + asset, HttpStatus.BAD_REQUEST);
        }
        NetworkLimits cur = networkLimits(asset);
        String addr = contractAddress == null ? cur.contractAddress() : contractAddress.trim();
        String url = contractAddressUrl == null ? cur.contractAddressUrl() : contractAddressUrl.trim();
        if (addr.length() > 128) {
            throw new BusinessException(
                    "INVALID_CONTRACT_ADDRESS", "contractAddress too long", HttpStatus.BAD_REQUEST);
        }
        if (url.length() > 256) {
            throw new BusinessException(
                    "INVALID_CONTRACT_URL", "contractAddressUrl too long", HttpStatus.BAD_REQUEST);
        }
        jdbc.update(
                """
                UPDATE capital_network_limits
                SET contract_address = ?, contract_address_url = ?, updated_at = NOW()
                WHERE asset_code = ? AND network = 'LOCAL'
                """,
                addr,
                url,
                asset);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("coin", asset);
        out.put("network", NETWORK_LOCAL);
        out.put("contractAddress", addr);
        out.put("contractAddressUrl", url);
        return out;
    }

    /**
     * LOCAL ops: update networkList {@code specialTips} / {@code specialWithdrawTips}.
     * Null fields leave existing values unchanged; blank string clears.
     */
    @Transactional
    public Map<String, Object> updateNetworkTips(String coin, String specialTips, String specialWithdrawTips) {
        String asset = normalizeCoin(coin);
        Integer exists = jdbc.query(
                "SELECT 1 FROM capital_network_limits WHERE asset_code = ? AND network = 'LOCAL'",
                rs -> rs.next() ? 1 : null,
                asset);
        if (exists == null) {
            throw new BusinessException("ASSET_NOT_FOUND", "No network limits for " + asset, HttpStatus.BAD_REQUEST);
        }
        NetworkLimits cur = networkLimits(asset);
        String tips = specialTips == null ? cur.specialTips() : specialTips.trim();
        String wdTips = specialWithdrawTips == null ? cur.specialWithdrawTips() : specialWithdrawTips.trim();
        if (tips.length() > 512) {
            throw new BusinessException("INVALID_SPECIAL_TIPS", "specialTips too long", HttpStatus.BAD_REQUEST);
        }
        if (wdTips.length() > 512) {
            throw new BusinessException(
                    "INVALID_SPECIAL_WITHDRAW_TIPS", "specialWithdrawTips too long", HttpStatus.BAD_REQUEST);
        }
        jdbc.update(
                """
                UPDATE capital_network_limits
                SET special_tips = ?, special_withdraw_tips = ?, updated_at = NOW()
                WHERE asset_code = ? AND network = 'LOCAL'
                """,
                tips,
                wdTips,
                asset);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("coin", asset);
        out.put("network", NETWORK_LOCAL);
        out.put("specialTips", tips);
        out.put("specialWithdrawTips", wdTips);
        return out;
    }

    /**
     * LOCAL ops: update networkList {@code name} display label.
     * Null leaves existing; blank rejected.
     */
    @Transactional
    public Map<String, Object> updateNetworkName(String coin, String networkName) {
        String asset = normalizeCoin(coin);
        Integer exists = jdbc.query(
                "SELECT 1 FROM capital_network_limits WHERE asset_code = ? AND network = 'LOCAL'",
                rs -> rs.next() ? 1 : null,
                asset);
        if (exists == null) {
            throw new BusinessException("ASSET_NOT_FOUND", "No network limits for " + asset, HttpStatus.BAD_REQUEST);
        }
        if (networkName == null || networkName.isBlank()) {
            throw new BusinessException(
                    "NETWORK_NAME_REQUIRED", "networkName is required", HttpStatus.BAD_REQUEST);
        }
        String name = networkName.trim();
        if (name.length() > 128) {
            throw new BusinessException("INVALID_NETWORK_NAME", "networkName too long", HttpStatus.BAD_REQUEST);
        }
        jdbc.update(
                """
                UPDATE capital_network_limits
                SET network_name = ?, updated_at = NOW()
                WHERE asset_code = ? AND network = 'LOCAL'
                """,
                name,
                asset);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("coin", asset);
        out.put("network", NETWORK_LOCAL);
        out.put("name", name);
        return out;
    }

    /**
     * LOCAL ops: set coin-level {@code isLegalMoney} (fiat flag on getall).
     */
    @Transactional
    public Map<String, Object> updateAssetLegalMoney(String coin, Boolean isLegalMoney) {
        String asset = normalizeCoin(coin);
        if (isLegalMoney == null) {
            throw new BusinessException(
                    "IS_LEGAL_MONEY_REQUIRED", "isLegalMoney is required", HttpStatus.BAD_REQUEST);
        }
        int n = jdbc.update(
                "UPDATE assets SET is_legal_money = ? WHERE code = ? AND status = 'ENABLED'",
                isLegalMoney,
                asset);
        if (n == 0) {
            throw new BusinessException("ASSET_NOT_FOUND", "Unknown asset: " + asset, HttpStatus.BAD_REQUEST);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("coin", asset);
        out.put("isLegalMoney", isLegalMoney);
        return out;
    }

    private static String normalizeCoin(String coin) {
        if (coin == null || coin.isBlank()) {
            throw new BusinessException("COIN_REQUIRED", "coin is required", HttpStatus.BAD_REQUEST);
        }
        return coin.trim().toUpperCase();
    }

    /**
     * Binance Spot {@code GET /sapi/v1/capital/deposit/address}.
     * Idempotent: same account/coin/network always returns the same LOCAL address.
     *
     * @param amount optional; required on Binance for LIGHTNING (LOCAL rejects LIGHTNING). When set must be &gt; 0.
     */
    @Transactional
    public Map<String, Object> depositAddress(UUID accountId, String coin, String network) {
        return depositAddress(accountId, coin, network, null);
    }

    @Transactional
    public Map<String, Object> depositAddress(UUID accountId, String coin, String network, BigDecimal amount) {
        if (coin == null || coin.isBlank()) {
            throw new BusinessException("COIN_REQUIRED", "coin is required", HttpStatus.BAD_REQUEST);
        }
        String asset = coin.trim().toUpperCase();
        String net = (network == null || network.isBlank()) ? NETWORK_LOCAL : network.trim().toUpperCase();
        if ("LIGHTNING".equals(net)) {
            if (amount == null || amount.signum() <= 0) {
                throw new BusinessException(
                        "AMOUNT_REQUIRED",
                        "amount is required for LIGHTNING network",
                        HttpStatus.BAD_REQUEST);
            }
            throw new BusinessException(
                    "UNSUPPORTED_NETWORK",
                    "Only LOCAL network is available (mainnet/LIGHTNING deposit disabled)",
                    HttpStatus.BAD_REQUEST);
        }
        if (!NETWORK_LOCAL.equals(net)) {
            throw new BusinessException(
                    "UNSUPPORTED_NETWORK",
                    "Only LOCAL network is available (mainnet deposit disabled)",
                    HttpStatus.BAD_REQUEST);
        }
        if (amount != null && amount.signum() <= 0) {
            throw new BusinessException("INVALID_AMOUNT", "amount must be positive", HttpStatus.BAD_REQUEST);
        }
        assertDepositAllowed(asset);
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
                return depositAddress(accountId, asset, net, amount);
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("address", address);
        out.put("coin", asset);
        out.put("tag", tag);
        out.put("url", localDepositUrl(asset, address));
        return out;
    }

    /** LOCAL explorer-style URL projected like Binance {@code url}. */
    static String localDepositUrl(String coin, String address) {
        return "local://explorer/" + coin + "/" + address;
    }

    /**
     * Binance Spot {@code GET /sapi/v1/capital/deposit/address/list}.
     * {@code coin} is required (Binance). {@code isDefault} projected as {@code 0|1}.
     * When {@code ensure=true} (LOCAL), synthesizes the missing LOCAL address for that coin.
     */
    @Transactional
    public List<Map<String, Object>> depositAddressList(
            UUID accountId, String coin, String network, boolean ensure) {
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
        if (ensure) {
            depositAddress(accountId, asset, net);
        }

        return jdbc.query(
                """
                SELECT asset_code, network, address, address_tag
                FROM capital_deposit_addresses
                WHERE account_id = ? AND network = ? AND asset_code = ?
                ORDER BY asset_code
                """,
                (rs, i) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    String rowAsset = rs.getString("asset_code");
                    String addr = rs.getString("address");
                    m.put("coin", rowAsset);
                    m.put("address", addr);
                    m.put("tag", rs.getString("address_tag") == null ? "" : rs.getString("address_tag"));
                    // Binance uses integer 0/1; LOCAL single address is always default.
                    m.put("isDefault", 1);
                    m.put("url", localDepositUrl(rowAsset, addr));
                    m.put("network", rs.getString("network"));
                    return m;
                },
                accountId,
                net,
                asset);
    }

    /** Binance {@code networkList.minConfirm} — required confirms for credit. */
    public int minConfirm(String coin) {
        if (coin == null || coin.isBlank()) {
            return NetworkLimits.DEFAULTS.minConfirm();
        }
        return networkLimits(coin.trim().toUpperCase()).minConfirm();
    }

    /** Binance {@code networkList.unLockConfirm} — confirms to unlock withdraw. */
    public int unLockConfirm(String coin) {
        if (coin == null || coin.isBlank()) {
            return NetworkLimits.DEFAULTS.unLockConfirm();
        }
        return networkLimits(coin.trim().toUpperCase()).unLockConfirm();
    }

    /** Binance {@code networkList.withdrawFee}. */
    public BigDecimal withdrawFee(String coin) {
        if (coin == null || coin.isBlank()) {
            return NetworkLimits.DEFAULTS.withdrawFee();
        }
        return networkLimits(coin.trim().toUpperCase()).withdrawFee();
    }

    /** Binance {@code networkList.estimatedArrivalTime} (minutes). */
    public int estimatedArrivalTime(String coin) {
        if (coin == null || coin.isBlank()) {
            return NetworkLimits.DEFAULTS.estimatedArrivalTime();
        }
        return networkLimits(coin.trim().toUpperCase()).estimatedArrivalTime();
    }

    /** Binance {@code networkList.withdrawMin} / assetDetail {@code minWithdrawAmount}. */
    public BigDecimal withdrawMin(String coin) {
        if (coin == null || coin.isBlank()) {
            return NetworkLimits.DEFAULTS.withdrawMin();
        }
        return networkLimits(coin.trim().toUpperCase()).withdrawMin();
    }

    /** LOCAL network limits for {@code assetDetail} / getall (single LOCAL network). */
    public NetworkLimits networkLimits(String coin) {
        NetworkLimits row = jdbc.query(
                """
                SELECT withdraw_internal_min, deposit_dust, withdraw_min, withdraw_max,
                       min_confirm, unlock_confirm, withdraw_fee, estimated_arrival_time,
                       deposit_enable, withdraw_enable, busy,
                       withdraw_integer_multiple, denomination, withdraw_tag,
                       contract_address, contract_address_url,
                       special_tips, special_withdraw_tips, network_name
                FROM capital_network_limits
                WHERE asset_code = ? AND network = 'LOCAL'
                """,
                rs -> {
                    if (!rs.next()) {
                        return null;
                    }
                    String ca = rs.getString("contract_address");
                    String cu = rs.getString("contract_address_url");
                    String tips = rs.getString("special_tips");
                    String wdTips = rs.getString("special_withdraw_tips");
                    String netName = rs.getString("network_name");
                    return new NetworkLimits(
                            rs.getBigDecimal("withdraw_internal_min"),
                            rs.getBigDecimal("deposit_dust"),
                            rs.getBigDecimal("withdraw_min"),
                            rs.getBigDecimal("withdraw_max"),
                            rs.getInt("min_confirm"),
                            rs.getInt("unlock_confirm"),
                            rs.getBigDecimal("withdraw_fee"),
                            rs.getInt("estimated_arrival_time"),
                            rs.getBoolean("deposit_enable"),
                            rs.getBoolean("withdraw_enable"),
                            rs.getBoolean("busy"),
                            rs.getBigDecimal("withdraw_integer_multiple"),
                            rs.getLong("denomination"),
                            rs.getBoolean("withdraw_tag"),
                            ca == null ? "" : ca,
                            cu == null ? "" : cu,
                            tips == null ? "" : tips,
                            wdTips == null ? "" : wdTips,
                            (netName == null || netName.isBlank())
                                    ? "Local Simulated Network"
                                    : netName);
                },
                coin);
        return row == null ? NetworkLimits.DEFAULTS : row;
    }

    /** Binance networkList.depositDesc when depositEnable=false. */
    static String depositDesc(NetworkLimits lim) {
        if (lim.busy()) {
            return "Network busy";
        }
        return "Deposit suspended";
    }

    /** Binance networkList.withdrawDesc when withdrawEnable=false. */
    static String withdrawDesc(NetworkLimits lim) {
        if (lim.busy()) {
            return "Network busy";
        }
        return "Withdraw suspended";
    }

    private static Map<String, Object> localNetwork(String coin, NetworkLimits lim) {
        Map<String, Object> n = new LinkedHashMap<>();
        n.put("network", NETWORK_LOCAL);
        n.put("coin", coin);
        n.put("withdrawIntegerMultiple", plain(lim.withdrawIntegerMultiple()));
        n.put("isDefault", true);
        n.put("depositEnable", lim.depositEnable());
        n.put("withdrawEnable", lim.withdrawEnable());
        // Binance: depositDesc/withdrawDesc meaningful only when the matching Enable is false
        // (enabled → empty string; mainnet policy stays in specialWithdrawTips).
        n.put("depositDesc", lim.depositEnable() ? "" : depositDesc(lim));
        n.put("withdrawDesc", lim.withdrawEnable() ? "" : withdrawDesc(lim));
        n.put("specialTips", lim.specialTips());
        n.put("specialWithdrawTips", lim.specialWithdrawTips());
        n.put("name", lim.networkName());
        // Binance 2024-04-08: resetAddressStatus removed from getall; do not project.
        n.put("addressRegex", LOCAL_ADDRESS_REGEX);
        n.put("memoRegex", lim.withdrawTag() ? LOCAL_MEMO_REGEX : "");
        n.put("withdrawFee", plain(lim.withdrawFee()));
        n.put("withdrawMin", plain(lim.withdrawMin()));
        n.put("withdrawMax", plain(lim.withdrawMax()));
        n.put("withdrawInternalMin", plain(lim.withdrawInternalMin()));
        n.put("depositDust", plain(lim.depositDust()));
        n.put("minConfirm", lim.minConfirm());
        n.put("unLockConfirm", lim.unLockConfirm());
        // Binance: sameAddress obsolete; keep mirrored with withdrawTag.
        n.put("sameAddress", lim.withdrawTag());
        n.put("withdrawTag", lim.withdrawTag());
        n.put("estimatedArrivalTime", lim.estimatedArrivalTime());
        n.put("busy", lim.busy());
        n.put("contractAddressUrl", lim.contractAddressUrl());
        n.put("contractAddress", lim.contractAddress());
        n.put("denomination", lim.denomination());
        return n;
    }

    public record NetworkLimits(
            BigDecimal withdrawInternalMin,
            BigDecimal depositDust,
            BigDecimal withdrawMin,
            BigDecimal withdrawMax,
            int minConfirm,
            int unLockConfirm,
            BigDecimal withdrawFee,
            int estimatedArrivalTime,
            boolean depositEnable,
            boolean withdrawEnable,
            boolean busy,
            BigDecimal withdrawIntegerMultiple,
            long denomination,
            boolean withdrawTag,
            String contractAddress,
            String contractAddressUrl,
            String specialTips,
            String specialWithdrawTips,
            String networkName) {
        static final NetworkLimits DEFAULTS = new NetworkLimits(
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("9999999999"),
                1,
                0,
                BigDecimal.ZERO,
                0,
                true,
                true,
                false,
                BigDecimal.ZERO,
                1L,
                false,
                "",
                "",
                "",
                "",
                "Local Simulated Network");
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
